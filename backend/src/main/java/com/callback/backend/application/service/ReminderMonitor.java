package com.callback.backend.application.service;

import com.callback.backend.config.ReminderProperties;
import com.callback.backend.domain.model.ReminderStatus;
import com.callback.backend.infrastructure.persistence.entity.OutboxEventEntity;
import com.callback.backend.infrastructure.persistence.entity.ReminderEntity;
import com.callback.backend.infrastructure.persistence.repository.OutboxEventJpaRepository;
import com.callback.backend.infrastructure.persistence.repository.ReminderJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Monitor przypomnień (READAI §4 krok 7): co kilkadziesiąt sekund szuka otwartych przypomnień
 * z minionym terminem i dla każdego zapisuje push do Outbox – dalej idzie tą samą drogą co pierwsze
 * powiadomienie (Outbox → RabbitMQ → FCM). Stan jest w bazie, więc przetrwa restart serwera
 * i nie zależy od tego, czy system Androida zamknął aplikację.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderMonitor {

    public static final String AGGREGATE_TYPE = "REMINDER";
    public static final String EVENT_TYPE = "REMINDER_DUE";

    private final ReminderJpaRepository reminderRepository;
    private final OutboxEventJpaRepository outboxRepository;
    private final ReminderProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /**
     * Wywołanie {@link #processDue} z tej samej klasy omija proxy Springa, więc transakcja musi być tutaj
     * (bez niej zapytanie z blokadą kończy się „No active transaction” – błąd znaleziony na PostgreSQL).
     */
    @Scheduled(fixedDelayString = "${callback.reminders.monitor-delay-ms:30000}")
    @Transactional
    public void run() {
        int sent = processDue(OffsetDateTime.now(clock));
        if (sent > 0) {
            log.info("Monitor przypomnień: wysłano {}", sent);
        }
    }

    /**
     * @return liczba wysłanych przypomnień (bez tych, którym minął limit czasu)
     */
    @Transactional
    public int processDue(OffsetDateTime now) {
        List<ReminderEntity> due = reminderRepository.findDue(now, PageRequest.of(0, properties.batchSize()));
        int sent = 0;
        for (ReminderEntity reminder : due) {
            Optional<Duration> maxAge = properties.maxAgeFor(reminder.getLevel());
            if (maxAge.isPresent() && !reminder.getFirstEventAt().plus(maxAge.get()).isAfter(now)) {
                // HIGH po 12 h: koniec przypomnień, zdarzenie zostaje w historii jako nieobsłużone (§8.5).
                reminder.close(ReminderStatus.EXPIRED, "MAX_AGE", now);
                continue;
            }
            reminder.setRemindersSent(reminder.getRemindersSent() + 1);
            reminder.setLastRemindedAt(now);
            reminder.setNextReminderAt(now.plus(properties.intervalFor(reminder.getLevel())));
            outboxRepository.save(OutboxEventEntity.builder()
                    .aggregateType(AGGREGATE_TYPE)
                    .aggregateId(reminder.getId().toString())
                    .eventType(EVENT_TYPE)
                    .payload(payload(reminder))
                    .processed(false)
                    .build());
            sent++;
        }
        return sent;
    }

    /** Bez nadawcy i treści SMS-ów (READAI §10): aplikacja pobiera szczegóły po {@code reminderId}. */
    private String payload(ReminderEntity reminder) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "REMINDER");
        payload.put("reminderId", reminder.getId().toString());
        payload.put("recipientUserId", reminder.getUser().getId().toString());
        payload.put("priority", reminder.getLevel().name());
        payload.put("messageCount", reminder.getMessageCount());
        payload.put("missedCallCount", reminder.getMissedCallCount());
        payload.put("firstEventAt", reminder.getFirstEventAt().toString());
        payload.put("reminderNumber", reminder.getRemindersSent());
        return objectMapper.writeValueAsString(payload);
    }
}