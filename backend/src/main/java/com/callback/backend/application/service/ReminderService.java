package com.callback.backend.application.service;

import com.callback.backend.application.dto.ReminderView;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.common.exception.NotFoundException;
import com.callback.backend.common.phone.PhoneNumbers;
import com.callback.backend.config.ReminderProperties;
import com.callback.backend.domain.model.EventType;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.domain.model.ReminderAnswer;
import com.callback.backend.domain.model.ReminderStatus;
import com.callback.backend.infrastructure.persistence.entity.IncomingMessageEntity;
import com.callback.backend.infrastructure.persistence.entity.ReminderEntity;
import com.callback.backend.infrastructure.persistence.entity.ReminderResponseEntity;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.ReminderJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.ReminderResponseJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Przypomnienia o niepotwierdzonych zdarzeniach CRITICAL/HIGH (READAI §8).
 *
 * <ul>
 *   <li>Nowe zdarzenie CRITICAL/HIGH otwiera przypomnienie dla osoby albo dołącza do już otwartego
 *       (grupowanie, §8.4); poziom przypomnienia to najwyższy poziom zdarzeń.</li>
 *   <li>Odebrane połączenie od osoby albo wychodzące do niej (także nieodebrane przez nią) zamyka
 *       otwarte przypomnienie automatycznie (§8.3).</li>
 *   <li>Odpowiedź „Tak” i „Oddzwoniłem” zamyka przypomnienie, „Nie” jest tylko zapisywane.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ReminderService {

    public static final String NOT_FOUND = "Nie znaleziono przypomnienia";

    private final ReminderJpaRepository reminderRepository;
    private final ReminderResponseJpaRepository responseRepository;
    private final UserJpaRepository userRepository;
    private final ReminderProperties properties;
    private final Clock clock;

    /**
     * Wywoływane z potoku w transakcji zapisu zdarzenia, po zapisaniu zdarzenia.
     */
    public void onEvent(MessageProcessingContext context) {
        String personKey = personKey(context);
        OffsetDateTime now = OffsetDateTime.now(clock);

        if (context.isMerged()) {
            return; // to samo połączenie, już policzone (P1-14)
        }
        if (context.getEventType().isClassified()) {
            PriorityLevel level = context.getFinalPriorityLevel();
            if (level == PriorityLevel.CRITICAL || level == PriorityLevel.HIGH) {
                attach(context, personKey, level, now);
            }
        } else if (!personKey.isEmpty()) {
            autoClose(context, personKey, now);
        }
    }

    private void attach(MessageProcessingContext context, String personKey, PriorityLevel level, OffsetDateTime now) {
        IncomingMessageEntity message = context.getSavedMessage();
        OffsetDateTime occurredAt = context.getOccurredAt();

        ReminderEntity reminder = reminderRepository.findOpenForUpdate(context.getRecipientUserId(), personKey)
                .orElseGet(() -> ReminderEntity.builder()
                        .user(message.getRecipientUser())
                        .personKey(personKey)
                        .level(level)
                        .status(ReminderStatus.OPEN)
                        .firstEventAt(occurredAt)
                        .lastEventAt(occurredAt)
                        .build());

        if (level.ordinal() < reminder.getLevel().ordinal()) {
            reminder.setLevel(level);
        }
        if (occurredAt.isBefore(reminder.getFirstEventAt())) {
            reminder.setFirstEventAt(occurredAt);
        }
        if (occurredAt.isAfter(reminder.getLastEventAt())) {
            reminder.setLastEventAt(occurredAt);
        }
        if (context.getEffectiveType() == EventType.MISSED_CALL) {
            reminder.setMissedCallCount(reminder.getMissedCallCount() + 1);
        } else {
            reminder.setMessageCount(reminder.getMessageCount() + 1);
        }
        if (reminder.getContact() == null && context.getMatchedContact() != null) {
            reminder.setContact(context.getMatchedContact());
        }
        // Samo zdarzenie właśnie dało powiadomienie, więc kolejne przypomnienie liczymy od teraz.
        reminder.setNextReminderAt(now.plus(properties.intervalFor(reminder.getLevel())));

        message.setReminder(reminderRepository.save(reminder));
    }

    private void autoClose(MessageProcessingContext context, String personKey, OffsetDateTime now) {
        reminderRepository.findOpenForUpdate(context.getRecipientUserId(), personKey)
                // Połączenie sprzed pierwszego zdarzenia nie było reakcją na nie (zdarzenia mogą dojść w innej kolejności).
                .filter(reminder -> !context.getOccurredAt().isBefore(reminder.getFirstEventAt()))
                .ifPresent(reminder -> reminder.close(ReminderStatus.AUTO_CLOSED, context.getEventType().name(), now));
    }

    /**
     * Ta sama osoba = ten sam klucz: numer kontaktu, a dla nieznanego nadawcy jego numer w E.164
     * (albo napis nadawcy, gdy to nie numer). Numer zastrzeżony daje pusty klucz.
     */
    static String personKey(MessageProcessingContext context) {
        if (context.getMatchedContact() != null) {
            return context.getMatchedContact().getPhoneNumber();
        }
        String sender = context.getSenderIdentifier() == null ? "" : context.getSenderIdentifier();
        return PhoneNumbers.toE164(sender).orElse(sender);
    }

    @Transactional(readOnly = true)
    public List<ReminderView> openReminders(String userEmail) {
        UserEntity user = user(userEmail);
        return reminderRepository.findAllByUserIdAndStatusOrderByLastEventAtDesc(user.getId(), ReminderStatus.OPEN)
                .stream()
                .map(ReminderView::of)
                .toList();
    }

    /**
     * Odpowiedź na już zamknięte przypomnienie (np. kliknięcie w stare powiadomienie) niczego nie zmienia
     * i zwraca jego stan, zamiast błędu.
     */
    @Transactional
    public ReminderView answer(String userEmail, UUID reminderId, ReminderAnswer answer) {
        UserEntity user = user(userEmail);
        ReminderEntity reminder = reminderRepository.findForUpdate(reminderId, user.getId())
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));

        if (reminder.isOpen()) {
            OffsetDateTime now = OffsetDateTime.now(clock);
            responseRepository.save(ReminderResponseEntity.builder()
                    .reminder(reminder)
                    .response(answer)
                    .respondedAt(now)
                    .build());
            switch (answer) {
                case YES -> reminder.close(ReminderStatus.ACKNOWLEDGED, answer.name(), now);
                case CALLED_BACK -> reminder.close(ReminderStatus.CALLED_BACK, answer.name(), now);
                case NO -> { }
            }
        }
        return ReminderView.of(reminder);
    }

    private UserEntity user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("Nie znaleziono użytkownika."));
    }
}