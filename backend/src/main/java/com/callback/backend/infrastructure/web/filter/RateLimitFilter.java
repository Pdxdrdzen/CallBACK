package com.callback.backend.infrastructure.web.filter;

import com.callback.backend.config.RateLimitProperties;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Limit prób (P2-1): logowanie, rejestracja i odświeżenie tokenu na adres IP, przyjmowanie zdarzeń
 * na użytkownika. Po przekroczeniu → 429 z nagłówkiem {@code Retry-After}.
 *
 * <p>Nie jest beanem Springa: tworzy go {@code SecurityConfig} i wstawia za filtrem JWT, żeby znał
 * zalogowanego użytkownika. Jako bean zostałby też automatycznie zarejestrowany w kontenerze
 * i wykonany przed Spring Security – wtedy bez użytkownika.
 *
 * <p>Adres IP to {@code getRemoteAddr()}. Za reverse proxy trzeba włączyć
 * {@code server.forward-headers-strategy}, inaczej wszyscy klienci będą mieli adres proxy;
 * nagłówkowi {@code X-Forwarded-For} nie ufamy bez tego, bo klient może go sfałszować.
 */
@Slf4j
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties properties;
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(2))
            .maximumSize(100_000)
            .build();

    public RateLimitFilter(RateLimitProperties properties) {
        this.properties = properties;
    }

    private record Rule(String name, RateLimitProperties.Limit limit, boolean perUser) {
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Rule rule = ruleFor(request);
        if (rule == null) {
            chain.doFilter(request, response);
            return;
        }

        String key = rule.name() + ':' + clientKey(request, rule.perUser());
        Bucket bucket = buckets.get(key, k -> newBucket(rule.limit()));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            response.setHeader("X-RateLimit-Remaining", Long.toString(probe.getRemainingTokens()));
            chain.doFilter(request, response);
            return;
        }

        long retryAfter = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1);
        log.warn("Limit prób przekroczony: {} (ponowienie za {} s)", rule.name(), retryAfter);
        response.setStatus(429);
        response.setHeader("Retry-After", Long.toString(retryAfter));
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(
                "{\"message\":\"Za dużo prób. Spróbuj ponownie za %d s.\",\"fields\":{}}".formatted(retryAfter));
    }

    private Rule ruleFor(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) {
            return null;
        }
        return switch (request.getRequestURI()) {
            case "/api/v1/auth/login" -> new Rule("login", properties.login(), false);
            case "/api/v1/auth/register" -> new Rule("register", properties.register(), false);
            case "/api/v1/auth/phone/code" -> new Rule("phone-code", properties.phoneCode(), false);
            case "/api/v1/auth/phone/verify" -> new Rule("phone-verify", properties.phoneVerify(), false);
            case "/api/v1/auth/refresh" -> new Rule("refresh", properties.refresh(), false);
            case "/api/v1/ingestion/events" -> new Rule("events", properties.events(), true);
            default -> null;
        };
    }

    private static String clientKey(HttpServletRequest request, boolean perUser) {
        if (perUser) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && auth.getName() != null) {
                return "user:" + auth.getName();
            }
        }
        return "ip:" + request.getRemoteAddr();
    }

    private static Bucket newBucket(RateLimitProperties.Limit limit) {
        return Bucket.builder()
                .addLimit(l -> l.capacity(limit.capacity()).refillGreedy(limit.capacity(), limit.period()))
                .build();
    }
}
