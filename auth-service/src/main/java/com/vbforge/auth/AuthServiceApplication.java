package com.vbforge.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;


/**
 * Entry point for the auth-service.
 *
 * Responsibilities:
 *  - Accept user registration requests (POST /api/auth/register)
 *  - Validate role-based registration rules
 *  - Create users in Keycloak via the Admin REST API
 *  - Assign the correct realm role (STUDENT or PROFESSOR)
 *
 * This service does NOT use a local database — Keycloak is the only store.
 */
@SpringBootApplication
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }

}
