package com.callback.backend.application.dto;

import com.callback.backend.domain.model.NotificationRule;
import com.callback.backend.domain.model.NotificationSound;
import com.callback.backend.domain.model.PriorityLevel;
import com.callback.backend.domain.model.VibrationPattern;

/** @param custom czy użytkownik zmienił wartości domyślne dla tego poziomu */
public record NotificationRuleView(PriorityLevel level, NotificationSound sound, VibrationPattern vibration,
                                   boolean overrideDnd, boolean custom) {

    public static NotificationRuleView of(NotificationRule rule, boolean custom) {
        return new NotificationRuleView(rule.level(), rule.sound(), rule.vibration(), rule.overrideDnd(), custom);
    }
}