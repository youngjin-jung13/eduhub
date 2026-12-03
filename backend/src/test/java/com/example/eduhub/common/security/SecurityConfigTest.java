package com.example.eduhub.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.eduhub.course.service.CourseAdminService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 임시 HTTP Basic 보안 규칙. 계정은 실행할 때마다 무작위 비밀번호로 만든다 (저장소에 자격 증명을 두지 않음).
 *
 * <p>ProbeController는 URL 규칙이 아니라 @PreAuthorize만으로 막히는 경로다. 컨트롤러 안의 AccessDeniedException이
 * GlobalExceptionHandler에 삼켜지지 않고 403 FORBIDDEN으로 나가는지 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SecurityConfigTest.ProbeController.class)
class SecurityConfigTest {

  private static final String ADMIN_NAME = "it-admin";
  private static final String ADMIN_SECRET = UUID.randomUUID().toString();
  private static final String USER_NAME = "it-user";
  private static final String USER_SECRET = UUID.randomUUID().toString();

  @DynamicPropertySource
  static void accounts(DynamicPropertyRegistry registry) {
    registry.add("eduhub.admin.username", () -> ADMIN_NAME);
    registry.add("eduhub.admin.password", () -> ADMIN_SECRET);
    registry.add("eduhub.user.username", () -> USER_NAME);
    registry.add("eduhub.user.password", () -> USER_SECRET);
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private ApplicationContext context;
  @Autowired private CourseAdminService courseAdminService;

  // ---- 공개 경로 ----

  @Test
  void publicReadApis_areAnonymous() throws Exception {
    mockMvc.perform(get("/api/v1/courses")).andExpect(status().isOk());
    mockMvc.perform(get("/api/v1/courses").param("status", "CLOSED")).andExpect(status().isOk());
    mockMvc.perform(get("/api/v1/courses/999999")).andExpect(status().isNotFound());
    mockMvc.perform(get("/api/health")).andExpect(status().isOk());
  }

  @Test
  void apiDocsAndSwaggerUi_areAnonymous() throws Exception {
    mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    mockMvc.perform(get("/swagger-ui.html")).andExpect(status().is(anyOf(is(200), is(302))));
    mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
  }

  @Test
  void publicResponses_doNotCreateSession() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").with(httpBasic(ADMIN_NAME, ADMIN_SECRET)))
        .andExpect(status().isOk())
        .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
  }

  // ---- 기본 거부 ----

  @Test
  void nonGetOnPublicPath_requiresAuthentication() throws Exception {
    mockMvc
        .perform(post("/api/v1/courses"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  /** 공개 GET은 목록(/api/v1/courses)과 상세(/api/v1/courses/{id})만이다. 그 아래 경로는 기본 거부. */
  @Test
  void subPathUnderPublicCourse_requiresAuthentication() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses/1/anything"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  @Test
  void unmappedGetPath_requiresAuthentication() throws Exception {
    mockMvc
        .perform(get("/api/v1/no-such-route"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"EduHub\""))
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  @Test
  void unmappedNonGetPath_requiresAuthentication() throws Exception {
    mockMvc
        .perform(delete("/api/v1/no-such-route"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"EduHub\""))
        .andExpect(jsonPath("$.status").value(401))
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  // ---- 실제 Basic 인증 ----

  @Test
  void adminApi_withAdminBasicCredentials_isAllowed() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/admin/courses/{id}", 999_999).with(httpBasic(ADMIN_NAME, ADMIN_SECRET)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  void adminApi_withUserBasicCredentials_isForbidden() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/courses/{id}", 1).with(httpBasic(USER_NAME, USER_SECRET)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  @Test
  void adminApi_withWrongPassword_isUnauthenticated() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/courses/{id}", 1).with(httpBasic(ADMIN_NAME, "wrong")))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"EduHub\""))
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  // ---- 두 번째 겹: @PreAuthorize ----

  @Test
  void methodSecurityDenial_insideController_isForbiddenProblem() throws Exception {
    mockMvc
        .perform(get(ProbeController.PATH).with(user("someone").roles("USER")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.status").value(403))
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    mockMvc
        .perform(get(ProbeController.PATH).with(user("boss").roles("ADMIN")))
        .andExpect(status().isOk());
  }

  @Test
  @WithMockUser(roles = "USER")
  void adminService_rejectsNonAdminCaller() {
    assertThatThrownBy(() -> courseAdminService.getCourse(1L))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void adminService_rejectsAnonymousCaller() {
    assertThatThrownBy(() -> courseAdminService.getCourse(1L))
        .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
  }

  /** 계정 빈은 이 설정 하나뿐이다 → Spring Boot의 기본 사용자(자동 생성 비밀번호)는 만들어지지 않는다. */
  @Test
  void onlyEduhubUserDetailsServiceExists() {
    assertThat(context.getBeansOfType(UserDetailsService.class))
        .containsOnlyKeys("eduhubUserDetailsService");
    InMemoryUserDetailsManager manager =
        context.getBean("eduhubUserDetailsService", InMemoryUserDetailsManager.class);
    assertThat(manager.userExists(ADMIN_NAME)).isTrue();
    assertThat(manager.userExists(USER_NAME)).isTrue();
  }

  @RestController
  public static class ProbeController {

    static final String PATH = "/api/v1/probe/admin-only";

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(PATH)
    public String adminOnly() {
      return "ok";
    }
  }
}
