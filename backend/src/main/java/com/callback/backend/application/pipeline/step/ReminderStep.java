package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.IngestionPipelineStep;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.application.service.ReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Ostatni krok: zdarzenie CRITICAL/HIGH otwiera lub zasila przypomnienie, a odebrane
 * i wychodzące połączenie zamyka otwarte przypomnienie tej osoby (READAI §8).
 */
@Component
@RequiredArgsConstructor
public class ReminderStep implements IngestionPipelineStep {

    private final ReminderService reminderService;

    @Override
    public void process(MessageProcessingContext context) {
        reminderService.onEvent(context);
    }

    @Override
    public int getOrder() {
        return 60;
    }
}