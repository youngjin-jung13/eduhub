package com.example.eduhub.common.security;

import com.example.eduhub.common.error.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * 보안 필터에서 나가는 401·403도 GlobalExceptionHandler와 같은 ProblemDetail + {@code code} 형식으로 쓴다.
 *
 * <p>401에는 {@code WWW-Authenticate: Basic realm="EduHub"}를 붙여 브라우저가 로그인 창을 띄우게 한다.
 */
public class SecurityProblemResponses implements AuthenticationEntryPoint, AccessDeniedHandler {

  static final String REALM = "EduHub";
  static final String WWW_AUTHENTICATE_VALUE = "Basic realm=\"" + REALM + "\"";

  private final ObjectMapper objectMapper;

  public SecurityProblemResponses(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  /** 401: 인증 정보가 없거나 틀림. */
  @Override
  public void commence(
      HttpServletRequest request,
      HttpServletResponse response,
      AuthenticationException authException)
      throws IOException {
    response.setHeader(HttpHeaders.WWW_AUTHENTICATE, WWW_AUTHENTICATE_VALUE);
    write(request, response, ErrorCode.UNAUTHENTICATED);
  }

  /** 403: 인증은 됐지만 권한이 없음. */
  @Override
  public void handle(
      HttpServletRequest request,
      HttpServletResponse response,
      AccessDeniedException accessDeniedException)
      throws IOException {
    write(request, response, ErrorCode.FORBIDDEN);
  }

  private void write(HttpServletRequest request, HttpServletResponse response, ErrorCode code)
      throws IOException {
    ProblemDetail body = ProblemDetail.forStatusAndDetail(code.getStatus(), code.getMessage());
    body.setInstance(URI.create(request.getRequestURI()));
    body.setProperty("code", code.name());
    response.setStatus(code.getStatus().value());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.setCharacterEncoding("UTF-8");
    objectMapper.writeValue(response.getOutputStream(), body);
  }
}
