package com.example.eduhub.common.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;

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

    @GetMapping("/test/boom")
    String boom() {
      throw new IllegalStateException("secret-internal-detail");
    }
  }
}
