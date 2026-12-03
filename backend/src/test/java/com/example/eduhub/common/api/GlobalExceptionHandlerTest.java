package com.example.eduhub.common.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;

@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new ThrowingController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
  }

  @Test
  void businessException_returnsProblemDetailWithCode() throws Exception {
    mockMvc
        .perform(get("/test/not-found"))
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.title").value("Not Found"))
        .andExpect(jsonPath("$.detail").value(ErrorCode.COURSE_NOT_FOUND.getMessage()))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  void typeMismatch_returnsValidationFailed() throws Exception {
    mockMvc
        .perform(get("/test/typed/abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void unexpectedException_returnsFixedMessageWithoutInternals() throws Exception {
    mockMvc
        .perform(get("/test/boom"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.status").value(500))
        .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
        .andExpect(jsonPath("$.detail").value(ErrorCode.INTERNAL_ERROR.getMessage()))
        .andExpect(content().string(not(containsString("secret-internal-detail"))))
        .andExpect(content().string(not(containsString("IllegalStateException"))));
  }

  @Test
  void methodNotSupported_returnsMethodNotAllowedCode() throws Exception {
    mockMvc
        .perform(post("/test/typed/1"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.status").value(405))
        .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
  }

  @Test
  void responseStatusAnnotatedException_keepsItsStatus() throws Exception {
    mockMvc
        .perform(get("/test/conflict"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.detail").value("conflict-reason"))
        .andExpect(jsonPath("$.code").value("REQUEST_FAILED"));
  }

  @Test
  void responseStatusAnnotatedNotFound_usesNotFoundCode() throws Exception {
    mockMvc
        .perform(get("/test/gone"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.code").value("NOT_FOUND"))
        .andExpect(content().string(not(containsString("secret-internal-detail"))));
  }

  @Test
  void responseStatus5xx_bodyStatusMatchesHttpStatusWithFixedDetail() throws Exception {
    mockMvc
        .perform(get("/test/unavailable"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.status").value(503))
        .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
        .andExpect(jsonPath("$.detail").value(ErrorCode.INTERNAL_ERROR.getMessage()))
        .andExpect(content().string(not(containsString("secret-internal-detail"))));
  }

  @Test
  void framework5xx_bodyStatusMatchesHttpStatusWithFixedDetail() throws Exception {
    mockMvc
        .perform(get("/test/timeout"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.status").value(503))
        .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
        .andExpect(jsonPath("$.detail").value(ErrorCode.INTERNAL_ERROR.getMessage()));
  }

  // ---- FR-03 추가 처리 ----

  @Test
  void optimisticLockFailure_isConcurrentModification() throws Exception {
    mockMvc
        .perform(get("/test/optimistic"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"))
        .andExpect(jsonPath("$.detail").value(ErrorCode.CONCURRENT_MODIFICATION.getMessage()));
  }

  @Test
  void lockTimeout_isLockTimeoutWithFixedMessage() throws Exception {
    for (String path : new String[] {"/test/lock-timeout", "/test/pessimistic"}) {
      mockMvc
          .perform(get(path))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.code").value("LOCK_TIMEOUT"))
          .andExpect(jsonPath("$.detail").value(ErrorCode.LOCK_TIMEOUT.getMessage()))
          .andExpect(content().string(not(containsString("secret-internal-detail"))));
    }
  }

  /** 로그에도 DB 메시지(사용자 입력값이 들어갈 수 있음)를 남기지 않는다. 예외 클래스와 제약 이름만. */
  @Test
  void dataIntegrityViolation_logsOnlyClassAndConstraintName(CapturedOutput output)
      throws Exception {
    mockMvc.perform(get("/test/integrity-with-constraint")).andExpect(status().isConflict());

    assertThat(output)
        .contains("DataIntegrityViolationException")
        .contains("constraint=ck_course_session_location")
        .doesNotContain("secret-user-value");
  }

  @Test
  void constraintNameOf_withoutHibernateCause_isUnknown() {
    assertThat(GlobalExceptionHandler.constraintNameOf(new DataIntegrityViolationException("x")))
        .isEqualTo("unknown");
  }

  @Test
  void dataIntegrityViolation_isDataConflictWithoutDbMessage() throws Exception {
    mockMvc
        .perform(get("/test/integrity"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DATA_CONFLICT"))
        .andExpect(jsonPath("$.detail").value(ErrorCode.DATA_CONFLICT.getMessage()))
        .andExpect(content().string(not(containsString("secret-internal-detail"))))
        .andExpect(content().string(not(containsString("ck_secret_constraint"))));
  }

  /** 보안 예외는 500으로 삼키지 않고 다시 던진다 (실제 401·403 응답은 보안 필터가 만든다, SecurityConfigTest). */
  @Test
  void securityExceptions_areRethrownNotSwallowed() {
    assertThatThrownBy(() -> mockMvc.perform(get("/test/denied")))
        .hasRootCauseInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> mockMvc.perform(get("/test/unauthenticated")))
        .hasRootCauseInstanceOf(AuthenticationCredentialsNotFoundException.class);
  }

  @ResponseStatus(code = HttpStatus.CONFLICT, reason = "conflict-reason")
  static class ConflictException extends RuntimeException {
    ConflictException() {
      super("secret-internal-detail");
    }
  }

  @ResponseStatus(HttpStatus.NOT_FOUND)
  static class GoneException extends RuntimeException {
    GoneException() {
      super("secret-internal-detail");
    }
  }

  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  static class UnavailableException extends RuntimeException {
    UnavailableException() {
      super("secret-internal-detail");
    }
  }

  @RestController
  static class ThrowingController {

    @GetMapping("/test/conflict")
    String conflict() {
      throw new ConflictException();
    }

    @GetMapping("/test/gone")
    String gone() {
      throw new GoneException();
    }

    @GetMapping("/test/unavailable")
    String unavailable() {
      throw new UnavailableException();
    }

    @GetMapping("/test/timeout")
    String timeout() {
      throw new AsyncRequestTimeoutException();
    }

    @GetMapping("/test/not-found")
    String notFound() {
      throw new BusinessException(ErrorCode.COURSE_NOT_FOUND);
    }

    @GetMapping("/test/typed/{id}")
    String typed(@PathVariable("id") Long id) {
      return "ok";
    }

    @GetMapping("/test/optimistic")
    String optimistic() {
      throw new ObjectOptimisticLockingFailureException("Course", 1L);
    }

    @GetMapping("/test/lock-timeout")
    String lockTimeout() {
      throw new CannotAcquireLockException("secret-internal-detail");
    }

    @GetMapping("/test/pessimistic")
    String pessimistic() {
      throw new PessimisticLockingFailureException("secret-internal-detail");
    }

    @GetMapping("/test/integrity")
    String integrity() {
      throw new DataIntegrityViolationException(
          "secret-internal-detail violates ck_secret_constraint");
    }

    @GetMapping("/test/integrity-with-constraint")
    String integrityWithConstraint() {
      throw new DataIntegrityViolationException(
          "could not execute statement: secret-user-value",
          new ConstraintViolationException(
              "secret-user-value",
              new SQLException("secret-user-value"),
              "ck_course_session_location"));
    }

    @GetMapping("/test/denied")
    String denied() {
      throw new AccessDeniedException("secret-internal-detail");
    }

    @GetMapping("/test/unauthenticated")
    String unauthenticated() {
      throw new AuthenticationCredentialsNotFoundException("secret-internal-detail");
    }

    @GetMapping("/test/boom")
    String boom() {
      throw new IllegalStateException("secret-internal-detail");
    }
  }
}
