package com.example.eduhub.common.error;

/** 비즈니스 규칙 위반을 나타내는 예외. {@link ErrorCode}가 HTTP 상태와 응답 코드를 정한다. */
public class BusinessException extends RuntimeException {

  private final ErrorCode errorCode;

  public BusinessException(ErrorCode errorCode) {
    this(errorCode, errorCode.getMessage());
  }

  public BusinessException(ErrorCode errorCode, String detail) {
    super(detail);
    this.errorCode = errorCode;
  }

  public ErrorCode getErrorCode() {
    return errorCode;
  }
}
