package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.IngestionPipelineStep;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.application.service.ContactMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Szuka kontaktu nadawcy przez {@link ContactMatcher}, czyli po numerze w E.164:
 * numer z telefonu w dowolnym zapisie trafia w kontakt zapisany przy P0-5.
 */
@Component
@RequiredArgsConstructor
public class ContactLookupStep implements IngestionPipelineStep {

    private final ContactMatcher contactMatcher;

    @Override
    public void process(MessageProcessingContext context) {
        contactMatcher.findBySender(context.getRecipientUserId(), context.getSenderIdentifier())
                .ifPresent(context::setMatchedContact);
    }

    @Override
    public int getOrder() {
        return 20;
    }
}