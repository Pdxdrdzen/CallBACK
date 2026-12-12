package com.callback.backend.application.dto;

import com.callback.backend.domain.model.ReminderAnswer;
import jakarta.validation.constraints.NotNull;

public record ReminderAnswerRequest(
        @NotNull(message = "Wybierz odpowiedź: YES, NO albo CALLED_BACK")
        ReminderAnswer answer
) {
}