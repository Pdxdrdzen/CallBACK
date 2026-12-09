package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.MessageProcessingContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SanitizationStepTest {

    private final SanitizationStep step = new SanitizationStep();

    private MessageProcessingContext contextWith(String content) {
        MessageProcessingContext context = new MessageProcessingContext();
        context.setRawPayload(content);
        step.process(context);
        return context;
    }

    @Test
    void stripsTagsAndWhitespace() {
        assertEquals("Zadzwoń pilnie", contextWith("  <b>Zadzwoń</b> pilnie ").getSanitizedContent());
    }

    @Test
    void longSmsIsTruncated() {
        MessageProcessingContext context = contextWith("a".repeat(SanitizationStep.MAX_CONTENT_LENGTH + 500));

        assertEquals(SanitizationStep.MAX_CONTENT_LENGTH, context.getRawPayload().length());
        assertEquals(SanitizationStep.MAX_CONTENT_LENGTH, context.getSanitizedContent().length());
    }

    @Test
    void callWithoutContentGivesEmptyText() {
        MessageProcessingContext context = contextWith(null);

        assertNull(context.getRawPayload());
        assertEquals("", context.getSanitizedContent());
    }
}