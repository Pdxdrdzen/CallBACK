package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.IngestionPipelineStep;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import org.springframework.stereotype.Component;

/**
 * Czyści treść SMS-a i obcina ją do {@link #MAX_CONTENT_LENGTH} znaków (READAI §9: bardzo długi SMS).
 * Połączenia nie mają treści – wtedy treść oczyszczona jest pusta.
 */
@Component
public class SanitizationStep implements IngestionPipelineStep {

    public static final int MAX_CONTENT_LENGTH = 2000;

    @Override
    public void process(MessageProcessingContext context) {
        String raw = context.getRawPayload();
        if (raw == null) {
            context.setSanitizedContent("");
            return;
        }
        String truncated = truncate(raw);
        context.setRawPayload(truncated);
        context.setSanitizedContent(truncated.replaceAll("<[^>]*>", "").strip());
    }

    private static String truncate(String text) {
        return text.length() <= MAX_CONTENT_LENGTH ? text : text.substring(0, MAX_CONTENT_LENGTH);
    }

    @Override
    public int getOrder() {
        return 10;
    }
}