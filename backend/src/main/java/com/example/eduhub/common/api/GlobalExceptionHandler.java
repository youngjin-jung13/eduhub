package com.example.eduhub.common.api;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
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
 * <p>TODO(FR-03/FR-04): 다음 예외는 지금 500(또는 @ResponseStatus)으로 처리되므로 명시적인 처리기가 필요하다 — 인증 도입 시
 * AccessDenied·Authentication 예외(403/401), ObjectOptimisticLockingFailureException(관리자 동시 수정, 409),
 * DataIntegrityViolationException(중복 신청 등 제약 위반), 락 대기 시간 초과 예외
 * (PessimisticLockingFailureException·CannotAcquireLockException 등).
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
