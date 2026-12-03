package com.example.eduhub.common.error;

import org.springframework.http.HttpStatus;

/**
 * 모든 도메인이 공유하는 오류 코드. 응답 ProblemDetail의 {@code code} 속성으로 나간다.
 *
 * <p>새 도메인 오류는 새 enum을 만들지 않고 여기에 값을 추가한다.
 */
public enum ErrorCode {
  // 도메인 오류
  COURSE_NOT_FOUND(HttpStatus.NOT_FOUND, "과정을 찾을 수 없습니다."),
  /** FR-03에서 먼저 정의하고 FR-04가 재사용한다. */
  SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "회차를 찾을 수 없습니다."),
  COURSE_CLOSED(HttpStatus.CONFLICT, "종료된 과정은 수정하거나 회차를 추가할 수 없습니다."),
  SESSION_CLOSED(HttpStatus.CONFLICT, "종료된 회차는 수정할 수 없습니다."),
  SESSION_ALREADY_STARTED(HttpStatus.CONFLICT, "이미 시작한 회차는 수정할 수 없습니다."),
  SESSION_START_IN_PAST(HttpStatus.BAD_REQUEST, "회차 시작 일시는 현재보다 뒤여야 합니다."),
  CAPACITY_BELOW_CONFIRMED(HttpStatus.CONFLICT, "정원을 확정 인원보다 작게 줄일 수 없습니다."),
  /** 요청의 version이 현재 값과 다르거나, 커밋 시 JPA 버전 검사에 걸림. */
  CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "다른 사용자가 먼저 수정했습니다. 다시 불러온 뒤 시도해 주세요."),
  /** FR-08 (D-05): 회차 시작일 전에는 수료 처리할 수 없다. detail에 시작일을 넣어 던진다. */
  SESSION_NOT_STARTED(HttpStatus.CONFLICT, "회차 시작일 전에는 수료 처리할 수 없습니다."),

  // 인증·권한 (임시 HTTP Basic, SSO 도입 시 교체)
  UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
  FORBIDDEN(HttpStatus.FORBIDDEN, "이 작업을 수행할 권한이 없습니다."),

  // 데이터 접근 오류 (DB 메시지는 응답에 넣지 않는다)
  /** 비관적 락 대기 시간 초과·교착 등. */
  LOCK_TIMEOUT(HttpStatus.CONFLICT, "다른 요청을 처리하는 중입니다. 잠시 후 다시 시도해 주세요."),
  DATA_CONFLICT(HttpStatus.CONFLICT, "저장된 데이터와 충돌해 요청을 처리할 수 없습니다."),

  // 공통·프레임워크 오류
  VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
  NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 경로를 찾을 수 없습니다."),
  METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 HTTP 메서드입니다."),
  NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "요청한 응답 형식을 제공할 수 없습니다."),
  UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 요청 형식입니다."),
  /** 위에 없는 프레임워크 4xx(413 등). 응답 상태는 실제 HTTP 상태를 따른다. */
  REQUEST_FAILED(HttpStatus.BAD_REQUEST, "요청을 처리할 수 없습니다."),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다.");

  private final HttpStatus status;
  private final String message;

  ErrorCode(HttpStatus status, String message) {
    this.status = status;
    this.message = message;
  }

  public HttpStatus getStatus() {
    return status;
  }

  public String getMessage() {
    return message;
  }
}
