package com.realestate.portal.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.realestate.portal.auth.dto.AuthResponse;
import com.realestate.portal.auth.dto.LoginRequest;
import com.realestate.portal.auth.dto.RegisterRequest;
import com.realestate.portal.auth.service.AuthService;
import com.realestate.portal.config.SecurityConfig;
import com.realestate.portal.exception.DuplicateEmailException;
import com.realestate.portal.exception.GlobalExceptionHandler;
import com.realestate.portal.exception.InvalidCredentialsException;
import com.realestate.portal.exception.InvalidRoleException;
import com.realestate.portal.security.JwtAuthenticationFilter;
import com.realestate.portal.security.JwtService;
import com.realestate.portal.security.SecurityErrorResponseWriter;
import com.realestate.portal.user.dto.UserResponse;
import com.realestate.portal.user.entity.Role;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        SecurityErrorResponseWriter.class,
        JwtService.class
})
@ActiveProfiles("test")
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthService authService;

    @Test
    void registerReturnsCreatedUserResponse() throws Exception {
        RegisterRequest request = new RegisterRequest(
                "Alice Investor",
                "alice@example.com",
                "strongPass123",
                Role.INVESTOR
        );
        UserResponse response = new UserResponse(
                1L, "Alice Investor", "alice@example.com", Role.INVESTOR, LocalDateTime.now()
        );
        when(authService.register(any(RegisterRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("User registered successfully"))
                .andExpect(jsonPath("$.data.email").value("alice@example.com"))
                .andExpect(jsonPath("$.data.role").value("INVESTOR"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void registerDuplicateEmailReturnsConflict() throws Exception {
        RegisterRequest request = new RegisterRequest(
                "Alice Investor",
                "alice@example.com",
                "strongPass123",
                Role.INVESTOR
        );
        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(new DuplicateEmailException("Email is already registered"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Email is already registered"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void registerAdminRoleReturnsBadRequest() throws Exception {
        RegisterRequest request = new RegisterRequest(
                "Admin User",
                "admin@example.com",
                "strongPass123",
                Role.ADMIN
        );
        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(new InvalidRoleException("ADMIN registration is not allowed"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("ADMIN registration is not allowed"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"));
    }

    @Test
    void registerValidationErrorReturnsBadRequest() throws Exception {
        RegisterRequest invalidRequest = new RegisterRequest("", "not-email", "123", null);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"))
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void loginSuccessReturnsJwtAndUserResponse() throws Exception {
        LoginRequest request = new LoginRequest("alice@example.com", "strongPass123");
        UserResponse userResponse = new UserResponse(
                1L, "Alice Investor", "alice@example.com", Role.INVESTOR, LocalDateTime.now()
        );
        AuthResponse authResponse = new AuthResponse("jwt-token-value", userResponse);
        when(authService.login(any(LoginRequest.class))).thenReturn(authResponse);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Login successful"))
                .andExpect(jsonPath("$.data.token").value("jwt-token-value"))
                .andExpect(jsonPath("$.data.user.email").value("alice@example.com"))
                .andExpect(jsonPath("$.data.user.role").value("INVESTOR"))
                .andExpect(jsonPath("$.data.user.password").doesNotExist());
    }

    @Test
    void loginInvalidCredentialsReturnsUnauthorized() throws Exception {
        LoginRequest request = new LoginRequest("alice@example.com", "wrongPass");
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new InvalidCredentialsException("Invalid email or password"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.path").value("/api/auth/login"));
    }
}
