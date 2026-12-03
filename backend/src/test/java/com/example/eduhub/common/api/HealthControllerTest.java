package com.example.eduhub.common.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.eduhub.common.security.BasicAuthUsersConfig;
import com.example.eduhub.common.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HealthController.class)
// 실제 보안 규칙(health 공개)으로 검사한다. 없으면 Boot 기본 규칙(전부 인증 필요)이 적용된다.
@Import({SecurityConfig.class, BasicAuthUsersConfig.class})
@ActiveProfiles("test")
class HealthControllerTest {

  @Autowired private MockMvc mockMvc;

  @Test
  void health_returnsUp() throws Exception {
    mockMvc
        .perform(get("/api/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }
}
