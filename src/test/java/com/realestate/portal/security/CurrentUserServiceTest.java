package com.realestate.portal.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.realestate.portal.exception.InvalidCredentialsException;
import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.user.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class CurrentUserServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CurrentUserService currentUserService;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getCurrentUserAndIdReturnAuthenticatedUser() {
        User user = new User("Alice", "alice@example.com", "hash", Role.INVESTOR);
        user.setId(42L);
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "alice@example.com",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_INVESTOR"))
                )
        );

        assertEquals(user, currentUserService.getCurrentUser());
        assertEquals(42L, currentUserService.getCurrentUserId());
    }

    @Test
    void getCurrentUserThrowsWhenUnauthenticated() {
        SecurityContextHolder.clearContext();

        assertThrows(InvalidCredentialsException.class, () -> currentUserService.getCurrentUser());
    }
}
