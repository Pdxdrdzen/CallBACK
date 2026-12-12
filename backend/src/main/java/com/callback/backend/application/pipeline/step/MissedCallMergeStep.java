package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.IngestionPipelineStep;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.common.phone.PhoneNumbers;
import com.callback.backend.common.text.MissedCallNotices;
import com.callback.backend.config.MissedCallMergeProperties;
import com.callback.backend.domain.model.EventType;
import com.callback.backend.infrastructure.persistence.entity.IncomingMessageEntity;
import com.callback.backend.infrastructure.persistence.repository.IncomingMessageJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * P1-14 (READAI §9): po nieodebranym połączeniu operator wysyła SMS z numerem dzwoniącego jako nadawcą
 * („Numer … dzwonil do Ciebie …”), czasem dwa. Bez tego kroku jedno połączenie od babci dawało 3 zdarzenia CRITICAL.
 *
 * <ul>
 *   <li>Taki SMS jest liczony jak nieodebrane połączenie (bez słów kluczowych – to szablon operatora).</li>
 *   <li>Zdarzenie o tym samym połączeniu, które przyjdzie w oknie ±2 min od już zapisanego, jest do niego
 *       dołączane: zapisane w historii, ale bez priorytetu, pusha i przypomnienia. Kolejność nie ma znaczenia –
 *       pierwsze przyjęte reprezentuje połączenie.</li>
 *   <li>Dwa prawdziwe nieodebrane połączenia nie są łączone ze sobą – babcia mogła zadzwonić dwa razy.</li>
 *   <li>SMS operatora bez zapisanego połączenia (np. telefon był wyłączony) sam jest nieodebranym połączeniem.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class MissedCallMergeStep implements IngestionPipelineStep {

    private final IncomingMessageJpaRepository messageRepository;
    private final MissedCallMergeProperties properties;

    @Override
    public void process(MessageProcessingContext context) {
        Optional<String> sender = PhoneNumbers.toE164(context.getSenderIdentifier());
        if (sender.isEmpty()) {
            return;
        }
        if (context.getEventType() == EventType.SMS) {
            String national = PhoneNumbers.nationalNumber(sender.get()).orElse("");
            context.setMissedCallNotice(MissedCallNotices.isNotice(context.getRawPayload(), national));
        }
        if (context.getEffectiveType() != EventType.MISSED_CALL) {
            return;
        }
        findSameCall(context, sender.get()).ifPresent(context::setMergedInto);
    }

    private Optional<IncomingMessageEntity> findSameCall(MessageProcessingContext context, String sender) {
        OffsetDateTime at = context.getOccurredAt();
        return messageRepository.findAllByRecipientUserIdAndOccurredAtBetweenAndMergedIntoIsNullOrderByOccurredAtAsc(
                        context.getRecipientUserId(), at.minus(properties.window()), at.plus(properties.window()))
                .stream()
                .filter(candidate -> canMerge(context, candidate))
                .filter(candidate -> PhoneNumbers.toE164(candidate.getSenderIdentifier()).filter(sender::equals).isPresent())
                .findFirst();
    }

    /** SMS operatora łączy się z połączeniem albo innym SMS-em operatora; połączenie – tylko z SMS-em operatora. */
    private static boolean canMerge(MessageProcessingContext context, IncomingMessageEntity candidate) {
        if (candidate.isMissedCallNotice()) {
            return true;
        }
        return context.isMissedCallNotice() && candidate.getEventType() == EventType.MISSED_CALL;
    }

    @Override
    public int getOrder() {
        return 25;
    }
}