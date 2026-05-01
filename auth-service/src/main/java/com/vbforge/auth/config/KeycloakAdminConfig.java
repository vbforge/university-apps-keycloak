package com.vbforge.auth.config;

import org.keycloak.OAuth2Constants;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Creates and exposes a Keycloak admin client as a Spring Bean.
 *
 * HOW IT WORKS:
 *   KeycloakBuilder constructs a client that authenticates with Keycloak using the
 *   admin-cli client and the admin username/password from application.yml.
 *
 *   Once authenticated, the client holds a token it uses for every Admin REST API call
 *   (create user, set password, assign role, etc.).
 *
 * WHY admin-cli?
 *   admin-cli is a special Keycloak client that already exists in the master realm
 *   and supports direct-access grants (resource-owner password flow).
 *   This allows service-to-service calls without a browser redirect.
 *
 * SECURITY NOTE:
 *   Never commit the admin password to version control.
 *   In production: inject via environment variable or a secrets manager.
 */
@Configuration
public class KeycloakAdminConfig {

    @Value("${app.keycloak.server-url}")
    private String serverUrl;

    @Value("${app.keycloak.admin.client-id}")
    private String clientId;

    @Value("${app.keycloak.admin.username}")
    private String adminUsername;

    @Value("${app.keycloak.admin.password}")
    private String adminPassword;

    @Bean
    public Keycloak keycloak() {
        return KeycloakBuilder.builder()
                .serverUrl(serverUrl)
                .realm("master")                         // admin-cli lives in the master realm; ← WHERE you authenticate (admin-cli always lives in master)
                .clientId(clientId)                      // admin-cli; ← WHO you are authenticating as
                .grantType(OAuth2Constants.PASSWORD)     // resource-owner password grant
                .username(adminUsername)
                .password(adminPassword)
                .build();
    }
}

















