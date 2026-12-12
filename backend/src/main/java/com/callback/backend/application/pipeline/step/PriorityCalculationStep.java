package com.callback.backend.application.pipeline.step;

import com.callback.backend.application.pipeline.IngestionPipelineStep;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.application.strategy.PriorityEvaluator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PriorityCalculationStep implements IngestionPipelineStep {

    private final PriorityEvaluator priorityEvaluator;

    @Override
    public void process(MessageProcessingContext context) {
        // Odebrane i wychodzące połączenia nie dostają priorytetu (READAI §6).
        // Dołączone do wcześniejszego zdarzenia (to samo połączenie, P1-14) też nie.
        if (!context.isPrioritized()) {
            return;
        }
        priorityEvaluator.evaluate(context);
    }

    @Override
    public int getOrder() {
        return 40;
    }
}