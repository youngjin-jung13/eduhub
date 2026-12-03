package com.example.eduhub.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 임시 HTTP Basic 인증 (FR-03 결정, SSO 도입 시 교체).
 *
 * <ul>
 *   <li>공개: 과정 조회 GET(/api/v1/courses, /api/v1/courses/{id}만), health, API 문서, /error.
 *   <li>/api/v1/admin/** 는 ADMIN만. 서비스(@PreAuthorize)에도 같은 권한을 건다 (두 겹).
 *   <li>그 밖의 모든 요청은 인증 필요 (기본 거부).
 *   <li>세션을 만들지 않는다 (요청마다 Basic 인증).
 * </ul>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  @Bean
  public SecurityProblemResponses securityProblemResponses(ObjectMapper objectMapper) {
    return new SecurityProblemResponses(objectMapper);
  }

  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http, SecurityProblemResponses problemResponses) throws Exception {
    http
        // CSRF 토큰을 끄는 이유와 대신 쓰는 대책:
        // 브라우저는 Basic 인증 정보를 캐시해 다른 사이트에서 보낸 요청에도 자동으로 붙인다.
        // 그래서 상태를 바꾸는 관리자 API는 모두 consumes = application/json으로 선언한다.
        // - 교차 사이트 폼 전송(form-urlencoded, multipart, text/plain)은 CORS 사전 요청 없는
        //   "단순 요청"이지만 415로 거절된다.
        // - application/json 교차 출처 요청은 CORS 사전 요청이 필요한데, CORS 설정을 두지 않으므로
        //   허용되지 않는다.
        // 이 전제(새 POST·PUT·PATCH·DELETE에 consumes = JSON, CORS 미허용)가 깨지면 CSRF 토큰을 다시 켜야 한다.
        .csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .requestCache(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .httpBasic(
            basic ->
                basic
                    .realmName(SecurityProblemResponses.REALM)
                    .authenticationEntryPoint(problemResponses))
        .exceptionHandling(
            handling ->
                handling
                    .authenticationEntryPoint(problemResponses)
                    .accessDeniedHandler(problemResponses))
        .authorizeHttpRequests(
            auth ->
                // 공개 조회는 목록과 상세 두 경로만 정확히 연다 (하위 경로는 기본 거부).
                auth.requestMatchers(HttpMethod.GET, "/api/v1/courses", "/api/v1/courses/*")
                    .permitAll()
                    .requestMatchers(
                        "/api/health",
                        "/v3/api-docs",
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/error")
                    .permitAll()
                    .requestMatchers("/api/v1/admin/**")
                    .hasRole(BasicAuthUsersConfig.ROLE_ADMIN)
                    .anyRequest()
                    .authenticated());
    return http.build();
  }
}
