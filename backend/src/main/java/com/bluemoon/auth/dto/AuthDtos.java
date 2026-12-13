package com.bluemoon.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterRequest(
        @NotBlank @Size(min = 3, max = 50) String username,
        @NotBlank @Size(min = 6, max = 100) String password,
        @NotBlank @Size(max = 100) String fullName,
        @Email @Size(max = 120) String email,
        @Size(max = 20) String phone
    ) {}

    public record LoginRequest(
        @NotBlank String username,
        @NotBlank String password
    ) {}

    public record UpdateProfileRequest(
        @NotBlank @Size(max = 100) String fullName,
        @Email @Size(max = 120) String email,
        @Size(max = 20) String phone
    ) {}

    public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank @Size(min = 6, max = 100) String newPassword
    ) {}

    public record UserProfileResponse(
        Long id,
        String username,
        String fullName,
        String email,
        String phone,
        String status
    ) {}

    /** Một tài khoản trong danh sách ở màn hình duyệt tài khoản. */
    public record AccountResponse(
        Long id,
        String username,
        String fullName,
        String email,
        String phone,
        String status,
        java.time.Instant createdAt,
        String reviewedByName,
        java.time.Instant reviewedAt
    ) {}

    public record AuthResponse(
        String token,
        UserProfileResponse user
    ) {}
}
