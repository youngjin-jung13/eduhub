package com.example.eduhub.common.config;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** NFR-04: 모든 API가 OpenAPI 문서에 나와야 한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDocsTest {

  @Autowired private MockMvc mockMvc;

  @Test
  void apiDocs_containsHealthEndpoint() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.info.title").value("EduHub API"))
        .andExpect(jsonPath("$.paths['/api/health'].get").exists());
  }

  @Test
  void apiDocs_containsCourseEndpointWithTagAndParameters() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/courses'].get.tags[0]").value("Course"))
        .andExpect(
            jsonPath("$.paths['/api/v1/courses'].get.parameters[?(@.name=='keyword')].description")
                .exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/courses'].get.parameters[?(@.name=='category')]").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/courses'].get.parameters[?(@.name=='status')]").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/courses'].get.parameters[?(@.name=='status')].description")
                .exists())
        .andExpect(
            jsonPath(
                    "$.paths['/api/v1/courses'].get.parameters[?(@.name=='status')].schema.enum[*]")
                .value(containsInAnyOrder("OPEN", "CLOSED")))
        .andExpect(
            jsonPath("$.paths['/api/v1/courses'].get.parameters[?(@.name=='page')]").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/courses'].get.parameters[?(@.name=='size')]").exists());
  }

  /** 관리자 목록 상단 고정 (FR-03 결정): 선택 파라미터 pinned(boolean)가 문서에 나온다. */
  @Test
  void apiDocs_courseListHasPinnedParameter() throws Exception {
    String pinned = "$.paths['/api/v1/courses'].get.parameters[?(@.name=='pinned')]";
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(pinned).exists())
        .andExpect(jsonPath(pinned + ".in").value(hasItem("query")))
        .andExpect(jsonPath(pinned + ".description").exists())
        .andExpect(jsonPath(pinned + ".schema.type").value(hasItem("boolean")));
  }

  @Test
  void apiDocs_containsCourseDetailEndpoint() throws Exception {
    String path = "$.paths['/api/v1/courses/{courseId}'].get";
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(path + ".tags[0]").value("Course"))
        .andExpect(jsonPath(path + ".parameters[?(@.name=='courseId')]").exists())
        .andExpect(jsonPath(path + ".parameters[?(@.name=='courseId')].in").value("path"))
        .andExpect(
            jsonPath(path + ".responses['200'].content['*/*'].schema['$ref']")
                .value(endsWith("/CourseDetailResponse")))
        .andExpect(jsonPath(path + ".responses['400']").exists())
        .andExpect(jsonPath(path + ".responses['404']").exists())
        .andExpect(
            jsonPath("$.components.schemas.CourseDetailResponse.properties.sessions").exists())
        .andExpect(
            jsonPath("$.components.schemas.CourseSessionResponse.properties.remainingSeats")
                .exists())
        .andExpect(
            jsonPath("$.components.schemas.CourseSessionResponse.properties.startsAt").exists())
        .andExpect(
            jsonPath("$.components.schemas.CourseSessionResponse.properties.status").exists());
  }

  // ---- FR-03 관리자 API ----

  @Test
  void apiDocs_containsAdminEndpointsWithTagAndSecurity() throws Exception {
    String[][] operations = {
      {"/api/v1/admin/courses", "post"},
      {"/api/v1/admin/courses/{courseId}", "get"},
      {"/api/v1/admin/courses/{courseId}", "put"},
      {"/api/v1/admin/courses/{courseId}/close", "post"},
      {"/api/v1/admin/courses/{courseId}/sessions", "post"},
      {"/api/v1/admin/course-sessions/{sessionId}", "put"},
      {"/api/v1/admin/course-sessions/{sessionId}/close", "post"},
    };
    ResultActions result = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    for (String[] operation : operations) {
      String path = "$.paths['" + operation[0] + "']." + operation[1];
      result
          .andExpect(jsonPath(path + ".tags[0]").value("Admin Course"))
          .andExpect(jsonPath(path + ".security[0].basicAuth").exists())
          .andExpect(jsonPath(path + ".responses['401']").exists())
          .andExpect(jsonPath(path + ".responses['403']").exists());
    }
    result
        .andExpect(jsonPath("$.paths['/api/v1/admin/courses'].post.responses['201']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/courses/{courseId}'].put.responses['409']").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/admin/course-sessions/{sessionId}'].put.responses['404']")
                .exists())
        .andExpect(
            jsonPath(
                    "$.paths['/api/v1/admin/courses'].post.requestBody.content['application/json']")
                .exists())
        .andExpect(jsonPath("$.components.securitySchemes.basicAuth.type").value("http"))
        .andExpect(jsonPath("$.components.securitySchemes.basicAuth.scheme").value("basic"));
  }

  @Test
  void apiDocs_containsRosterEndpointsWithTagAndSecurity() throws Exception {
    String[][] operations = {
      {"/api/v1/admin/course-sessions/{sessionId}/roster", "get"},
      {"/api/v1/admin/course-sessions/{sessionId}/completions", "post"},
    };
    ResultActions result = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    for (String[] operation : operations) {
      String path = "$.paths['" + operation[0] + "']." + operation[1];
      result
          .andExpect(jsonPath(path + ".tags[0]").value("Admin Enrollment"))
          .andExpect(jsonPath(path + ".security[0].basicAuth").exists())
          .andExpect(jsonPath(path + ".responses['401']").exists())
          .andExpect(jsonPath(path + ".responses['403']").exists())
          .andExpect(jsonPath(path + ".responses['404']").exists());
    }
    result.andExpect(
        jsonPath(
                "$.paths['/api/v1/admin/course-sessions/{sessionId}/completions']"
                    + ".post.responses['409']")
            .exists());
  }

  @Test
  void apiDocs_requestSchemasContainVersion() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.components.schemas.CourseUpdateRequest.properties.version").exists())
        .andExpect(
            jsonPath("$.components.schemas.CourseUpdateRequest.required").value(hasItem("version")))
        .andExpect(jsonPath("$.components.schemas.CloseRequest.properties.version").exists())
        .andExpect(
            jsonPath("$.components.schemas.CourseSessionUpdateRequest.properties.version").exists())
        .andExpect(
            jsonPath("$.components.schemas.CourseSessionUpdateRequest.required")
                .value(hasItem("version")))
        .andExpect(jsonPath("$.components.schemas.CloseRequest.required").value(hasItem("version")))
        .andExpect(jsonPath("$.components.schemas.AdminCourseResponse.properties.version").exists())
        .andExpect(
            jsonPath("$.components.schemas.AdminCourseSessionResponse.properties.version").exists())
        .andExpect(
            jsonPath("$.components.schemas.AdminCourseDetailResponse.properties.sessions")
                .exists());
  }

  /** 공개 조회 API에는 보안 요구가 붙지 않는다. */
  @Test
  void apiDocs_publicEndpointsHaveNoSecurityRequirement() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.security").doesNotExist())
        .andExpect(jsonPath("$.paths['/api/v1/courses'].get.security").doesNotExist());
  }
}
