package com.realestate.portal.security;

import com.realestate.portal.common.exception.UnauthorizedInvestorException;
import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

/**
 * Resolves and validates the authenticated investor from Spring SecurityContext.
 */
@Component
public class CurrentInvestorProvider {

    private final UserRepository userRepository;

    public CurrentInvestorProvider(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Long requireAuthenticatedInvestorId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new UnauthorizedInvestorException("Authenticated investor is required");
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof AuthenticatedInvestorPrincipal customPrincipal) {
            verifyInvestorRole(customPrincipal.getRole());
            return verifyExistingUser(customPrincipal.getUserId());
        }

        if (principal instanceof User user) {
            verifyInvestorRole(user.getRole());
            return verifyExistingUser(user.getId());
        }

        if (principal instanceof UserDetails userDetails) {
            User user = userRepository.findByEmail(userDetails.getUsername())
                    .orElseThrow(() -> new UnauthorizedInvestorException("Authenticated user not found"));
            verifyInvestorRole(user.getRole());
            return user.getId();
        }

        if (principal instanceof String username && !"anonymousUser".equalsIgnoreCase(username)) {
            User user = userRepository.findByEmail(username)
                    .orElseThrow(() -> new UnauthorizedInvestorException("Authenticated user not found"));
            verifyInvestorRole(user.getRole());
            return user.getId();
        }

        throw new UnauthorizedInvestorException("Unsupported authentication principal");
    }

    private Long verifyExistingUser(Long userId) {
        if (userId == null) {
            throw new UnauthorizedInvestorException("Authenticated investor ID is missing");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedInvestorException("Authenticated user not found"));
        verifyInvestorRole(user.getRole());
        return user.getId();
    }

    private void verifyInvestorRole(Role role) {
        if (role != Role.INVESTOR) {
            throw new UnauthorizedInvestorException(
                    HttpStatus.FORBIDDEN,
                    "Only users with INVESTOR role can perform investment operations"
            );
        }
    }
}
