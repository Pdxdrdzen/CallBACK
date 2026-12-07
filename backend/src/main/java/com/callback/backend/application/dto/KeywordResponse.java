package com.callback.backend.application.dto;

import com.callback.backend.domain.model.KeywordLevel;

import java.util.UUID;

public record KeywordResponse(
        UUID id,
        String keyword,
        KeywordLevel level,
        Integer points
) {}
