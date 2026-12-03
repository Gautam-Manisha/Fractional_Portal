package com.realestate.portal.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.realestate.portal.auth.dto.AuthResponse;
import com.realestate.portal.auth.dto.LoginRequest;
import com.realestate.portal.auth.dto.RegisterRequest;
import com.realestate.portal.exception.DuplicateEmailException;
import com.realestate.portal.exception.InvalidCredentialsException;
import com.realestate.portal.exception.InvalidRoleException;
import com.realestate.portal.security.JwtService;
import com.realestate.portal.user.dto.UserResponse;
import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Spy
    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthService authService;

    @Test
    void registerSuccessWithBrokerRole() {
        RegisterRequest request = new RegisterRequest(
                "Bob Broker",
                "bob@example.com",
                "strongPass123",
                Role.BROKER
        );

        when(userRepository.findByEmail("bob@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        UserResponse response = authService.register(request);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals("Bob Broker", response.getName());
        assertEquals("bob@example.com", response.getEmail());
        assertEquals(Role.BROKER, response.getRole());
    }

    @Test
    void registerDefaultsRoleToInvestorWhenOmitted() {
        RegisterRequest request = new RegisterRequest(
                "Alice Investor",
                "alice@example.com",
                "strongPass123",
                null
        );

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(2L);
            return saved;
        });

        UserResponse response = authService.register(request);

        assertEquals(Role.INVESTOR, response.getRole());
    }

    @Test
    void registerStoresPasswordAsBCryptHash() {
        String rawPassword = "strongPass123";
        RegisterRequest request = new RegisterRequest(
                "Alice Investor",
                "alice@example.com",
                rawPassword,
                Role.INVESTOR
        );

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());

        String storedHash = userCaptor.getValue().getPassword();
        assertNotNull(storedHash);
        assertNotEquals(rawPassword, storedHash);
        assertTrue(storedHash.startsWith("$2"));
        assertTrue(passwordEncoder.matches(rawPassword, storedHash));
    }

    @Test
    void registerRejectsDuplicateEmail() {
        RegisterRequest request = new RegisterRequest(
                "Alice Investor",
                "alice@example.com",
                "strongPass123",
                Role.INVESTOR
        );

        when(userRepository.findByEmail("alice@example.com"))
                .thenReturn(Optional.of(new User("Existing", "alice@example.com", "hash", Role.INVESTOR)));

        assertThrows(DuplicateEmailException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void registerRejectsAdminRole() {
        RegisterRequest request = new RegisterRequest(
                "Admin Wannabe",
                "admin@example.com",
                "strongPass123",
                Role.ADMIN
        );

        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.empty());

        assertThrows(InvalidRoleException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void loginSuccessReturnsAuthResponseWithJwt() {
        String rawPassword = "strongPass123";
        User storedUser = new User(
                "Alice Investor",
                "alice@example.com",
                passwordEncoder.encode(rawPassword),
                Role.INVESTOR
        );
        storedUser.setId(5L);

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(storedUser));
        when(jwtService.generateToken(storedUser)).thenReturn("signed.jwt.token");

        AuthResponse response = authService.login(new LoginRequest("alice@example.com", rawPassword));

        assertNotNull(response);
        assertEquals("signed.jwt.token", response.getToken());
        assertNotNull(response.getUser());
        assertEquals(5L, response.getUser().getId());
        assertEquals("Alice Investor", response.getUser().getName());
        assertEquals("alice@example.com", response.getUser().getEmail());
        assertEquals(Role.INVESTOR, response.getUser().getRole());
    }

    @Test
    void loginRejectsInvalidPassword() {
        User storedUser = new User(
                "Alice Investor",
                "alice@example.com",
                passwordEncoder.encode("correctPass123"),
                Role.INVESTOR
        );

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(storedUser));

        assertThrows(
                InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("alice@example.com", "wrongPass123"))
        );
    }
}
