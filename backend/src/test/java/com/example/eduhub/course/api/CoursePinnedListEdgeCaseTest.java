package com.example.eduhub.course.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 관리자 목록 상단 고정의 설정 경계 사례. 설정: [0] 어떤 과정과도 맞지 않는 과정명, [1] 앞뒤 공백이 붙은 "Kotlin 입문" (시드 ID 2).
 * {@code @DynamicPropertySource}로 넣어 공백이 그대로 전달되게 한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CoursePinnedListEdgeCaseTest {

  private static final String PINNED = "Kotlin 입문";

  @DynamicPropertySource
  static void pinnedTitles(DynamicPropertyRegistry registry) {
    registry.add("eduhub.course-list.pinned-titles[0]", () -> "존재하지 않는 과정");
    registry.add("eduhub.course-list.pinned-titles[1]", () -> "  " + PINNED + " \t");
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private CourseRepository courseRepository;

  /** 앞뒤 공백은 제거되어 고정되고, 맞는 행이 없는 과정명은 자리를 차지하지 않는다. 나머지는 ID 순. */
  @Test
  void strippedTitlePins_andUnmatchedTitleIsIgnored() throws Exception {
    List<String> expected = new ArrayList<>(List.of(PINNED));
    allTitlesById().stream().filter(t -> !t.equals(PINNED)).forEach(expected::add);

    JsonNode body = getJson("pinned", "true", "size", "100");

    assertThat(body.get("totalElements").asLong()).isEqualTo(17);
    assertThat(titles(body)).containsExactlyElementsOf(expected);
  }

  /** 맞는 고정 과정이 필터에 걸려 빠지면 순서는 pinned=false와 같다 (ID 순). */
  @Test
  void onlyUnmatchedPinnedTitlesInResult_keepsIdOrder() throws Exception {
    List<String> pinned = titles(getJson("pinned", "true", "category", "LEADERSHIP"));
    List<String> plain = titles(getJson("category", "LEADERSHIP"));

    assertThat(pinned).isNotEmpty().containsExactlyElementsOf(plain).doesNotContain(PINNED);
  }

  private List<String> allTitlesById() {
    return courseRepository.findAll(Sort.by("id")).stream().map(Course::getTitle).toList();
  }

  private static List<String> titles(JsonNode body) {
    List<String> titles = new ArrayList<>();
    body.get("content").forEach(course -> titles.add(course.get("title").asText()));
    return titles;
  }

  private JsonNode getJson(String... params) throws Exception {
    var request = get("/api/v1/courses");
    for (int i = 0; i < params.length; i += 2) {
      request.param(params[i], params[i + 1]);
    }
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
