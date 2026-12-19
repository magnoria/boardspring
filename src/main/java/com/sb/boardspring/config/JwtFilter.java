package com.sb.boardspring.config;

import com.sb.boardspring.jwt.JwtUtil;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException{

        String authrization = request.getHeader("Authorization");

        if (authrization == null || !authrization.startsWith("Bearer ")){
            filterChain.doFilter(request, response);
            return;
        }
        String token = authrization.substring(7);

        try {
            Claims claims = jwtUtil.parseToken(token);
            if (claims.get("type", String.class) != null) {
                throw new IllegalArgumentException("Refresh token cannot authenticate API requests");
            }

            Long userId = Long.parseLong(claims.getSubject());
            String role = claims.get("role", String.class);

            // 토큰의 role 을 Spring Security 권한으로 바꿈: ADMIN → "ROLE_ADMIN"
            // SecurityConfig 의 hasRole("ADMIN") 이 이 권한을 확인한다
            List<SimpleGrantedAuthority> authorities = role == null
                    ? Collections.emptyList()
                    : List.of(new SimpleGrantedAuthority("ROLE_" + role));

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            userId,
                            null,
                            authorities
                    );

            authentication.setDetails(
                    new WebAuthenticationDetailsSource().buildDetails(request)
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (Exception e){
            SecurityContextHolder.clearContext();
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid or expired access token");
            return;
        }

        filterChain.doFilter(request, response);
    }

}
