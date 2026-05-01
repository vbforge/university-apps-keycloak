package com.vbforge.auth.service;

import com.vbforge.auth.dto.RegisterRequest;
import com.vbforge.auth.dto.RegisterResponse;

/**
 * Contract for the registration service.
 *
 * WHY use an interface?
 *   Clean architecture best practice: the controller depends on this interface,
 *   not on the concrete implementation. This makes the code easier to test
 *   (you can mock the interface) and swap implementations without touching the controller.
 */
public interface AuthService {

    /**
     * Registers a new user in Keycloak.
     *
     * @param request the validated registration payload
     * @return a response with the result message, username, and assigned role
     * @throws com.vbforge.auth.exception.RegistrationException if business rules are violated
     */
    RegisterResponse register(RegisterRequest request);

}
