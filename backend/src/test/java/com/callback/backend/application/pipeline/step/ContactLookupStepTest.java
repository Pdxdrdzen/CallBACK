package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.application.service.ContactMatcher;
import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import com.callback.backend.infrastructure.persistence.repository.ContactJpaRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ContactLookupStepTest {

    private final ContactJpaRepository repository = mock(ContactJpaRepository.class);
    private final ContactLookupStep step = new ContactLookupStep(new ContactMatcher(repository));
    private final UUID user = UUID.randomUUID();

    private MessageProcessingContext contextFrom(String sender) {
        MessageProcessingContext context = new MessageProcessingContext();
        context.setRecipientUserId(user);
        context.setSenderIdentifier(sender);
        return context;
    }

    @Test
    void senderWithoutCountryCodeMatchesContactSavedInE164() {
        ContactEntity babcia = ContactEntity.builder().name("Babcia").phoneNumber("+48600100300").build();
        when(repository.findByUserIdAndPhoneNumber(user, "+48600100300")).thenReturn(Optional.of(babcia));

        MessageProcessingContext context = contextFrom("600100300");
        step.process(context);

        assertSame(babcia, context.getMatchedContact());
    }

    @Test
    void namedSenderLeavesNoContact() {
        MessageProcessingContext context = contextFrom("Orange");
        step.process(context);

        assertNull(context.getMatchedContact());
    }
}