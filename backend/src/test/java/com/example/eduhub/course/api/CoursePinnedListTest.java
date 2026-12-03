package com.example.eduhub.course.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.repository.CourseRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * FR-03 결정 "관리자 목록 상단 고정": {@code pinned=true}면 설정된 과정명이 먼저(설정 순서), 나머지는 ID 오름차순. 시드(db/seed V1_1,
 * 17건) 기준. 고정 대상은 시드의 끝쪽 과정 두 개.
 */
@SpringBootTest(
    properties = {
      "eduhub.course-list.pinned-titles[0]=" + CoursePinnedListTest.FIRST,
      "eduhub.course-list.pinned-titles[1]=" + CoursePinnedListTest.SECOND
    })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CoursePinnedListTest {

  /** 시드 마지막(ID 최대), CLOSED, DATA. */
  static final String FIRST = "데이터 모델링";

  /** 시드 15번째, OPEN, DATA. */
  static final String SECOND = "통계 기초";

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private CourseRepository courseRepository;

  @Test
  void pinned_firstPage_startsWithPinnedInConfiguredOrder() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("pinned", "true"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content", hasSize(10)))
        .andExpect(jsonPath("$.totalElements").value(17))
        .andExpect(jsonPath("$.totalPages").value(2))
        .andExpect(jsonPath("$.content[0].title").value(FIRST))
        .andExpect(jsonPath("$.content[1].title").value(SECOND))
        .andExpect(jsonPath("$.content[2].title").value("클린 아키텍처"));
  }

  @Test
  void pinned_allPages_haveNoDuplicatesOrGapsAndFollowExpectedOrder() throws Exception {
    List<String> expected = expectedPinnedOrder(allTitlesById());

    List<String> collected = new ArrayList<>();
    for (int page = 0; page < 4; page++) {
      JsonNode body =
          getJson(
              get("/api/v1/courses")
                  .param("pinned", "true")
                  .param("size", "5")
                  .param("page", String.valueOf(page)));
      assertThat(body.get("totalElements").asLong()).isEqualTo(17);
      assertThat(body.get("totalPages").asInt()).isEqualTo(4);
      body.get("content").forEach(course -> collected.add(course.get("title").asText()));
      if (page == 0) {
        assertThat(collected).startsWith(FIRST, SECOND);
      }
    }

    assertThat(collected).hasSize(17).doesNotHaveDuplicates().containsExactlyElementsOf(expected);
  }

  @Test
  void pinned_statusFilterExcludingPinned_omitsItAndKeepsOtherFirst() throws Exception {
    List<String> titles =
        titlesOf(get("/api/v1/courses").param("pinned", "true").param("status", "OPEN"));

    assertThat(titles).hasSize(10).doesNotContain(FIRST);
    assertThat(titles.get(0)).isEqualTo(SECOND);
    assertThat(titles.get(1)).isEqualTo("클린 아키텍처");
    mockMvc
        .perform(get("/api/v1/courses").param("pinned", "true").param("status", "OPEN"))
        .andExpect(jsonPath("$.totalElements").value(13));
  }

  /** "데이터": 파이썬 데이터 분석(ID 16), 데이터 모델링(ID 17, 고정) → 고정이 먼저. */
  @Test
  void pinned_keyword_returnsOnlyMatchesWithPinnedFirst() throws Exception {
    assertThat(titlesOf(get("/api/v1/courses").param("pinned", "true").param("keyword", "데이터")))
        .containsExactly(FIRST, "파이썬 데이터 분석");
    assertThat(titlesOf(get("/api/v1/courses").param("pinned", "true").param("keyword", "kotlin")))
        .containsExactly("Kotlin 입문");
  }

  /** DATA: BI 대시보드 만들기(14), 통계 기초(15, 고정), 파이썬 데이터 분석(16), 데이터 모델링(17, 고정). */
  @Test
  void pinned_categoryFilter_appliesFirstThenPinnedOrder() throws Exception {
    assertThat(titlesOf(get("/api/v1/courses").param("pinned", "true").param("category", "DATA")))
        .containsExactly(FIRST, SECOND, "BI 대시보드 만들기", "파이썬 데이터 분석");
    mockMvc
        .perform(get("/api/v1/courses").param("pinned", "true").param("category", "DATA"))
        .andExpect(jsonPath("$.totalElements").value(4));
  }

  @Test
  void notPinned_orOmitted_keepsIdOrder() throws Exception {
    List<String> byId = allTitlesById();
    List<String> omitted = titlesOf(get("/api/v1/courses").param("size", "100"));
    List<String> explicitFalse =
        titlesOf(get("/api/v1/courses").param("pinned", "false").param("size", "100"));

    assertThat(omitted).containsExactlyElementsOf(byId);
    assertThat(explicitFalse).containsExactlyElementsOf(byId);
    assertThat(omitted.get(0)).isEqualTo("클린 아키텍처");
  }

  @Test
  void pinned_invalidValue_isBadRequest() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("pinned", "maybe"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  private List<String> allTitlesById() {
    return courseRepository.findAll(Sort.by("id")).stream().map(Course::getTitle).toList();
  }

  private static List<String> expectedPinnedOrder(List<String> byId) {
    List<String> expected = new ArrayList<>(List.of(FIRST, SECOND));
    byId.stream().filter(t -> !t.equals(FIRST) && !t.equals(SECOND)).forEach(expected::add);
    return expected;
  }

  private List<String> titlesOf(MockHttpServletRequestBuilder request) throws Exception {
    List<String> titles = new ArrayList<>();
    getJson(request).get("content").forEach(course -> titles.add(course.get("title").asText()));
    return titles;
  }

  private JsonNode getJson(MockHttpServletRequestBuilder request) throws Exception {
    String json =
        mockMvc
            .perform(request)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString(StandardCharsets.UTF_8);
    return objectMapper.readTree(json);
  }
}
