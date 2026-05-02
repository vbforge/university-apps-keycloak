package com.vbforge.professor.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Spring Boot auto-creates ClientRegistrationRepository from application.yml.
     * We inject it here so OidcClientInitiatedLogoutSuccessHandler can use it
     * to look up the end_session_endpoint from Keycloak's discovery document.
     */
    private final ClientRegistrationRepository clientRegistrationRepository;

    public SecurityConfig(ClientRegistrationRepository clientRegistrationRepository) {
        this.clientRegistrationRepository = clientRegistrationRepository;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/access-denied").permitAll()
                        .anyRequest().authenticated()
                )
                .oauth2Login(oauth2 -> oauth2
                        .defaultSuccessUrl("/home", true)
                        .userInfoEndpoint(userInfo -> userInfo
                                .oidcUserService(oidcUserService())
                        )
                )
                /*
                 * OIDC RP-Initiated Logout — correct approach for Keycloak 18+.
                 *
                 * OLD (broken):
                 *   .logoutSuccessUrl("http://localhost:8080/realms/university-realm/
                 *       protocol/openid-connect/logout?redirect_uri=http://localhost:8082")
                 *
                 *   This is the legacy logout endpoint. Keycloak 18+ requires id_token_hint
                 *   for automatic redirect. Without it → logout-confirm page → info.ftl →
                 *   Keycloak account console. The user ends up at Keycloak, not your app.
                 *
                 * NEW (correct):
                 *   OidcClientInitiatedLogoutSuccessHandler does the following automatically:
                 *   1. Reads end_session_endpoint from Keycloak's OpenID discovery doc
                 *      at /.well-known/openid-configuration — no hardcoded URLs
                 *   2. Appends id_token_hint (the current user's ID token)
                 *   3. Appends post_logout_redirect_uri (set below)
                 *   4. Keycloak validates id_token_hint, destroys the SSO session for
                 *      ALL connected apps, and redirects to post_logout_redirect_uri
                 *
                 *   Result: Logout → Keycloak ends session → browser lands on
                 *   http://localhost:8082 → Spring sees unauthenticated request →
                 *   redirects to /home → Keycloak login page. Clean flow, no account UI.
                 */
                .logout(logout -> logout
                        .logoutSuccessHandler(oidcLogoutSuccessHandler())
                        .permitAll()
                )
                .exceptionHandling(ex -> ex
                        .accessDeniedPage("/access-denied")
                );

        return http.build();
    }

    @Bean
    public OidcClientInitiatedLogoutSuccessHandler oidcLogoutSuccessHandler() {
        OidcClientInitiatedLogoutSuccessHandler handler =
                new OidcClientInitiatedLogoutSuccessHandler(clientRegistrationRepository);
        // After Keycloak terminates the SSO session, redirect back to professor-app root.
        // Spring then redirects /home → Keycloak login page as normal.
        handler.setPostLogoutRedirectUri("http://localhost:8082");
        return handler;
    }

    /**
     * Extracts realm roles from the Keycloak token.
     * Keycloak puts roles under: "realm_access": { "roles": ["PROFESSOR", ...] }
     */
    @Bean
    public OAuth2UserService<OidcUserRequest, OidcUser> oidcUserService() {
        OidcUserService delegate = new OidcUserService();

        return (userRequest) -> {
            OidcUser oidcUser = delegate.loadUser(userRequest);

            Map<String, Object> realmAccess = oidcUser.getClaimAsMap("realm_access");
            List<String> roles = (List<String>) realmAccess.getOrDefault("roles", List.of());

            Collection<GrantedAuthority> authorities = roles.stream()
                    .map(SimpleGrantedAuthority::new)
                    .collect(Collectors.toList());

            return new DefaultOidcUser(authorities, oidcUser.getIdToken(), oidcUser.getUserInfo());
        };
    }
}