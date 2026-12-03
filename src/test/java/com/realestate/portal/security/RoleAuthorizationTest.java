package com.realestate.portal.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.realestate.portal.config.SecurityConfig;
import com.realestate.portal.exception.GlobalExceptionHandler;
import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(RoleAuthorizationTest.TestRoleProtectedController.class)
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtAuthenticationFilter.class,
        SecurityErrorResponseWriter.class,
        JwtService.class,
        RoleAuthorizationTest.Config.class
})
@ActiveProfiles("test")
class RoleAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Test
    void adminRoleCanAccessAdminEndpoint() throws Exception {
        String token = jwtService.generateToken(new User("Admin", "admin@example.com", "h", Role.ADMIN));

        mockMvc.perform(get("/api/test-roles/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void brokerRoleCanAccessBrokerEndpoint() throws Exception {
        String token = jwtService.generateToken(new User("Broker", "broker@example.com", "h", Role.BROKER));

        mockMvc.perform(get("/api/test-roles/broker")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void investorRoleCanAccessInvestorEndpoint() throws Exception {
        String token = jwtService.generateToken(new User("Investor", "inv@example.com", "h", Role.INVESTOR));

        mockMvc.perform(get("/api/test-roles/investor")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void incorrectRoleReturns403WithErrorResponse() throws Exception {
        String investorToken =
                jwtService.generateToken(new User("Investor", "inv@example.com", "h", Role.INVESTOR));

        mockMvc.perform(get("/api/test-roles/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + investorToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("You do not have permission to access this resource"))
                .andExpect(jsonPath("$.path").value("/api/test-roles/admin"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @TestConfiguration
    static class Config {
        @Bean
        TestRoleProtectedController testRoleProtectedController() {
            return new TestRoleProtectedController();
        }
    }

    @RestController
    @RequestMapping("/api/test-roles")
    static class TestRoleProtectedController {

        @PreAuthorize("hasRole('ADMIN')")
        @GetMapping("/admin")
        public String adminOnly() {
            return "admin-ok";
        }

        @PreAuthorize("hasRole('BROKER')")
        @GetMapping("/broker")
        public String brokerOnly() {
            return "broker-ok";
        }

        @PreAuthorize("hasRole('INVESTOR')")
        @GetMapping("/investor")
        public String investorOnly() {
            return "investor-ok";
        }
    }
}
