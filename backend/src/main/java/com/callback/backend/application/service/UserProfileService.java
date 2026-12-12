package com.callback.backend.application.service;

import com.callback.backend.application.dto.UpdateProfileRequest;
import com.callback.backend.application.dto.UpdateSettingsRequest;
import com.callback.backend.application.dto.UserProfileResponse;

public interface UserProfileService {
    UserProfileResponse getProfile(String userEmail);
    UserProfileResponse updateProfile(String userEmail, UpdateProfileRequest request);

    UserProfileResponse updateSettings(String userEmail, UpdateSettingsRequest request);
}