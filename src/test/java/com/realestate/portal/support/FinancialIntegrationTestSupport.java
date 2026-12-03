package com.realestate.portal.support;

import com.realestate.portal.holding.entity.Holding;
import com.realestate.portal.holding.repository.HoldingRepository;
import com.realestate.portal.property.entity.Property;
import com.realestate.portal.property.entity.PropertyStatus;
import com.realestate.portal.property.repository.PropertyRepository;
import com.realestate.portal.security.AuthenticatedInvestorPrincipal;
import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.user.repository.UserRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Shared fixtures for Member 4 tests. Every row created here is named with the M4- or m4- prefix.
 * Teardown deletes only those rows and all Member 4 financial rows, so Member 3's own test setup
 * (which deletes users, properties and holdings) still runs cleanly afterwards.
 */
public abstract class FinancialIntegrationTestSupport {

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected PropertyRepository propertyRepository;

    @Autowired
    protected HoldingRepository holdingRepository;

    @Autowired
    protected JdbcTemplate jdbc;

    protected User investor(String label) {
        return userRepository.save(new User(
                label, "m4-" + label + "-" + UUID.randomUUID() + "@test.local", "hash", Role.INVESTOR));
    }

    protected Property property(String label, long totalUnits, long availableUnits, String pricePerUnit,
                                PropertyStatus status) {
        return propertyRepository.save(new Property(
                "M4-" + label, "Test City", totalUnits, availableUnits, new BigDecimal(pricePerUnit), status));
    }

    protected Holding holding(Long investorId, Long propertyId, long units) {
        return holdingRepository.save(new Holding(investorId, propertyId, units));
    }

    protected void authenticateAs(User user) {
        AuthenticatedInvestorPrincipal principal =
                new AuthenticatedInvestorPrincipal(user.getId(), user.getEmail(), user.getRole());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void cleanFinancialFixtures() {
        SecurityContextHolder.clearContext();
        jdbc.update("DELETE FROM payouts");
        jdbc.update("DELETE FROM property_sales");
        jdbc.update("DELETE FROM ledger_entries");
        jdbc.update("DELETE FROM wallets");
        jdbc.update("DELETE FROM investments WHERE property_id IN (SELECT id FROM properties WHERE name LIKE 'M4-%')");
        jdbc.update("DELETE FROM holdings WHERE property_id IN (SELECT id FROM properties WHERE name LIKE 'M4-%')");
        jdbc.update("DELETE FROM properties WHERE name LIKE 'M4-%'");
        jdbc.update("DELETE FROM users WHERE email LIKE 'm4-%@test.local'");
    }
}
