package com.callback.backend.infrastructure.web.filter;

import com.callback.backend.infrastructure.persistence.repository.UserJpaRepository;
import com.callback.backend.infrastructure.security.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Uwierzytelnia żądanie access tokenem (P2-3).
 *
 * <p>Token musi mieć poprawny podpis, nie może być wygasły, a użytkownik z {@code userId} w tokenie
 * musi nadal istnieć – wcześniej token usuniętego konta działał do wygaśnięcia. Nazwa zalogowanego
 * ({@code Principal.getName()}) to aktualny e-mail z bazy, więc kontrolery działają bez zmian.
 * Nieudane uwierzytelnienie nie przerywa łańcucha: chroniony adres dostanie 401 z punktu wejścia
 * w {@code SecurityConfig}.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserJpaRepository userRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        final String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            jwtService.parse(authHeader.substring(7))
                    .flatMap(claims -> userRepository.findPrincipalById(claims.userId()))
                    .ifPresent(principal -> SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())));
        }

        filterChain.doFilter(request, response);
    }
}
