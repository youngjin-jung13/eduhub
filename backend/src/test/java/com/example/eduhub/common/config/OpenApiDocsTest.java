package com.example.eduhub.common.config;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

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
            jsonPath("$.paths['/api/v1/courses'].get.parameters[?(@.name=='page')]").exists())
        .andExpect(
            jsonPath("$.paths['/api/v1/courses'].get.parameters[?(@.name=='size')]").exists());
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
}
