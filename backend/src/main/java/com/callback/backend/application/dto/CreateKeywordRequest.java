package com.callback.backend.application.dto;

import com.callback.backend.domain.model.KeywordLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateKeywordRequest(
        @NotBlank(message = "Słowo kluczowe nie może być puste")
        @Size(max = 50, message = "Słowo kluczowe może mieć maksymalnie 50 znaków")
        String keyword,

        @NotNull(message = "Wybierz poziom słowa kluczowego")
        KeywordLevel level
) {}
