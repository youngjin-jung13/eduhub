package com.example.eduhub.course.api;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.eduhub.course.repository.CourseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

/** test 프로필의 예시 데이터(db/seed, 17건) 기준. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CourseControllerTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private CourseRepository courseRepository;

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
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void list_sizeOverLimit_isBadRequest() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("size", "101"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  // ---- FR-01 상태 필터 (V1_1 시드: OPEN 13건, CLOSED 4건) ----

  @Test
  void list_statusOpen_filtersOnServer() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("status", "OPEN"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(13))
        .andExpect(jsonPath("$.totalPages").value(2))
        .andExpect(jsonPath("$.content", hasSize(10)))
        .andExpect(jsonPath("$.content[*].status", everyItem(is("OPEN"))));
  }

  @Test
  void list_statusClosed_filtersOnServer() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("status", "CLOSED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(4))
        .andExpect(jsonPath("$.totalPages").value(1))
        .andExpect(jsonPath("$.content[*].status", everyItem(is("CLOSED"))))
        .andExpect(jsonPath("$.content[*].statusName", everyItem(is("종료"))));
  }

  /** "데이터": 파이썬 데이터 분석(OPEN, DATA), 데이터 모델링(CLOSED, DATA). */
  @Test
  void list_keywordAndStatus_combined() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("keyword", "데이터").param("status", "CLOSED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].title").value("데이터 모델링"));
    mockMvc
        .perform(
            get("/api/v1/courses")
                .param("keyword", "데이터")
                .param("category", "DATA")
                .param("status", "OPEN"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].title").value("파이썬 데이터 분석"));
  }

  @Test
  void list_unknownStatus_isBadRequest() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses").param("status", "PENDING"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  // ---- 관리자 목록 상단 고정: test 프로필은 고정 과정이 설정되지 않음 → pinned=true여도 ID 순 ----

  @Test
  void list_pinnedWithoutConfiguredTitles_keepsIdOrder() throws Exception {
    String withoutPinned =
        mockMvc
            .perform(get("/api/v1/courses").param("size", "100"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    mockMvc
        .perform(get("/api/v1/courses").param("pinned", "true").param("size", "100"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(17))
        .andExpect(jsonPath("$.content[0].title").value("클린 아키텍처"))
        .andExpect(content().json(withoutPinned, JsonCompareMode.STRICT));
  }

  // ---- FR-02 상세 (db/seed/R__seed_course_sessions.sql 기준) ----

  @Test
  void detail_returnsCourseWithSessionsOrderedByStartsAt() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses/{courseId}", idOf("클린 아키텍처")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(idOf("클린 아키텍처")))
        .andExpect(jsonPath("$.title").value("클린 아키텍처"))
        .andExpect(jsonPath("$.category").value("DEVELOPMENT"))
        .andExpect(jsonPath("$.categoryName").value("개발"))
        .andExpect(jsonPath("$.status").value("OPEN"))
        .andExpect(jsonPath("$.statusName").value("운영중"))
        .andExpect(jsonPath("$.sessions", hasSize(3)))
        // 지난 회차(2020)도 포함, 시작 일시 오름차순 (삽입 순서와 다름)
        .andExpect(jsonPath("$.sessions[0].startsAt").value("2020-03-02T09:00:00+09:00"))
        .andExpect(jsonPath("$.sessions[0].endsAt").value("2020-03-02T18:00:00+09:00"))
        .andExpect(jsonPath("$.sessions[0].location").value("본사 2층 세미나실"))
        .andExpect(jsonPath("$.sessions[0].capacity").value(25))
        .andExpect(jsonPath("$.sessions[0].remainingSeats").value(25))
        .andExpect(jsonPath("$.sessions[0].status").value("CLOSED"))
        .andExpect(jsonPath("$.sessions[0].statusName").value("종료"))
        .andExpect(jsonPath("$.sessions[1].id").isNumber())
        .andExpect(jsonPath("$.sessions[1].startsAt").value("2099-03-02T09:00:00+09:00"))
        .andExpect(jsonPath("$.sessions[1].location").value("본사 3층 대회의실"))
        .andExpect(jsonPath("$.sessions[1].capacity").value(30))
        .andExpect(jsonPath("$.sessions[1].remainingSeats").value(30))
        .andExpect(jsonPath("$.sessions[1].status").value("OPEN"))
        .andExpect(jsonPath("$.sessions[1].statusName").value("운영중"))
        .andExpect(jsonPath("$.sessions[2].startsAt").value("2099-04-06T09:00:00+09:00"))
        .andExpect(jsonPath("$.sessions[2].capacity").value(20))
        .andExpect(jsonPath("$.sessions[2].remainingSeats").value(20));
  }

  @Test
  void detail_capacityOneAndClosedSession() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses/{courseId}", idOf("Kotlin 입문")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessions", hasSize(2)))
        .andExpect(jsonPath("$.sessions[0].capacity").value(1))
        .andExpect(jsonPath("$.sessions[0].remainingSeats").value(1))
        .andExpect(jsonPath("$.sessions[0].status").value("OPEN"))
        .andExpect(jsonPath("$.sessions[1].status").value("CLOSED"))
        .andExpect(jsonPath("$.sessions[1].statusName").value("종료"));
  }

  /**
   * 한국 시간 오전 8시 시작 = UTC로는 전날 23시. DB에서는 UTC로 읽히므로(NORMALIZE_UTC) DTO의 Asia/Seoul 변환이 빠지면
   * "2099-06-30T23:00:00Z"가 나와 실패한다.
   */
  @Test
  void detail_earlyMorningSession_isReturnedInSeoulTime() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses/{courseId}", idOf("PostgreSQL 운영")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessions", hasSize(1)))
        .andExpect(jsonPath("$.sessions[0].startsAt").value("2099-07-01T08:00:00+09:00"))
        .andExpect(jsonPath("$.sessions[0].endsAt").value("2099-07-01T12:00:00+09:00"));
  }

  @Test
  void detail_courseWithoutSessions_returnsEmptyList() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses/{courseId}", idOf("Spring Boot 기초")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Spring Boot 기초"))
        .andExpect(jsonPath("$.sessions", hasSize(0)));
  }

  @Test
  void detail_closedCourse_isViewable() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses/{courseId}", idOf("테스트 주도 개발")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"))
        .andExpect(jsonPath("$.statusName").value("종료"))
        .andExpect(jsonPath("$.sessions", hasSize(1)))
        .andExpect(jsonPath("$.sessions[0].startsAt").value("2020-06-01T09:00:00+09:00"));
  }

  @Test
  void detail_unknownCourse_isNotFound() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses/{courseId}", 999_999))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  void detail_nonNumericId_isValidationFailed() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses/abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void detail_zeroId_isValidationFailed() throws Exception {
    mockMvc
        .perform(get("/api/v1/courses/0"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  // ---- 공통 오류 응답 (실제 MVC 설정 기준) ----

  /**
   * FR-03 보안 도입 후: 공개 경로가 아닌 곳은 기본 거부라 익명은 401이다 (SecurityConfigTest). 404 형식 확인을 위해 로그인한 사용자로
   * 요청한다.
   */
  @Test
  void unknownRoute_isNotFoundWithGenericCode() throws Exception {
    mockMvc
        .perform(get("/api/v1/no-such-route").with(user("any-user").roles("USER")))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  private long idOf(String title) {
    return courseRepository.findAll(CourseRepository.titleContainsIgnoreCase(title)).stream()
        .filter(course -> course.getTitle().equals(title))
        .findFirst()
        .orElseThrow()
        .getId();
  }
}
