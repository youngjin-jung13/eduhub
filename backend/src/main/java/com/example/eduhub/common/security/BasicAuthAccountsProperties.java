package com.example.eduhub.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 임시 HTTP Basic 계정 (SSO 도입 전까지). 값은 환경 변수로만 받는다. yml에 기본값을 두지 않는다.
 *
 * <p>Spring의 느슨한 바인딩으로 {@code EDUHUB_ADMIN_USERNAME} → {@code eduhub.admin.username}, {@code
 * EDUHUB_ADMIN_PASSWORD}, {@code EDUHUB_USER_USERNAME}, {@code EDUHUB_USER_PASSWORD}가 연결된다. 이름 목록은
 * 저장소 루트의 .env.example.
 */
@ConfigurationProperties(prefix = "eduhub")
public record BasicAuthAccountsProperties(Account admin, Account user) {

  /** 아이디·비밀번호 한 쌍. 하나라도 비어 있으면 그 계정은 만들지 않는다. */
  public record Account(String username, String password) {

    boolean isComplete() {
      return username != null && !username.isBlank() && password != null && !password.isBlank();
    }

    @Override
    public String toString() {
      // 비밀번호가 로그·예외 메시지에 찍히지 않게 한다.
      return "Account[username=" + username + ", password=****]";
    }
  }
}
