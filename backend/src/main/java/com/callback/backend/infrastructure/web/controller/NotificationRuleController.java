package com.callback.backend.infrastructure.web.controller;

import com.callback.backend.application.dto.NotificationRuleView;
import com.callback.backend.application.dto.UpdateNotificationRuleRequest;
import com.callback.backend.application.service.NotificationRuleService;
import com.callback.backend.domain.model.PriorityLevel;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

/** Reguły powiadomień per poziom (P1-6). */
@RestController
@RequestMapping("/api/v1/notification-rules")
@RequiredArgsConstructor
public class NotificationRuleController {

    private final NotificationRuleService ruleService;

    @GetMapping
    public ResponseEntity<List<NotificationRuleView>> rules(Principal principal) {
        return ResponseEntity.ok(ruleService.rules(principal.getName()));
    }

    @PutMapping("/{level}")
    public ResponseEntity<NotificationRuleView> update(@PathVariable PriorityLevel level,
                                                       @Valid @RequestBody UpdateNotificationRuleRequest request,
                                                       Principal principal) {
        return ResponseEntity.ok(ruleService.update(principal.getName(), level, request));
    }

    /** Przywraca wartości domyślne poziomu. */
    @DeleteMapping("/{level}")
    public ResponseEntity<NotificationRuleView> reset(@PathVariable PriorityLevel level, Principal principal) {
        return ResponseEntity.ok(ruleService.reset(principal.getName(), level));
    }
}