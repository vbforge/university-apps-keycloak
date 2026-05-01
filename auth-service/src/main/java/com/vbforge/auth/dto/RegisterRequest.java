package com.vbforge.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Incoming registration request body.
 *
 * Validation annotations run BEFORE the service layer.
 * If any field fails validation, Spring returns 400 Bad Request automatically —
 * your service code never even sees the bad data.
 */
@Data
public class RegisterRequest {

    @NotBlank(message = "Username is required")
    @Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters")
    private String username;

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 6, message = "Password must be at least 6 characters")
    private String password;

    /**
     * Must be exactly "STUDENT" or "PROFESSOR".
     * Pattern validation prevents users from sending arbitrary role strings.
     */
    @NotBlank(message = "Role is required")
    @Pattern(regexp = "STUDENT|PROFESSOR", message = "Role must be STUDENT or PROFESSOR")
    private String role;

    /**
     * Only required when role = PROFESSOR.
     * May be null for STUDENT registrations — the service layer checks it.
     */
    private String inviteCode;

}
