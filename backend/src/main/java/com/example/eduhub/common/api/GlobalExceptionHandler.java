package com.example.eduhub.common.api;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * 공통 오류 응답. 모든 오류 응답은 ProblemDetail(RFC 9457)이고 반드시 {@code code} 속성을 가진다.
 *
 * <ul>
 *   <li>{@link BusinessException}: {@link ErrorCode}의 상태·메시지·코드를 그대로 쓴다.
 *   <li>Spring MVC 표준 예외(HandlerMethodValidationException, MethodArgumentTypeMismatchException,
 *       NoResourceFoundException, HttpRequestMethodNotSupportedException 등): 상위 클래스가 ProblemDetail을
 *       만들고 {@link #handleExceptionInternal}에서 HTTP 상태별 코드를 붙인다 (400 → VALIDATION_FAILED, 404 →
 *       NOT_FOUND, 405 → METHOD_NOT_ALLOWED, 406 → NOT_ACCEPTABLE, 415 → UNSUPPORTED_MEDIA_TYPE, 그
 *       밖의 4xx → REQUEST_FAILED).
 *   <li>그 밖의 예외: 예외 클래스에 {@link ResponseStatus}가 있으면 그 상태를 따르고, 없으면 500이다.
 *   <li>5xx 응답은 실제 HTTP 상태를 그대로 쓰되 detail은 고정 문구, code는 INTERNAL_ERROR다. 예외 메시지·스택은 서버 로그에만 남긴다.
 * </ul>
 *
 * <p>FR-03에서 추가한 처리:
 *
 * <ul>
 *   <li>AccessDeniedException·AuthenticationException(@PreAuthorize 등 컨트롤러 안에서 발생): 여기서 응답을 만들지 않고
 *       그대로 다시 던진다. Spring Security의 ExceptionTranslationFilter가 받아 익명이면 401 UNAUTHENTICATED(+
 *       WWW-Authenticate), 인증됐으면 403 FORBIDDEN으로 응답한다 (SecurityProblemResponses). catch-all이 500으로
 *       삼키지 않게 하기 위함이다.
 *   <li>OptimisticLockingFailureException(ObjectOptimisticLockingFailureException 포함, JPA 버전 검사) →
 *       409 CONCURRENT_MODIFICATION.
 *   <li>PessimisticLockingFailureException(CannotAcquireLockException, 락 대기 시간 초과·교착 포함) → 409
 *       LOCK_TIMEOUT. detail은 고정 문구. PostgreSQL의 lock_timeout 초과(SQLSTATE 55P03
 *       lock_not_available)는 Hibernate·Spring 예외 변환을 거쳐 CannotAcquireLockException(또는
 *       PessimisticLockingFailureException)으로 오므로 이 처리기에 걸린다 (H2로는 재현할 수 없어 PostgreSQL 검증은
 *       FR-04에서).
 *   <li>DataIntegrityViolationException → 409 DATA_CONFLICT. DB 메시지는 사용자 입력값을 담을 수 있어 응답과 로그 모두에 넣지
 *       않는다. 로그에는 예외 클래스와(얻을 수 있으면) 제약 이름만 남긴다.
 * </ul>
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  static final String CODE_PROPERTY = "code";

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(BusinessException.class)
  public ResponseEntity<ProblemDetail> handleBusiness(BusinessException ex) {
    ErrorCode errorCode = ex.getErrorCode();
    ProblemDetail body = ProblemDetail.forStatusAndDetail(errorCode.getStatus(), ex.getMessage());
    body.setProperty(CODE_PROPERTY, errorCode.name());
    return ResponseEntity.status(errorCode.getStatus()).body(body);
  }

  /**
   * 보안 예외는 응답을 만들지 않고 다시 던진다. 처리기가 원래 예외를 그대로 던지면 Spring MVC는 다음 처리로 넘기고, 예외는 보안 필터
   * 체인(ExceptionTranslationFilter)까지 올라가 401·403 ProblemDetail로 바뀐다.
   */
  @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
  public void rethrowSecurityException(Exception ex) throws Exception {
    throw ex;
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  public ResponseEntity<ProblemDetail> handleOptimisticLock(OptimisticLockingFailureException ex) {
    log.info("Optimistic lock conflict: {}", ex.getClass().getSimpleName());
    return problem(ErrorCode.CONCURRENT_MODIFICATION);
  }

  @ExceptionHandler(PessimisticLockingFailureException.class)
  public ResponseEntity<ProblemDetail> handlePessimisticLock(
      PessimisticLockingFailureException ex) {
    log.warn("Pessimistic lock failure (timeout or deadlock)", ex);
    return problem(ErrorCode.LOCK_TIMEOUT);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ProblemDetail> handleDataIntegrity(DataIntegrityViolationException ex) {
    // 예외 메시지·스택에는 DB가 돌려준 행 값(사용자 입력)이 들어갈 수 있으므로 남기지 않는다.
    log.warn(
        "Data integrity violation: {} (constraint={})",
        ex.getClass().getSimpleName(),
        constraintNameOf(ex));
    return problem(ErrorCode.DATA_CONFLICT);
  }

  /** 원인 중 Hibernate ConstraintViolationException이 있으면 제약 이름, 없으면 "unknown". */
  static String constraintNameOf(Throwable ex) {
    for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
      if (cause instanceof ConstraintViolationException violation
          && violation.getConstraintName() != null) {
        return violation.getConstraintName();
      }
      if (cause.getCause() == cause) {
        break;
      }
    }
    return "unknown";
  }

  /** 처리기가 없는 예외. @ResponseStatus가 붙은 예외는 그 상태를 따르고, 아니면 500이다. */
  @ExceptionHandler(Exception.class)
  public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
    ResponseStatus responseStatus =
        AnnotatedElementUtils.findMergedAnnotation(ex.getClass(), ResponseStatus.class);
    if (responseStatus == null) {
      log.error("Unhandled exception", ex);
      return internalError(ErrorCode.INTERNAL_ERROR.getStatus());
    }
    HttpStatusCode status = responseStatus.code();
    if (status.is5xxServerError()) {
      log.error("Unhandled exception with @ResponseStatus({})", status.value(), ex);
      return internalError(status);
    }
    log.debug("Exception mapped by @ResponseStatus({})", status.value(), ex);
    ProblemDetail body = ProblemDetail.forStatus(status);
    if (StringUtils.hasText(responseStatus.reason())) {
      body.setDetail(responseStatus.reason());
    }
    body.setProperty(CODE_PROPERTY, codeFor(status).name());
    return ResponseEntity.status(status).body(body);
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    ResponseEntity<Object> response =
        super.handleExceptionInternal(ex, body, headers, statusCode, request);
    if (response == null) {
      return null;
    }
    if (statusCode.is5xxServerError()) {
      log.error("Unhandled framework exception", ex);
      return ResponseEntity.status(statusCode)
          .headers(response.getHeaders())
          .body(internalErrorBody(statusCode));
    }
    if (response.getBody() instanceof ProblemDetail problemDetail) {
      problemDetail.setProperty(CODE_PROPERTY, codeFor(statusCode).name());
    }
    return response;
  }

  /** ErrorCode의 상태·기본 메시지·코드로 응답한다 (예외 메시지는 쓰지 않는다). */
  private static ResponseEntity<ProblemDetail> problem(ErrorCode errorCode) {
    ProblemDetail body =
        ProblemDetail.forStatusAndDetail(errorCode.getStatus(), errorCode.getMessage());
    body.setProperty(CODE_PROPERTY, errorCode.name());
    return ResponseEntity.status(errorCode.getStatus()).body(body);
  }

  /** 프레임워크·@ResponseStatus 4xx의 상태별 코드. */
  private static ErrorCode codeFor(HttpStatusCode status) {
    return switch (status.value()) {
      case 400 -> ErrorCode.VALIDATION_FAILED;
      case 404 -> ErrorCode.NOT_FOUND;
      case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
      case 406 -> ErrorCode.NOT_ACCEPTABLE;
      case 415 -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
      default -> ErrorCode.REQUEST_FAILED;
    };
  }

  private static ResponseEntity<ProblemDetail> internalError(HttpStatusCode status) {
    return ResponseEntity.status(status).body(internalErrorBody(status));
  }

  /** 5xx 본문. status는 실제 HTTP 상태와 같게, detail은 고정 문구로 한다. */
  private static ProblemDetail internalErrorBody(HttpStatusCode status) {
    ProblemDetail body = ProblemDetail.forStatus(status);
    body.setDetail(ErrorCode.INTERNAL_ERROR.getMessage());
    body.setProperty(CODE_PROPERTY, ErrorCode.INTERNAL_ERROR.name());
    return body;
  }
}
