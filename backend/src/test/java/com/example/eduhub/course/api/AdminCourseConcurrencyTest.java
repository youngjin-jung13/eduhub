package com.example.eduhub.course.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-03 §6.1 관리자끼리 동시 수정: 두 관리자가 같은 version을 읽고 차례로 저장하면 두 번째는 409.
 *
 * <p>커밋 순간의 경합(JPA 버전 검사)은 CourseRepositoryTest와 GlobalExceptionHandlerTest가 다룬다. @Transactional로
 * 롤백한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminCourseConcurrencyTest {

  private static final RequestPostProcessor ADMIN_A = user("admin-a").roles("ADMIN");
  private static final RequestPostProcessor ADMIN_B = user("admin-b").roles("ADMIN");

  @Autowired private MockMvc mockMvc;

  @Test
  void courseUpdatesWithSameVersion_secondIsConcurrentModification() throws Exception {
    long id = create("/api/v1/admin/courses", "{\"title\":\"동시 수정 과정\",\"category\":\"DATA\"}");

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/courses/{id}", id),
                    "{\"title\":\"관리자 A\",\"category\":\"DATA\",\"version\":0}")
                .with(ADMIN_A))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));
    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/courses/{id}", id),
                    "{\"title\":\"관리자 B\",\"category\":\"DATA\",\"version\":0}")
                .with(ADMIN_B))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
  }

  @Test
  void sessionUpdatesWithSameVersion_secondIsConcurrentModification() throws Exception {
    long courseId =
        create("/api/v1/admin/courses", "{\"title\":\"동시 회차 과정\",\"category\":\"DATA\"}");
    long sessionId =
        create(
            "/api/v1/admin/courses/" + courseId + "/sessions",
            session("본사", 20).replace(",\"version\":0", ""));

    mockMvc
        .perform(
            json(put("/api/v1/admin/course-sessions/{id}", sessionId), session("A 장소", 20))
                .with(ADMIN_A))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));
    mockMvc
        .perform(
            json(put("/api/v1/admin/course-sessions/{id}", sessionId), session("B 장소", 30))
                .with(ADMIN_B))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
  }

  private long create(String path, String body) throws Exception {
    String response =
        mockMvc
            .perform(json(post(path), body).with(ADMIN_A))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return ((Number) JsonPath.read(response, "$.id")).longValue();
  }

  private static String session(String location, int capacity) {
    return "{\"startsAt\":\"2099-05-01T09:00:00+09:00\",\"endsAt\":\"2099-05-01T18:00:00+09:00\","
        + "\"location\":\""
        + location
        + "\",\"capacity\":"
        + capacity
        + ",\"version\":0}";
  }

  private static MockHttpServletRequestBuilder json(
      MockHttpServletRequestBuilder builder, String body) {
    return builder.contentType(MediaType.APPLICATION_JSON).content(body);
  }
}
