package com.callback.backend.infrastructure.web.controller;

import com.callback.backend.application.dto.IncomingEventCommand;
import com.callback.backend.application.dto.IngestionResult;
import com.callback.backend.application.service.EventIngestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

/**
 * Przyjmuje zdarzenia z telefonu. Odbiorca to zawsze zalogowany użytkownik z tokena (P0-3).
 */
@RestController
@RequestMapping("/api/v1/ingestion")
@RequiredArgsConstructor
public class IngestionController {

    private final EventIngestionService ingestionService;

    @PostMapping("/events")
    public ResponseEntity<IngestionResult> ingestEvent(@Valid @RequestBody IncomingEventCommand command,
                                                       Principal principal) {
        return ResponseEntity.ok(ingestionService.ingest(principal.getName(), command));
    }
}