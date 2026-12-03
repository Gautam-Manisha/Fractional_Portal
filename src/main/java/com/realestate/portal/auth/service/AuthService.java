package com.realestate.portal.auth.service;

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
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles user registration and login business logic.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * Registers a new user with a hashed password and validated role.
     *
     * @param request registration details
     * @return safe user response without password
     */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new DuplicateEmailException("Email is already registered");
        }

        Role assignedRole = resolveRegistrationRole(request.getRole());
        String encodedPassword = passwordEncoder.encode(request.getPassword());

        User user = new User(
                request.getName().trim(),
                normalizedEmail,
                encodedPassword,
                assignedRole
        );

        User savedUser = userRepository.save(user);
        return UserResponse.fromUser(savedUser);
    }

    /**
     * Authenticates a user by email and password and issues a JWT token.
     *
     * @param request login credentials
     * @return JWT token and safe user details
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, UserResponse.fromUser(user));
    }

    private Role resolveRegistrationRole(Role requestedRole) {
        if (requestedRole == null) {
            return Role.INVESTOR;
        }
        if (requestedRole == Role.ADMIN) {
            throw new InvalidRoleException("ADMIN registration is not allowed");
        }
        return requestedRole;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
