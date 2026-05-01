package com.vbforge.auth.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

/**
 * Centralized exception handler.
 *
 * @RestControllerAdvice means this class intercepts exceptions from ALL controllers
 * and converts them into clean JSON error responses.
 *
 * WHY this is better than try/catch in every controller:
 *  - Single place to manage all error formats
 *  - Controllers stay clean (no error handling logic)
 *  - Consistent JSON structure for all error cases
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handles our own business rule violations.
     * Returns HTTP 400 with a descriptive message.
     *
     * Example response:
     * {
     *   "error": "Professor registration requires an email ending with @university.com"
     * }
     */
    @ExceptionHandler(RegistrationException.class)
    public ResponseEntity<Map<String, String>> handleRegistrationException(RegistrationException ex) {
        Map<String, String> body = new HashMap<>();
        body.put("error", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * Handles @Valid validation failures (e.g. blank username, bad email format).
     * Returns HTTP 400 with a map of field → error message.
     *
     * Example response:
     * {
     *   "email": "Email must be a valid email address",
     *   "password": "Password must be at least 6 characters"
     * }
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationErrors(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String field = ((FieldError) error).getField();
            String message = error.getDefaultMessage();
            errors.put(field, message);
        });
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errors);
    }

    /**
     * Catch-all for unexpected errors.
     * Returns HTTP 500 to avoid leaking stack traces to the client.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleGenericException(Exception ex) {
        Map<String, String> body = new HashMap<>();
        body.put("error", "An unexpected error occurred. Please try again later.");
        // In production: log ex here (not print to console)
        ex.printStackTrace();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

}
