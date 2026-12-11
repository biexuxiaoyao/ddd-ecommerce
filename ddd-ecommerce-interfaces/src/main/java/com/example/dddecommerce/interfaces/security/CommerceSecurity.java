package com.example.dddecommerce.interfaces.security;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;
import org.springframework.security.web.SecurityFilterChain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Configuration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class CommerceSecurity {

    @Bean
    @Profile("access-control")
    SecurityFilterChain protectedApi(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(server -> server.opaqueToken(Customizer.withDefaults()))
                .authorizeHttpRequests(access -> access
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/products", "/api/products/**", "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/internal/payment-notifications").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/ship").hasRole("SELLER")
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/partial-refunds").hasRole("SELLER")
                        .requestMatchers("/api/products/**", "/api/products", "/api/inventory/**",
                                "/api/ai/products/**", "/api/ai/copy-drafts/**").hasRole("SELLER")
                        .requestMatchers("/api/orders/**", "/api/orders", "/api/payments/**", "/api/payments",
                                "/api/carts/**", "/api/carts", "/api/ai/after-sales/**").hasRole("BUYER")
                        .anyRequest().denyAll())
                .build();
    }

    @Bean
    @Profile("!access-control")
    SecurityFilterChain localDemoApi(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .authorizeHttpRequests(access -> access.anyRequest().permitAll())
                .build();
    }

    @Bean
    @Profile("access-control")
    OpaqueTokenIntrospector localDemoTokens(Environment env) {
        String buyerA = env.getRequiredProperty("ECOMMERCE_BUYER_A_TOKEN");
        String buyerB = env.getRequiredProperty("ECOMMERCE_BUYER_B_TOKEN");
        String sellerA = env.getRequiredProperty("ECOMMERCE_SELLER_A_TOKEN");
        String sellerB = env.getRequiredProperty("ECOMMERCE_SELLER_B_TOKEN");
        if (List.of(buyerA, buyerB, sellerA, sellerB).stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("access-control 需要四个独立的 Bearer token");
        }
        var accounts = Map.of(
                digest(buyerA), principal("buyer-a", "BUYER"),
                digest(buyerB), principal("buyer-b", "BUYER"),
                digest(sellerA), principal("seller-a", "SELLER"),
                digest(sellerB), principal("seller-b", "SELLER"));
        return token -> {
            var account = accounts.get(digest(token));
            if (account == null) {
                throw new BadOpaqueTokenException("无效的访问令牌");
            }
            return account;
        };
    }

    private static DefaultOAuth2AuthenticatedPrincipal principal(String id, String role) {
        return new DefaultOAuth2AuthenticatedPrincipal(id, Map.of("sub", id),
                List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JDK 缺少 SHA-256", e);
        }
    }
}
