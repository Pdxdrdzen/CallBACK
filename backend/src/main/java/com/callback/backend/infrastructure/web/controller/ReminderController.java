package com.callback.backend.infrastructure.web.controller;

import com.callback.backend.application.dto.ReminderAnswerRequest;
import com.callback.backend.application.dto.ReminderView;
import com.callback.backend.application.service.ReminderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reminders")
@RequiredArgsConstructor
public class ReminderController {

    private final ReminderService reminderService;

    /** Otwarte przypomnienia zalogowanego użytkownika, najnowsze na górze. */
    @GetMapping
    public ResponseEntity<List<ReminderView>> open(Principal principal) {
        return ResponseEntity.ok(reminderService.openReminders(principal.getName()));
    }

    /** Odpowiedź z powiadomienia albo aplikacji: YES / NO / CALLED_BACK (READAI §8.3). */
    @PostMapping("/{id}/answer")
    public ResponseEntity<ReminderView> answer(@PathVariable UUID id,
                                               @Valid @RequestBody ReminderAnswerRequest request,
                                               Principal principal) {
        return ResponseEntity.ok(reminderService.answer(principal.getName(), id, request.answer()));
    }
}