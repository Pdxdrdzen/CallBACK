package com.callback.backend.application.dto;

import com.callback.backend.domain.model.NotificationSound;
import com.callback.backend.domain.model.VibrationPattern;
import jakarta.validation.constraints.NotNull;

public record UpdateNotificationRuleRequest(
        @NotNull(message = "Wybierz dźwięk: ALARM, LOUD, DEFAULT albo SILENT")
        NotificationSound sound,
        @NotNull(message = "Wybierz wibrację: LONG, SHORT, DEFAULT albo NONE")
        VibrationPattern vibration,
        @NotNull(message = "Podaj, czy omijać tryb „Nie przeszkadzać”")
        Boolean overrideDnd
) {
}