package com.goldenhamster.whatif.security;

import static net.logstash.logback.argument.StructuredArguments.kv;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String INVALID_TOKEN_MESSAGE = "유효하지 않은 인증 토큰입니다.";

    private final JwtTokenProvider jwtTokenProvider;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String token = jwtTokenProvider.resolveToken(request.getHeader(HttpHeaders.AUTHORIZATION));

        if (token == null) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            AuthUser authUser = jwtTokenProvider.parseAuthUser(token);
            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                JwtAuthenticationToken authenticationToken = new JwtAuthenticationToken(authUser);
                authenticationToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authenticationToken);
            }
            filterChain.doFilter(request, response);
        } catch (JwtException | IllegalArgumentException exception) {
            SecurityContextHolder.clearContext();
            log.warn(
                    "JWT authentication failed",
                    kv("method", request.getMethod()),
                    kv("path", request.getRequestURI()),
                    kv("exception", exception.getClass().getSimpleName())
            );
            jwtAuthenticationEntryPoint.writeUnauthorized(response, INVALID_TOKEN_MESSAGE);
        }
    }
}
