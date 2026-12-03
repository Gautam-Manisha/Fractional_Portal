package com.realestate.portal.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.realestate.portal.auth.dto.LoginRequest;
import com.realestate.portal.auth.dto.RegisterRequest;
import com.realestate.portal.security.JwtService;
import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.user.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @BeforeEach
    void cleanDatabase() {
        userRepository.deleteAll();
    }

    @Test
    void fullRegistrationLoginAndProfileFlowWithRealDatabaseAndJwt() throws Exception {
        String rawPassword = "strongPassword123";
        RegisterRequest registerRequest = new RegisterRequest(
                "Alice Investor",
                "Alice@Example.com",
                rawPassword,
                null
        );

        // 1. Register user through actual API
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("alice@example.com"))
                .andExpect(jsonPath("$.data.role").value("INVESTOR"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        // 2 & 3. Verify user is saved in H2 database with BCrypt-encoded password and timestamps
        User savedUser = userRepository.findByEmail("alice@example.com").orElseThrow();
        assertEquals("Alice Investor", savedUser.getName());
        assertEquals(Role.INVESTOR, savedUser.getRole());
        assertNotNull(savedUser.getCreatedAt());
        assertNotNull(savedUser.getUpdatedAt());
        assertNotEquals(rawPassword, savedUser.getPassword());
        assertTrue(savedUser.getPassword().startsWith("$2"));
        assertTrue(passwordEncoder.matches(rawPassword, savedUser.getPassword()));

        // 4 & 5. Login with valid credentials and receive valid JWT
        LoginRequest loginRequest = new LoginRequest("alice@example.com", rawPassword);
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Login successful"))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.email").value("alice@example.com"))
                .andExpect(jsonPath("$.data.user.password").doesNotExist())
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = loginJson.path("data").path("token").asText();
        assertTrue(jwtService.isTokenValid(token));
        assertEquals("alice@example.com", jwtService.extractEmail(token));
        assertEquals(Role.INVESTOR, jwtService.extractRole(token));

        // 6. Access GET /api/users/me using that real JWT
        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(savedUser.getId()))
                .andExpect(jsonPath("$.data.email").value("alice@example.com"))
                .andExpect(jsonPath("$.data.role").value("INVESTOR"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void protectedEndpointRejectsMissingInvalidAndExpiredTokensWith401() throws Exception {
        // 7. Missing token -> 401 ErrorResponse
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Authentication is required"))
                .andExpect(jsonPath("$.path").value("/api/users/me"))
                .andExpect(jsonPath("$.timestamp").exists());

        // 8. Invalid token -> 401 ErrorResponse
        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid or expired JWT token"))
                .andExpect(jsonPath("$.path").value("/api/users/me"))
                .andExpect(jsonPath("$.timestamp").exists());

        // 9. Expired token -> 401 ErrorResponse
        String expiredToken = Jwts.builder()
                .subject("alice@example.com")
                .claim("role", "INVESTOR")
                .issuedAt(new Date(System.currentTimeMillis() - 10_000L))
                .expiration(new Date(System.currentTimeMillis() - 5_000L))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid or expired JWT token"))
                .andExpect(jsonPath("$.path").value("/api/users/me"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void rejectsAdminRegistrationAndDuplicateEmailAndEnforcesDbUniqueness() throws Exception {
        // 10. ADMIN registration rejected with 400 ErrorResponse
        RegisterRequest adminRequest = new RegisterRequest(
                "Admin Attempt", "admin@example.com", "strongPassword123", Role.ADMIN
        );
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("ADMIN registration is not allowed"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"))
                .andExpect(jsonPath("$.timestamp").exists());

        // 11. Duplicate email rejected with 409 ErrorResponse
        RegisterRequest first = new RegisterRequest(
                "Alice", "alice@example.com", "strongPassword123", Role.INVESTOR
        );
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(first)))
                .andExpect(status().isCreated());

        RegisterRequest duplicate = new RegisterRequest(
                "Alice Clone", "ALICE@example.com", "strongPassword123", Role.BROKER
        );
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Email is already registered"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"))
                .andExpect(jsonPath("$.timestamp").exists());

        // Also verify JPA/H2 unique constraint at the database layer
        User duplicateEntity = new User("Direct", "alice@example.com", "hashed", Role.INVESTOR);
        assertThrows(DataIntegrityViolationException.class, () -> userRepository.saveAndFlush(duplicateEntity));
    }

    @Test
    void roleAuthorizationAndConsistentErrorResponsesForAllStatusCodes() throws Exception {
        String investorToken = registerAndLogin("Alice Investor", "inv@example.com", Role.INVESTOR);
        String brokerToken = registerAndLogin("Bob Broker", "broker@example.com", Role.BROKER);

        User adminUser = userRepository.save(new User(
                "System Admin", "admin@example.com", passwordEncoder.encode("adminPass123"), Role.ADMIN
        ));
        String adminToken = jwtService.generateToken(adminUser);

        // 12. Role authorization end-to-end
        mockMvc.perform(get("/api/integration-test/investor")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + investorToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/integration-test/broker")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + brokerToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/integration-test/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 403 Forbidden for wrong role
        mockMvc.perform(get("/api/integration-test/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + investorToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("You do not have permission to access this resource"))
                .andExpect(jsonPath("$.path").value("/api/integration-test/admin"))
                .andExpect(jsonPath("$.timestamp").exists());

        // 400 Bad Request (Bean Validation)
        RegisterRequest invalidRequest = new RegisterRequest("", "bad-email", "123", null);
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"))
                .andExpect(jsonPath("$.errors.email").exists());

        // 401 Unauthorized (wrong login password)
        LoginRequest wrongPassword = new LoginRequest("inv@example.com", "wrongPassword");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPassword)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.path").value("/api/auth/login"));

        // 404 Not Found (unmapped path while authenticated)
        mockMvc.perform(get("/api/non-existent-endpoint")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + investorToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Resource not found"))
                .andExpect(jsonPath("$.path").value("/api/non-existent-endpoint"))
                .andExpect(jsonPath("$.timestamp").exists());

        // 500 Internal Server Error
        mockMvc.perform(get("/api/integration-test/boom")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + investorToken))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(jsonPath("$.path").value("/api/integration-test/boom"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    private String registerAndLogin(String name, String email, Role role) throws Exception {
        String password = "strongPassword123";
        RegisterRequest register = new RegisterRequest(name, email, password, role);
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        LoginRequest login = new LoginRequest(email, password);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.path("data").path("token").asText();
    }

    @TestConfiguration
    static class IntegrationTestConfig {

        @Bean
        IntegrationTestController integrationTestController() {
            return new IntegrationTestController();
        }
    }

    @RestController
    @RequestMapping("/api/integration-test")
    static class IntegrationTestController {

        @PreAuthorize("hasRole('INVESTOR')")
        @GetMapping("/investor")
        public String investorEndpoint() {
            return "ok";
        }

        @PreAuthorize("hasRole('BROKER')")
        @GetMapping("/broker")
        public String brokerEndpoint() {
            return "ok";
        }

        @PreAuthorize("hasRole('ADMIN')")
        @GetMapping("/admin")
        public String adminEndpoint() {
            return "ok";
        }

        @GetMapping("/boom")
        public String boom() {
            throw new RuntimeException("simulated failure");
        }
    }
}
