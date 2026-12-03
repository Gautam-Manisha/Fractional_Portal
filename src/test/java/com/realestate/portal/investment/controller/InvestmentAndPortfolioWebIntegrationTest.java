package com.realestate.portal.investment.controller;

import com.realestate.portal.common.exception.InsufficientBalanceException;
import com.realestate.portal.holding.repository.HoldingRepository;
import com.realestate.portal.investment.repository.InvestmentRepository;
import com.realestate.portal.property.entity.Property;
import com.realestate.portal.property.entity.PropertyStatus;
import com.realestate.portal.property.repository.PropertyRepository;
import com.realestate.portal.security.AuthenticatedInvestorPrincipal;
import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.user.repository.UserRepository;
import com.realestate.portal.wallet.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class InvestmentAndPortfolioWebIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private InvestmentRepository investmentRepository;
    @Autowired
    private HoldingRepository holdingRepository;
    @Autowired
    private PropertyRepository propertyRepository;
    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private WalletService walletService;

    private User investor;
    private User broker;
    private Property approvedProperty;

    @BeforeEach
    void setUp() {
        reset(walletService);
        investmentRepository.deleteAll();
        holdingRepository.deleteAll();
        propertyRepository.deleteAll();
        userRepository.deleteAll();

        investor = userRepository.save(new User("investor@portal.com", "hash", "Test Investor", Role.INVESTOR));
        broker = userRepository.save(new User("broker@portal.com", "hash", "Test Broker", Role.BROKER));
        approvedProperty = propertyRepository.save(new Property(
                "Horizon Mall", "Mumbai", 100L, 50L, new BigDecimal("250.00"), PropertyStatus.APPROVED));
    }

    @Test
    void rejectsUnauthenticatedAndNonInvestorRequests() throws Exception {
        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .header("Idempotency-Key", "UNAUTH-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":10}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/portfolio"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(broker)))
                        .header("Idempotency-Key", "BROKER-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":10}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_INVESTOR"));

        verifyNoInteractions(walletService);
    }

    @Test
    void createsInvestmentIgnoresClientAmountSupportsIdempotentReplayAndPopulatesPortfolio() throws Exception {
        // Attempt to pass tampered "amount": 1.00 — backend must compute 25 * 250.00 = 6250.00
        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(investor)))
                        .header("Idempotency-Key", "WEB-IDEM-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":25,\"amount\":1.00}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.investorId").value(investor.getId()))
                .andExpect(jsonPath("$.propertyId").value(approvedProperty.getId()))
                .andExpect(jsonPath("$.units").value(25))
                .andExpect(jsonPath("$.amount").value(6250.00))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.idempotentReplay").value(false))
                .andExpect(jsonPath("$.holdingUnitsOwned").value(25))
                .andExpect(jsonPath("$.ownershipPercentage").value(25.0));

        // Replay returns 200 OK and does not debit wallet again
        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(investor)))
                        .header("Idempotency-Key", "WEB-IDEM-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":25}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idempotentReplay").value(true))
                .andExpect(jsonPath("$.amount").value(6250.00));

        verify(walletService, times(1)).debitForInvestment(
                eq(investor.getId()), eq(new BigDecimal("6250.00")), eq("INV-" + investor.getId() + "-" + approvedProperty.getId() + "-WEB-IDEM-1"));

        mockMvc.perform(get("/api/portfolio")
                        .with(user(principalFor(investor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.investorId").value(investor.getId()))
                .andExpect(jsonPath("$.totalProperties").value(1))
                .andExpect(jsonPath("$.totalUnitsOwned").value(25))
                .andExpect(jsonPath("$.totalInvestedAmount").value(6250.00))
                .andExpect(jsonPath("$.holdings[0].propertyId").value(approvedProperty.getId()))
                .andExpect(jsonPath("$.holdings[0].propertyName").value("Horizon Mall"))
                .andExpect(jsonPath("$.holdings[0].unitsOwned").value(25))
                .andExpect(jsonPath("$.holdings[0].totalPropertyUnits").value(100))
                .andExpect(jsonPath("$.holdings[0].ownershipPercentage").value(25.0))
                .andExpect(jsonPath("$.holdings[0].investmentAmount").value(6250.00));

        mockMvc.perform(get("/api/portfolio/{propertyId}", approvedProperty.getId())
                        .with(user(principalFor(investor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unitsOwned").value(25))
                .andExpect(jsonPath("$.ownershipPercentage").value(25.0));
    }

    @Test
    void validatesBadRequestsAndInsufficientBalanceViaHttpStatusCodes() throws Exception {
        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(investor)))
                        .header("Idempotency-Key", "BAD-ZERO")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(investor)))
                        .header("Idempotency-Key", "BAD-NEG")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":-4}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(investor)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INVESTMENT"));

        doThrow(new InsufficientBalanceException("Wallet balance too low"))
                .when(walletService).debitForInvestment(eq(investor.getId()), any(), any());

        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(investor)))
                        .header("Idempotency-Key", "LOW-BAL")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":10}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_BALANCE"));

        assertThat(propertyRepository.findById(approvedProperty.getId()).orElseThrow().getAvailableUnits())
                .isEqualTo(50L);

        mockMvc.perform(get("/api/portfolio/{propertyId}", 999999L)
                        .with(user(principalFor(investor))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void supportsBodyIdempotencyRejectsHeaderMismatchEnforcesStatesAndIsolatesInvestorHistory() throws Exception {
        User otherInvestor = userRepository.save(new User("other@portal.com", "hash", "Other Investor", Role.INVESTOR));
        Property soldProperty = propertyRepository.save(new Property(
                "Sold Plaza", "Delhi", 50L, 10L, new BigDecimal("100.00"), PropertyStatus.SOLD));

        // Body idempotencyKey works when header is omitted
        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(investor)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":5,\"idempotencyKey\":\"BODY-KEY-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idempotencyKey").value("BODY-KEY-1"))
                .andExpect(jsonPath("$.amount").value(1250.00));

        // Header/body idempotency mismatch rejected
        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(investor)))
                        .header("Idempotency-Key", "HEADER-A")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":5,\"idempotencyKey\":\"BODY-B\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INVESTMENT"));

        // Non-investable property, missing property, and units > available rejected via HTTP
        mockMvc.perform(post("/api/properties/{propertyId}/investments", soldProperty.getId())
                        .with(user(principalFor(investor)))
                        .header("Idempotency-Key", "SOLD-WEB")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROPERTY_NOT_INVESTABLE"));

        mockMvc.perform(post("/api/properties/{propertyId}/investments", 999999L)
                        .with(user(principalFor(investor)))
                        .header("Idempotency-Key", "MISSING-WEB")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        mockMvc.perform(post("/api/properties/{propertyId}/investments", approvedProperty.getId())
                        .with(user(principalFor(investor)))
                        .header("Idempotency-Key", "EXCEED-WEB")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"units\":46}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_UNITS"));

        // Investor can inspect own investments; another investor cannot access them
        Long createdInvestmentId = investmentRepository.findByInvestorIdOrderByCreatedAtDesc(investor.getId())
                .getFirst().getId();

        mockMvc.perform(get("/api/investments")
                        .with(user(principalFor(investor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].investmentId").value(createdInvestmentId));

        mockMvc.perform(get("/api/investments/{investmentId}", createdInvestmentId)
                        .with(user(principalFor(investor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.investmentId").value(createdInvestmentId));

        mockMvc.perform(get("/api/investments/{investmentId}", createdInvestmentId)
                        .with(user(principalFor(otherInvestor))))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/portfolio/{propertyId}", approvedProperty.getId())
                        .with(user(principalFor(otherInvestor))))
                .andExpect(status().isNotFound());
    }

    private AuthenticatedInvestorPrincipal principalFor(User user) {
        return new AuthenticatedInvestorPrincipal(user.getId(), user.getEmail(), user.getRole());
    }
}
