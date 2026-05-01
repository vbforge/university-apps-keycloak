package com.vbforge.auth.service.impl;

import com.vbforge.auth.dto.RegisterRequest;
import com.vbforge.auth.dto.RegisterResponse;
import com.vbforge.auth.exception.RegistrationException;
import com.vbforge.auth.service.AuthService;
import jakarta.ws.rs.core.Response;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UsersResource;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * Implements user registration via the Keycloak Admin REST API.
 *
 * FLOW for each registration:
 *  1. Validate role-based business rules (email domain, invite code)
 *  2. Build a UserRepresentation (Keycloak's user object)
 *  3. POST it to Keycloak → get back a 201 response with Location header
 *  4. Extract the new user's ID from that Location header
 *  5. Set the user's password using CredentialRepresentation
 *  6. Look up the realm role (STUDENT or PROFESSOR) by name
 *  7. Assign that role to the user
 */
@Service
public class AuthServiceImpl implements AuthService {

    // Injected from application.yml
    @Value("${app.keycloak.realm}")
    private String realm;

    @Value("${registration.professor-email-domain}")
    private String professorEmailDomain;

    @Value("${registration.professor-invite-code}")
    private String professorInviteCode;

    // The Keycloak admin client bean from KeycloakAdminConfig
    private final Keycloak keycloak;

    public AuthServiceImpl(Keycloak keycloak) {
        this.keycloak = keycloak;
    }

    @Override
    public RegisterResponse register(RegisterRequest request) {

        // ── Step 1: Validate role-based business rules ──────────────────────────
        validateRoleRules(request);

        // ── Step 2: Get the realm resource (our working object for this realm) ──
        RealmResource realmResource = keycloak.realm(realm);
        UsersResource usersResource = realmResource.users();

        // ── Step 3: Build the Keycloak UserRepresentation ────────────────────────
        UserRepresentation user = buildUser(request);

        // ── Step 4: Create the user in Keycloak ──────────────────────────────────
        //   Keycloak returns 201 Created with a Location header containing the new user ID.
        //   It returns 409 Conflict if the username already exists.
        Response response = usersResource.create(user);

        if (response.getStatus() == 409) {
            throw new RegistrationException("Username '" + request.getUsername() + "' is already taken.");
        }
        if (response.getStatus() != 201) {
            throw new RegistrationException(
                    "Failed to create user in Keycloak. Status: " + response.getStatus()
            );
        }

        // ── Step 5: Extract the new user's ID from the Location header ───────────
        //   Location header looks like: http://localhost:8080/admin/realms/university-realm/users/{userId}
        String userId = extractUserIdFromLocation(response);

        // ── Step 6: Set the password ──────────────────────────────────────────────
        setPassword(usersResource, userId, request.getPassword());

        // ── Step 7: Assign the realm role ─────────────────────────────────────────
        assignRealmRole(realmResource, userId, request.getRole());

        return new RegisterResponse(
                "Registration successful! You can now log in.",
                request.getUsername(),
                request.getRole()
        );
    }

    // ─────────────────────────────────────────────────────────────────────────────
    //  PRIVATE HELPERS
    // ─────────────────────────────────────────────────────────────────────────────

    /**
     * Enforces the registration security rules:
     *  - STUDENT: anyone can register
     *  - PROFESSOR: must have a university.com email AND the correct invite code
     *
     * WHY we do this in the service and not in the DTO?
     *   The DTO only validates format (is it an email? is role STUDENT or PROFESSOR?).
     *   Business logic (what emails are allowed for what roles) belongs in the service.
     */
    private void validateRoleRules(RegisterRequest request) {
        if ("PROFESSOR".equals(request.getRole())) {

            // Check email domain
            if (!request.getEmail().endsWith(professorEmailDomain)) {
                throw new RegistrationException(
                        "Professor registration requires an email ending with " + professorEmailDomain
                );
            }

            // Check invite code
            if (request.getInviteCode() == null || !professorInviteCode.equals(request.getInviteCode())) {
                throw new RegistrationException(
                        "Invalid or missing invite code for professor registration."
                );
            }
        }
        // STUDENT: no additional checks — anyone can register
    }

    /**
     * Builds a Keycloak UserRepresentation from our RegisterRequest.
     *
     * Key points:
     *  - enabled = true means the user can log in immediately after registration
     *  - emailVerified = true skips the email verification step (fine for this demo)
     *  - We do NOT set the password here — Keycloak requires a separate credential call
     */
    private UserRepresentation buildUser(RegisterRequest request) {
        UserRepresentation user = new UserRepresentation();
        user.setUsername(request.getUsername());
        user.setEmail(request.getEmail());
        user.setEnabled(true);
        user.setEmailVerified(true);  // skip email verification for this demo
        return user;
    }

    /**
     * Extracts the new user's UUID from the Location response header.
     *
     * Keycloak returns:
     *   Location: http://localhost:8080/admin/realms/university-realm/users/abc123-...
     *
     * We split on "/" and take the last segment to get just the UUID.
     */
    private String extractUserIdFromLocation(Response response) {
        String location = response.getLocation().toString();
        String[] parts = location.split("/");
        return parts[parts.length - 1];
    }

    /**
     * Sets a permanent password for the newly created user.
     *
     * CredentialRepresentation is Keycloak's model for storing credentials.
     *  - type = "password"
     *  - temporary = false → user is not forced to change password on first login
     */
    private void setPassword(UsersResource usersResource, String userId, String rawPassword) {
        CredentialRepresentation credential = new CredentialRepresentation();
        credential.setType(CredentialRepresentation.PASSWORD);
        credential.setValue(rawPassword);
        credential.setTemporary(false);

        usersResource.get(userId).resetPassword(credential);
    }

    /**
     * Assigns a realm-level role to the user.
     *
     * HOW Keycloak role assignment works:
     *  1. Look up the RoleRepresentation by role name (STUDENT or PROFESSOR)
     *  2. Get the user's role-mappings resource
     *  3. Add the role to the realmLevel() mapping
     *
     * WHY Collections.singletonList?
     *   The API accepts a List because you can assign multiple roles at once.
     *   We only assign one role per registration, so we wrap it in a single-element list.
     */
    private void assignRealmRole(RealmResource realmResource, String userId, String roleName) {
        // Look up the role in the realm by name
        RoleRepresentation role = realmResource.roles()
                .get(roleName)
                .toRepresentation();

        // Assign it to the user
        realmResource.users()
                .get(userId)
                .roles()
                .realmLevel()
                .add(Collections.singletonList(role));
    }
}
























