package com.example.eduhub.common.security;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

/**
 * 임시 HTTP Basic 계정(ADMIN, USER)을 메모리에 만든다. 아이디·비밀번호는 환경 변수로만 받고, 없으면 그 계정을 만들지 않는다 (기본 비밀번호 없음).
 *
 * <p>계정이 하나도 없어도 이 빈이 있으므로 Spring Boot의 기본 사용자(자동 생성 비밀번호)는 만들어지지 않는다.
 */
@Configuration
@EnableConfigurationProperties(BasicAuthAccountsProperties.class)
public class BasicAuthUsersConfig {

  static final String ROLE_ADMIN = "ADMIN";
  static final String ROLE_USER = "USER";

  private static final Logger log = LoggerFactory.getLogger(BasicAuthUsersConfig.class);

  @Bean
  public PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }

  @Bean
  public InMemoryUserDetailsManager eduhubUserDetailsService(
      BasicAuthAccountsProperties properties, PasswordEncoder passwordEncoder) {
    return new InMemoryUserDetailsManager(buildUsers(properties, passwordEncoder));
  }

  /** 환경 변수가 모두 있는 계정만 만든다. 비어 있으면 WARN을 남기고 건너뛴다. */
  static List<UserDetails> buildUsers(
      BasicAuthAccountsProperties properties, PasswordEncoder passwordEncoder) {
    List<UserDetails> users = new ArrayList<>();
    BasicAuthAccountsProperties.Account admin = properties == null ? null : properties.admin();
    BasicAuthAccountsProperties.Account user = properties == null ? null : properties.user();
    addIfComplete(
        users, admin, ROLE_ADMIN, "EDUHUB_ADMIN_USERNAME/EDUHUB_ADMIN_PASSWORD", passwordEncoder);
    addIfComplete(
        users, user, ROLE_USER, "EDUHUB_USER_USERNAME/EDUHUB_USER_PASSWORD", passwordEncoder);
    if (users.size() == 2 && users.get(0).getUsername().equals(users.get(1).getUsername())) {
      throw new IllegalStateException(
          "EDUHUB_ADMIN_USERNAME and EDUHUB_USER_USERNAME must be different");
    }
    return users;
  }

  private static void addIfComplete(
      List<UserDetails> users,
      BasicAuthAccountsProperties.Account account,
      String role,
      String envNames,
      PasswordEncoder passwordEncoder) {
    if (account == null || !account.isComplete()) {
      log.warn("{} account is not created: {} is missing or blank", role, envNames);
      return;
    }
    users.add(
        User.withUsername(account.username())
            .password(passwordEncoder.encode(account.password()))
            .roles(role)
            .build());
  }
}
