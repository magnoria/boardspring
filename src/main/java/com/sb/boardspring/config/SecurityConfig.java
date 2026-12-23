package com.sb.boardspring.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtFilter jwtFilter;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception{
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/posts/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/posts/*/views").permitAll()   // 조회수
                        // 공지 읽기는 누구나 (쓰기는 /api/admin/notices → 아래 ADMIN 규칙)
                        .requestMatchers(HttpMethod.GET, "/api/notices", "/api/notices/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/project-updates").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/shared-notes", "/api/shared-notes/**").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/users/signup", "/api/users/login", "/api/users/demo-login", "/api/users/refresh", "/api/users/logout").permitAll()
                        // 짧게 쓰는 받기 주소: 토큰 대신 주소 안의 무작위 값(5분 유효)으로 확인 → DownloadLinkService
                        //  (관리자가 /api/admin/files/{id}/download-link 로 만든 주소만 통함)
                        .requestMatchers(HttpMethod.GET, "/api/files/download/**").permitAll()
                        // 관리자 API: 토큰의 role 이 ADMIN 인 사람만 (JwtFilter 가 ROLE_ADMIN 권한을 넣어 줌)
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // 스프링 기본 오류 응답 경로 — 막아 두면 모든 오류가 403 으로 보임
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form.disable())
                .httpBasic(httpBasic -> httpBasic.disable())//시큐리티 기본로그인 사용하지 않음
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
