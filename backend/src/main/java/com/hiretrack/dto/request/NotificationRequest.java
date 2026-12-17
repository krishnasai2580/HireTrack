package com.hiretrack.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record NotificationRequest(@NotNull @Positive Long userId, @NotBlank @Size(max = 180) String title, @NotBlank String message) {
}