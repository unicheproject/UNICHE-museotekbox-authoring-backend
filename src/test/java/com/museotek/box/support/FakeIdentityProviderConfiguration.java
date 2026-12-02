package com.museotek.box.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Points the app at the shared {@link FakeIdentityProvider} before the context starts ({@code SecurityConfig} does
 * OIDC discovery at startup). A bean here instead of a {@code @DynamicPropertySource} in each test class, because
 * each such method makes its own context: with this, test classes set up the same way share one.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeIdentityProviderConfiguration {

    @Bean
    DynamicPropertyRegistrar fakeIdentityProviderIssuer() {
        return registry -> registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> FakeIdentityProvider.shared().issuerUri());
    }
}
