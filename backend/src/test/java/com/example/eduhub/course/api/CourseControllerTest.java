package com.example.eduhub.course.api;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** test 프로필의 예시 데이터(db/seed, 17건) 기준. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CourseControllerTest {

  @Autowired private MockMvc mockMvc;

  @Test
  void list_withoutFilters_returnsFirstPage() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(10)))
        .andExpect(jsonPath("$.page").value(0))
        .andExpect(jsonPath("$.size").value(10))
        .andExpect(jsonPath("$.totalElements").value(17))
        .andExpect(jsonPath("$.totalPages").value(2))
        .andExpect(jsonPath("$.content[0].title").value("클린 아키텍처"))
        .andExpect(jsonPath("$.content[0].categoryName").value("개발"))
        .andExpect(jsonPath("$.content[0].statusName").value("운영중"));
  }

  @Test
  void list_secondPage() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("page", "1").param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(7)))
        .andExpect(jsonPath("$.page").value(1));
  }

  @Test
  void list_keyword_isCaseInsensitivePartialMatch() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("keyword", "KOTLIN"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].title").value("Kotlin 입문"));
  }

  @Test
  void list_category_isExactMatch() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("category", "DATA"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(4))
        .andExpect(jsonPath("$.content[*].category", everyItem(is("DATA"))));
  }

  @Test
  void list_keywordAndCategory_combined() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("keyword", "데이터").param("category", "DATA"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2));
  }

  @Test
  void list_unknownCategory_isBadRequest() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("category", "UNKNOWN"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void list_sizeOverLimit_isBadRequest() throws Exception {
    mockMvc.perform(get("/api/v1/courses").param("size", "101")).andExpect(status().isBadRequest());
  }
}
