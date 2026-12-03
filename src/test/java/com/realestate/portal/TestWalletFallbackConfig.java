package com.realestate.portal;

import com.realestate.portal.wallet.service.WalletService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Test-profile fallback bean so {@link PortalApplicationTests} loads cleanly before Member 4 merges
 * a concrete {@link WalletService} implementation, and automatically yields once one exists.
 */
@Configuration
@Profile("test")
class TestWalletFallbackConfig {

    @Bean
    @ConditionalOnMissingBean(WalletService.class)
    WalletService testFallbackWalletService() {
        return (investorId, amount, referenceId) -> {
            // No-op test-context placeholder when Member 4 WalletServiceImpl is not on classpath
        };
    }
}
