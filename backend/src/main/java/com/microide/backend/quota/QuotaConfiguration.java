package com.microide.backend.quota;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configures the MI-151 API rate limiter bean from properties (no secrets; tuned per environment). */
@Configuration
public class QuotaConfiguration {

    @Bean
    RateLimiter rateLimiter(
            @Value("${microide.security.rate-limit.requests-per-minute:120}") int requestsPerMinute) {
        return new RateLimiter(requestsPerMinute, Duration.ofMinutes(1));
    }

    @Bean
    RateLimitFilter rateLimitFilter(RateLimiter rateLimiter) {
        return new RateLimitFilter(rateLimiter);
    }
}
