package com.vbforge.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
 
/**
 * Response body returned after a successful registration.
 *
 * Keeping it simple: just a message and the assigned role.
 * We deliberately do NOT return the Keycloak user ID or any internal details.
 */
@Data
@AllArgsConstructor
public class RegisterResponse {
 
    private String message;
    private String username;
    private String role;

}