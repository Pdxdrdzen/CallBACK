package com.callback.backend.config;

import com.callback.backend.application.auth.PhoneVerificationProperties;
import com.callback.backend.application.auth.RefreshTokenProperties;
import com.callback.backend.infrastructure.web.filter.JwtAuthenticationFilter;
import com.callback.backend.infrastructure.web.filter.RateLimitFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import java.time.Duration;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties({RefreshTokenProperties.class, PhoneVerificationProperties.class, RateLimitProperties.class})
@RequiredArgsConstructor
public class SecurityConfig {

    static final String UNAUTHORIZED_BODY =
            "{\"message\":\"Brak lub nieważny token dostępu. Odśwież token albo zaloguj się ponownie.\",\"fields\":{}}";

    /** API zwraca tylko JSON – przeglądarka nie ma czego ładować ani osadzać. */
    static final String CONTENT_SECURITY_POLICY = "default-src 'none'; frame-ancestors 'none'";

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final RateLimitProperties rateLimitProperties;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // P2-5: nagłówki bezpieczeństwa. HSTS wysyłany jest tylko przy HTTPS (wymóg RFC 6797),
                // więc lokalnie po HTTP go nie ma.
                .headers(headers -> headers
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(Duration.ofDays(365).toSeconds()))
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY)))
                // P1-8: brak, wygasły lub zły access token → 401 (wcześniej 403). Aplikacja po 401
                // odświeża token przez /api/v1/auth/refresh; 403 zostaje dla „zalogowany, ale bez dostępu”.
                .exceptionHandling(e -> e.authenticationEntryPoint((request, response, ex) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setHeader("WWW-Authenticate", "Bearer");
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write(UNAUTHORIZED_BODY);
                }))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        // P2-9: sam stan aplikacji (UP/DOWN) dla healthchecka Dockera, bez szczegółów.
                        .requestMatchers("/actuator/health/liveness").permitAll()
                        // P2-5: tylko wewnętrzne przekierowanie serwera na stronę błędu, a nie publiczny
                        // adres /error (wcześniej permitAll dla każdego żądania na /error).
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        if (rateLimitProperties.enabled()) {
            // Za filtrem JWT: limit zdarzeń liczony jest na zalogowanego użytkownika (P2-1).
            http.addFilterAfter(new RateLimitFilter(rateLimitProperties), JwtAuthenticationFilter.class);
        }
        return http.build();
    }
}
