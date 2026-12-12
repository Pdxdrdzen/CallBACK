package com.callback.backend.infrastructure.web.controller;

import com.callback.backend.application.dto.UpdateProfileRequest;
import com.callback.backend.application.dto.UpdateSettingsRequest;
import com.callback.backend.application.dto.UserProfileResponse;
import com.callback.backend.application.service.UserProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
public class UserController {

    private final UserProfileService userProfileService;

    @GetMapping
    public ResponseEntity<UserProfileResponse> me(Principal principal) {
        return ResponseEntity.ok(userProfileService.getProfile(principal.getName()));
    }

    @PutMapping
    public ResponseEntity<UserProfileResponse> update(
            @Valid @RequestBody UpdateProfileRequest request,
            Principal principal) {
        return ResponseEntity.ok(userProfileService.updateProfile(principal.getName(), request));
    }

    @PutMapping("/settings")
    public ResponseEntity<UserProfileResponse> updateSettings(
            @Valid @RequestBody UpdateSettingsRequest request,
            Principal principal) {
        return ResponseEntity.ok(userProfileService.updateSettings(principal.getName(), request));
    }
}