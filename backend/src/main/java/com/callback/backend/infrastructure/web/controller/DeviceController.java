package com.callback.backend.infrastructure.web.controller;

import com.callback.backend.application.dto.DeviceTokenRequest;
import com.callback.backend.application.service.DeviceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

/** Tokeny FCM urządzeń zalogowanego użytkownika (P1-5). */
@RestController
@RequestMapping("/api/v1/users/me/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceService deviceService;

    @PostMapping
    public ResponseEntity<Void> register(@Valid @RequestBody DeviceTokenRequest request, Principal principal) {
        deviceService.register(principal.getName(), request.token().strip());
        return ResponseEntity.noContent().build();
    }

    /** Przy wylogowaniu. DELETE z treścią, bo tokenu nie należy umieszczać w adresie (trafiłby do logów serwera). */
    @DeleteMapping
    public ResponseEntity<Void> unregister(@Valid @RequestBody DeviceTokenRequest request, Principal principal) {
        deviceService.unregister(principal.getName(), request.token().strip());
        return ResponseEntity.noContent().build();
    }
}