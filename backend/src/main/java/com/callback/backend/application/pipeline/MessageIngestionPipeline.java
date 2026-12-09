package com.callback.backend.application.pipeline;

import com.callback.backend.application.dto.IncomingEventCommand;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class MessageIngestionPipeline {

    private final List<IngestionPipelineStep> steps;

    public MessageIngestionPipeline(List<IngestionPipelineStep> steps) {
        this.steps = steps.stream()
                .sorted(Comparator.comparingInt(IngestionPipelineStep::getOrder))
                .toList();
    }

    public MessageProcessingContext execute(UUID recipientUserId, IncomingEventCommand command) {
        MessageProcessingContext context = new MessageProcessingContext();
        context.setRecipientUserId(recipientUserId);
        context.setEventId(command.eventId());
        context.setEventType(command.type());
        context.setOccurredAt(command.occurredAt());
        context.setSenderIdentifier(command.sender() == null ? "" : command.sender().strip());
        context.setRawPayload(command.type().hasContent() ? command.content() : null);

        for (IngestionPipelineStep step : steps) {
            step.process(context);
        }

        return context;
    }
}