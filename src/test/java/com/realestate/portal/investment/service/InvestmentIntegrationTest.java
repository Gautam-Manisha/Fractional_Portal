package com.realestate.portal.investment.service;

import com.realestate.portal.common.exception.DuplicateIdempotencyKeyException;
import com.realestate.portal.common.exception.InsufficientUnitsException;
import com.realestate.portal.common.exception.PropertyNotInvestableException;
import com.realestate.portal.common.exception.ResourceNotFoundException;
import com.realestate.portal.holding.dto.PortfolioResponse;
import com.realestate.portal.holding.entity.Holding;
import com.realestate.portal.holding.repository.HoldingRepository;
import com.realestate.portal.holding.service.HoldingService;
import com.realestate.portal.investment.dto.CreateInvestmentRequest;
import com.realestate.portal.investment.dto.InvestmentPurchaseResult;
import com.realestate.portal.investment.entity.Investment;
import com.realestate.portal.investment.repository.InvestmentRepository;
import com.realestate.portal.property.entity.Property;
import com.realestate.portal.property.entity.PropertyStatus;
import com.realestate.portal.property.repository.PropertyRepository;
import com.realestate.portal.security.AuthenticatedInvestorPrincipal;
import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import com.realestate.portal.user.repository.UserRepository;
import com.realestate.portal.wallet.service.WalletService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
class InvestmentIntegrationTest {

    @Autowired
    private InvestmentService investmentService;
    @Autowired
    private HoldingService holdingService;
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

    private User investorA;
    private User investorB;

    @BeforeEach
    void setUp() {
        reset(walletService);
        investmentRepository.deleteAll();
        holdingRepository.deleteAll();
        propertyRepository.deleteAll();
        userRepository.deleteAll();

        investorA = userRepository.save(new User("investorA@example.com", "hash", "Investor A", Role.INVESTOR));
        investorB = userRepository.save(new User("investorB@example.com", "hash", "Investor B", Role.INVESTOR));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void holdingCreationAndExistingHoldingUpdateAcrossMultiplePurchases() {
        Property property = propertyRepository.save(new Property(
                "Emerald Residency", "Bengaluru", 100L, 40L, new BigDecimal("500.00"), PropertyStatus.APPROVED));
        authenticateAs(investorA);

        InvestmentPurchaseResult first = investmentService.purchaseUnits(
                property.getId(), new CreateInvestmentRequest(10L, null), "HOLD-1");
        assertThat(first.created()).isTrue();
        assertThat(first.response().holdingUnitsOwned()).isEqualTo(10L);
        assertThat(first.response().ownershipPercentage()).isEqualByComparingTo("10.0000");

        InvestmentPurchaseResult second = investmentService.purchaseUnits(
                property.getId(), new CreateInvestmentRequest(15L, null), "HOLD-2");
        assertThat(second.created()).isTrue();
        assertThat(second.response().holdingUnitsOwned()).isEqualTo(25L);
        assertThat(second.response().ownershipPercentage()).isEqualByComparingTo("25.0000");

        List<Holding> holdings = holdingRepository.findByInvestorIdOrderByUpdatedAtDesc(investorA.getId());
        assertThat(holdings).hasSize(1);
        assertThat(holdings.getFirst().getUnitsOwned()).isEqualTo(25L);

        PortfolioResponse portfolio = holdingService.getPortfolio(investorA.getId());
        assertThat(portfolio.totalProperties()).isEqualTo(1);
        assertThat(portfolio.totalUnitsOwned()).isEqualTo(25L);
        assertThat(portfolio.totalInvestedAmount()).isEqualByComparingTo("12500.00");
        assertThat(portfolio.holdings().getFirst().ownershipPercentage()).isEqualByComparingTo("25.0000");
    }

    @Test
    void exactFinalUnitsPurchaseLeavesZeroAvailableUnits() {
        Property property = propertyRepository.save(new Property(
                "Ocean View", "Goa", 100L, 10L, new BigDecimal("750.00"), PropertyStatus.APPROVED));
        authenticateAs(investorA);

        InvestmentPurchaseResult result = investmentService.purchaseUnits(
                property.getId(), new CreateInvestmentRequest(10L, null), "FINAL-10");

        assertThat(result.created()).isTrue();
        assertThat(result.response().amount()).isEqualByComparingTo("7500.00");

        Property updated = propertyRepository.findById(property.getId()).orElseThrow();
        assertThat(updated.getAvailableUnits()).isZero();
    }

    @Test
    void rejectsNonApprovedAndMissingPropertiesInDatabase() {
        Property draft = propertyRepository.save(new Property(
                "Draft Tower", "Delhi", 50L, 50L, new BigDecimal("100.00"), PropertyStatus.DRAFT));
        Property sold = propertyRepository.save(new Property(
                "Sold Tower", "Delhi", 50L, 10L, new BigDecimal("100.00"), PropertyStatus.SOLD));
        authenticateAs(investorA);

        assertThatThrownBy(() -> investmentService.purchaseUnits(
                draft.getId(), new CreateInvestmentRequest(5L, null), "K-DRAFT"))
                .isInstanceOf(PropertyNotInvestableException.class);
        assertThatThrownBy(() -> investmentService.purchaseUnits(
                sold.getId(), new CreateInvestmentRequest(5L, null), "K-SOLD"))
                .isInstanceOf(PropertyNotInvestableException.class);
        assertThatThrownBy(() -> investmentService.purchaseUnits(
                999999L, new CreateInvestmentRequest(5L, null), "K-MISSING"))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(walletService);
    }

    @Test
    void idempotencySurvivesRepeatCallsAndIsScopedPerInvestor() {
        Property property = propertyRepository.save(new Property(
                "Harbor Heights", "Chennai", 100L, 50L, new BigDecimal("200.00"), PropertyStatus.APPROVED));

        authenticateAs(investorA);
        InvestmentPurchaseResult first = investmentService.purchaseUnits(
                property.getId(), new CreateInvestmentRequest(5L, null), "SHARED-IDEM-KEY");
        InvestmentPurchaseResult replay = investmentService.purchaseUnits(
                property.getId(), new CreateInvestmentRequest(5L, null), "SHARED-IDEM-KEY");

        assertThat(first.created()).isTrue();
        assertThat(replay.created()).isFalse();
        assertThat(replay.response().investmentId()).isEqualTo(first.response().investmentId());
        assertThat(replay.response().idempotentReplay()).isTrue();

        assertThatThrownBy(() -> investmentService.purchaseUnits(
                property.getId(), new CreateInvestmentRequest(6L, null), "SHARED-IDEM-KEY"))
                .isInstanceOf(DuplicateIdempotencyKeyException.class);

        // Different investor can use the same idempotency key string safely
        authenticateAs(investorB);
        InvestmentPurchaseResult investorBResult = investmentService.purchaseUnits(
                property.getId(), new CreateInvestmentRequest(3L, null), "SHARED-IDEM-KEY");
        assertThat(investorBResult.created()).isTrue();

        verify(walletService, times(1)).debitForInvestment(eq(investorA.getId()), any(), anyString());
        verify(walletService, times(1)).debitForInvestment(eq(investorB.getId()), any(), anyString());
        assertThat(propertyRepository.findById(property.getId()).orElseThrow().getAvailableUnits()).isEqualTo(42L);
    }

    @Test
    void concurrentPurchaseOfFinalTenUnitsAllowsExactlyOneWinner() throws Exception {
        Property property = propertyRepository.save(new Property(
                "Apex Twin Towers", "Mumbai", 100L, 10L, new BigDecimal("1000.00"), PropertyStatus.APPROVED));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            Callable<InvestmentPurchaseResult> taskA = () -> runConcurrentPurchase(
                    investorA, property.getId(), 10L, "CONCURRENT-A", readyLatch, startLatch);
            Callable<InvestmentPurchaseResult> taskB = () -> runConcurrentPurchase(
                    investorB, property.getId(), 10L, "CONCURRENT-B", readyLatch, startLatch);

            Future<InvestmentPurchaseResult> futureA = executor.submit(taskA);
            Future<InvestmentPurchaseResult> futureB = executor.submit(taskB);

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            int successes = 0;
            int insufficientUnitsFailures = 0;
            for (Future<InvestmentPurchaseResult> future : List.of(futureA, futureB)) {
                try {
                    InvestmentPurchaseResult result = future.get(10, TimeUnit.SECONDS);
                    if (result.created()) {
                        successes++;
                    }
                } catch (ExecutionException ex) {
                    if (ex.getCause() instanceof InsufficientUnitsException) {
                        insufficientUnitsFailures++;
                    } else {
                        throw ex;
                    }
                }
            }

            assertThat(successes).isEqualTo(1);
            assertThat(insufficientUnitsFailures).isEqualTo(1);

            Property finalProperty = propertyRepository.findById(property.getId()).orElseThrow();
            assertThat(finalProperty.getAvailableUnits()).isZero();

            List<Investment> investments = investmentRepository.findAll();
            assertThat(investments).hasSize(1);
            assertThat(investments.getFirst().getUnits()).isEqualTo(10L);

            List<Holding> holdings = holdingRepository.findAll();
            assertThat(holdings).hasSize(1);
            assertThat(holdings.getFirst().getUnitsOwned()).isEqualTo(10L);

            verify(walletService, times(1)).debitForInvestment(anyLong(), eq(new BigDecimal("10000.00")), anyString());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentFiveInvestorsContendingForTenUnitsNeverOversell() throws Exception {
        Property property = propertyRepository.save(new Property(
                "Contention Heights", "Hyderabad", 100L, 10L, new BigDecimal("500.00"), PropertyStatus.APPROVED));

        List<User> investors = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            investors.add(userRepository.save(new User(
                    "contender" + i + "@example.com", "hash", "Contender " + i, Role.INVESTOR)));
        }

        ExecutorService executor = Executors.newFixedThreadPool(5);
        CountDownLatch readyLatch = new CountDownLatch(5);
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            List<Future<InvestmentPurchaseResult>> futures = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                User inv = investors.get(i);
                String key = "CONTEND-" + i;
                futures.add(executor.submit(() -> runConcurrentPurchase(
                        inv, property.getId(), 3L, key, readyLatch, startLatch)));
            }

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            int successes = 0;
            int failures = 0;
            for (Future<InvestmentPurchaseResult> future : futures) {
                try {
                    if (future.get(10, TimeUnit.SECONDS).created()) {
                        successes++;
                    }
                } catch (ExecutionException ex) {
                    if (ex.getCause() instanceof InsufficientUnitsException) {
                        failures++;
                    } else {
                        throw ex;
                    }
                }
            }

            assertThat(successes).isEqualTo(3);
            assertThat(failures).isEqualTo(2);
            assertThat(propertyRepository.findById(property.getId()).orElseThrow().getAvailableUnits()).isEqualTo(1L);
            assertThat(investmentRepository.count()).isEqualTo(3L);
            verify(walletService, times(3)).debitForInvestment(anyLong(), eq(new BigDecimal("1500.00")), anyString());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentDuplicateIdempotencyKeyDebitsWalletOnlyOnce() throws Exception {
        Property property = propertyRepository.save(new Property(
                "Idempotent Lofts", "Noida", 100L, 10L, new BigDecimal("300.00"), PropertyStatus.APPROVED));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            Future<InvestmentPurchaseResult> f1 = executor.submit(() -> runConcurrentPurchase(
                    investorA, property.getId(), 4L, "SAME-CONCURRENT-KEY", readyLatch, startLatch));
            Future<InvestmentPurchaseResult> f2 = executor.submit(() -> runConcurrentPurchase(
                    investorA, property.getId(), 4L, "SAME-CONCURRENT-KEY", readyLatch, startLatch));

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            InvestmentPurchaseResult r1 = f1.get(10, TimeUnit.SECONDS);
            InvestmentPurchaseResult r2 = f2.get(10, TimeUnit.SECONDS);

            assertThat(r1.response().investmentId()).isEqualTo(r2.response().investmentId());
            assertThat(r1.created() ^ r2.created()).isTrue();
            assertThat(propertyRepository.findById(property.getId()).orElseThrow().getAvailableUnits()).isEqualTo(6L);
            assertThat(investmentRepository.count()).isEqualTo(1L);
            verify(walletService, times(1)).debitForInvestment(eq(investorA.getId()), eq(new BigDecimal("1200.00")), anyString());
        } finally {
            executor.shutdownNow();
        }
    }

    private InvestmentPurchaseResult runConcurrentPurchase(
            User investor,
            Long propertyId,
            long units,
            String idempotencyKey,
            CountDownLatch readyLatch,
            CountDownLatch startLatch
    ) throws InterruptedException {
        try {
            authenticateAs(investor);
            readyLatch.countDown();
            startLatch.await(5, TimeUnit.SECONDS);
            return investmentService.purchaseUnits(
                    propertyId,
                    new CreateInvestmentRequest(units, null),
                    idempotencyKey
            );
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void authenticateAs(User user) {
        AuthenticatedInvestorPrincipal principal = new AuthenticatedInvestorPrincipal(
                user.getId(), user.getEmail(), user.getRole());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
