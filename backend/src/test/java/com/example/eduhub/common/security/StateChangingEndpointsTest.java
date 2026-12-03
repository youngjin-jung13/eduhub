package com.example.eduhub.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * CSRF 대책의 전제를 강제한다 (SecurityConfig 주석 참고). CSRF 토큰을 끈 대신:
 *
 * <ol>
 *   <li>상태를 바꾸는(GET·HEAD·OPTIONS가 아닌) 모든 애플리케이션 핸들러는 consumes = application/json만 받는다 → 교차 사이트 폼
 *       전송(단순 요청)은 415.
 *   <li>CORS를 허용하지 않는다 → JSON 교차 출처 요청의 사전 요청이 통과하지 못한다.
 * </ol>
 *
 * 새 POST·PUT·PATCH·DELETE 엔드포인트가 consumes를 빠뜨리면 이 테스트가 실패한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StateChangingEndpointsTest {

  private static final Set<RequestMethod> SAFE_METHODS =
      EnumSet.of(RequestMethod.GET, RequestMethod.HEAD, RequestMethod.OPTIONS);

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  private RequestMappingHandlerMapping handlerMapping;

  @Autowired private MockMvc mockMvc;

  @Test
  void everyStateChangingHandler_consumesOnlyJson() {
    List<String> checked = new ArrayList<>();
    List<String> violations = new ArrayList<>();
    handlerMapping
        .getHandlerMethods()
        .forEach(
            (info, handler) -> {
              if (!handler.getBeanType().getPackageName().startsWith("com.example.eduhub")) {
                return;
              }
              Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
              // 메서드 조건이 없으면 모든 메서드(POST 포함)를 받으므로 상태 변경으로 본다.
              boolean stateChanging =
                  methods.isEmpty() || methods.stream().anyMatch(m -> !SAFE_METHODS.contains(m));
              if (!stateChanging) {
                return;
              }
              checked.add(info.toString());
              Set<MediaType> consumes = info.getConsumesCondition().getConsumableMediaTypes();
              boolean jsonOnly =
                  !consumes.isEmpty()
                      && consumes.stream()
                          .allMatch(MediaType.APPLICATION_JSON::equalsTypeAndSubtype);
              if (!jsonOnly) {
                violations.add(handler + " " + info);
              }
            });

    // 관리자 POST·PUT 6개가 실제로 검사됐는지 (빈 검사로 통과하지 않게)
    assertThat(checked).hasSizeGreaterThanOrEqualTo(6);
    assertThat(violations).isEmpty();
  }

  @Test
  void corsPreflight_isNotAllowed() throws Exception {
    mockMvc
        .perform(
            options("/api/v1/admin/courses")
                .header(HttpHeaders.ORIGIN, "https://other-site.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type")
                .with(user("admin").roles("ADMIN")))
        .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
  }
}
