package com.vbforge.auth.exception;

/**
 * Thrown by the service layer when a registration attempt violates business rules.
 *
 * Examples:
 *  - PROFESSOR role requested without a valid invite code
 *  - PROFESSOR role requested with a non-university email
 *  - Username already exists in Keycloak
 *
 * Using a custom exception keeps our service clean — instead of returning magic strings
 * or null, we throw a descriptive exception that the GlobalExceptionHandler converts
 * into a proper HTTP 400 response.
 */
public class RegistrationException extends RuntimeException {
 
    public RegistrationException(String message) {
        super(message);
    }
}