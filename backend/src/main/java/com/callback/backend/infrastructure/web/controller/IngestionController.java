package com.callback.backend.infrastructure.web.controller;

import com.callback.backend.application.dto.IncomingMessageCommand;
import com.callback.backend.application.pipeline.MessageIngestionPipeline;
import com.callback.backend.application.pipeline.MessageProcessingContext;
import com.callback.backend.infrastructure.persistence.entity.UserEntity;
import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.Map;

/**
 * Przyjmuje zdarzenia z telefonu. Odbiorca to zawsze zalogowany użytkownik z tokena (P0-3).
 */
@RestController
@RequestMapping("/api/v1/ingestion")
@RequiredArgsConstructor
public class IngestionController {

    private final MessageIngestionPipeline ingestionPipeline;
    private final UserJpaRepository userRepository;

    @PostMapping("/messages")
    public ResponseEntity<Map<String, Object>> ingestMessage(@Valid @RequestBody IncomingMessageCommand command,
                                                             Principal principal) {
        UserEntity recipient = userRepository.findByEmail(principal.getName())
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono użytkownika."));

        MessageProcessingContext result = ingestionPipeline.execute(recipient.getId(), command);

        Map<String, Object> response = Map.of(
                "status", "PROCESSED",
                "calculatedPriority", result.getFinalPriorityLevel(),
                "priorityScore", result.getPriorityScore(),
                "sender", result.getSenderIdentifier()
        );

        return ResponseEntity.ok(response);
    }
}