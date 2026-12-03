package com.example.eduhub.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.eduhub.common.security.BasicAuthAccountsProperties.Account;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 계정은 환경 변수가 모두 있을 때만 만든다. 테스트용 비밀번호는 실행할 때마다 무작위로 만든다. */
@ExtendWith(OutputCaptureExtension.class)
class BasicAuthUsersConfigTest {

  private final PasswordEncoder encoder =
      PasswordEncoderFactories.createDelegatingPasswordEncoder();

  @Test
  void noProperties_createsNoUsersAndWarns(CapturedOutput output) {
    assertThat(BasicAuthUsersConfig.buildUsers(null, encoder)).isEmpty();
    assertThat(
            BasicAuthUsersConfig.buildUsers(new BasicAuthAccountsProperties(null, null), encoder))
        .isEmpty();
    assertThat(output).contains("ADMIN account is not created").contains("EDUHUB_ADMIN_USERNAME");
    assertThat(output).contains("USER account is not created").contains("EDUHUB_USER_USERNAME");
  }

  @Test
  void blankOrPartialPair_isSkipped() {
    String password = randomSecret();
    BasicAuthAccountsProperties properties =
        new BasicAuthAccountsProperties(
            new Account("admin-only-name", null), new Account("   ", password));

    assertThat(BasicAuthUsersConfig.buildUsers(properties, encoder)).isEmpty();
  }

  @Test
  void completePairs_createEncodedUsersWithRoles() {
    String adminPassword = randomSecret();
    String userPassword = randomSecret();
    BasicAuthAccountsProperties properties =
        new BasicAuthAccountsProperties(
            new Account("it-admin", adminPassword), new Account("it-user", userPassword));

    List<UserDetails> users = BasicAuthUsersConfig.buildUsers(properties, encoder);

    assertThat(users).extracting(UserDetails::getUsername).containsExactly("it-admin", "it-user");
    UserDetails admin = users.get(0);
    assertThat(admin.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_ADMIN");
    assertThat(users.get(1).getAuthorities())
        .extracting(Object::toString)
        .containsExactly("ROLE_USER");
    assertThat(admin.getPassword()).isNotEqualTo(adminPassword).startsWith("{bcrypt}");
    assertThat(encoder.matches(adminPassword, admin.getPassword())).isTrue();
  }

  @Test
  void sameUsernameForBothAccounts_failsFast() {
    BasicAuthAccountsProperties properties =
        new BasicAuthAccountsProperties(
            new Account("same", randomSecret()), new Account("same", randomSecret()));

    assertThatThrownBy(() -> BasicAuthUsersConfig.buildUsers(properties, encoder))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void accountToString_hidesPassword() {
    String password = randomSecret();

    assertThat(new Account("name", password).toString()).doesNotContain(password);
  }

  private static String randomSecret() {
    return UUID.randomUUID().toString();
  }
}
