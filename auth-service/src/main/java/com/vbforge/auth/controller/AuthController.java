package com.vbforge.auth.controller;

import com.vbforge.auth.dto.RegisterRequest;
import com.vbforge.auth.dto.RegisterResponse;
import com.vbforge.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * Handles user registration.
 *
 * TWO endpoints:
 *   GET  /register         → Serves the registration HTML form (Thymeleaf)
 *   POST /api/auth/register → Accepts JSON registration payload, returns JSON response
 *
 * WHY @Controller (not @RestController)?
 *   We need @Controller because GET /register returns a view name ("register"),
 *   which Thymeleaf resolves to register.html.
 *   The POST endpoint is annotated with @ResponseBody to return JSON for that specific method.
 */
@Controller
@RequestMapping
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Serves the registration HTML page.
     * Accessible at: http://localhost:8083/register
     */
    @GetMapping("/register")
    public String registerPage() {
        return "register";
    }

    /**
     * Processes the registration request.
     *
     * @Valid triggers bean validation on RegisterRequest before the method body runs.
     * If validation fails, Spring throws MethodArgumentNotValidException,
     * which GlobalExceptionHandler catches and converts to a 400 response.
     *
     * If everything passes, the service creates the user in Keycloak and returns 200 OK.
     */
    @PostMapping("/api/auth/register")
    @ResponseBody
    public ResponseEntity<RegisterResponse> register(@Valid @RequestBody RegisterRequest request) {
        RegisterResponse response = authService.register(request);
        return ResponseEntity.ok(response);
    }


}















