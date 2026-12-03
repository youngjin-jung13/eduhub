package com.example.eduhub.course.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseSessionStatus;
import com.example.eduhub.course.domain.CourseStatus;
import com.example.eduhub.course.repository.CourseRepository;
import com.example.eduhub.course.repository.CourseSessionRepository;
import com.example.eduhub.course.service.SessionSeatCounter;
import com.jayway.jsonpath.JsonPath;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-03 관리자 API 통합 테스트.
 *
 * <p>모든 테스트는 @Transactional로 롤백한다 (시드 데이터와 FR-01·02 테스트의 단정을 바꾸지 않음). 확정 인원 집계(FR-04 전에는 구현 없음)는
 * 목으로 대신한다. 기본값은 빈 결과 = 확정 0명.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminCourseControllerTest {

  private static final RequestPostProcessor ADMIN = user("test-admin").roles("ADMIN");
  private static final RequestPostProcessor USER = user("test-user").roles("USER");

  /** 시간이 지나도 미래인 일시. */
  private static final String START = "2099-03-02T09:00:00+09:00";

  private static final String END = "2099-03-02T18:00:00+09:00";

  @Autowired private MockMvc mockMvc;
  @Autowired private CourseRepository courseRepository;
  @Autowired private CourseSessionRepository courseSessionRepository;

  @MockitoBean private SessionSeatCounter seatCounter;

  // ---- 과정 등록 ----

  @Test
  void createCourse_asAdmin_returnsCreatedWithLocationAndAppearsInPublicApis() throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                json(
                        post("/api/v1/admin/courses"),
                        "{\"title\":\"FR03 신규 과정\",\"category\":\"DATA\"}")
                    .with(ADMIN))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.title").value("FR03 신규 과정"))
            .andExpect(jsonPath("$.category").value("DATA"))
            .andExpect(jsonPath("$.categoryName").value("데이터"))
            .andExpect(jsonPath("$.status").value("OPEN"))
            .andExpect(jsonPath("$.statusName").value("운영중"))
            .andExpect(jsonPath("$.version").value(0))
            .andReturn();
    long id = idOf(result);

    mockMvc
        .perform(get("/api/v1/courses").param("keyword", "FR03 신규"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].id").value(id))
        .andExpect(jsonPath("$.content[0].version").doesNotExist());
    mockMvc
        .perform(get("/api/v1/courses/{id}", id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("FR03 신규 과정"))
        .andExpect(jsonPath("$.sessions", hasSize(0)));
    assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION))
        .isEqualTo("/api/v1/admin/courses/" + id);
  }

  @Test
  void createCourse_blankTitle_isValidationFailed() throws Exception {
    mockMvc
        .perform(
            json(post("/api/v1/admin/courses"), "{\"title\":\"   \",\"category\":\"DATA\"}")
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void createCourse_titleTooLong_isValidationFailed() throws Exception {
    String title = "가".repeat(201);
    mockMvc
        .perform(
            json(
                    post("/api/v1/admin/courses"),
                    "{\"title\":\"" + title + "\",\"category\":\"DATA\"}")
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void createCourse_missingOrUnknownCategory_isValidationFailed() throws Exception {
    mockMvc
        .perform(json(post("/api/v1/admin/courses"), "{\"title\":\"과정\"}").with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    mockMvc
        .perform(
            json(post("/api/v1/admin/courses"), "{\"title\":\"과정\",\"category\":\"UNKNOWN\"}")
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  /** CSRF 대책: 교차 사이트 폼 전송 형식은 관리자 인증 정보가 있어도 415. */
  @Test
  void createCourse_formEncodedOrTextPlain_isUnsupportedMediaType() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/admin/courses")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("title", "폼 과정")
                .param("category", "DATA")
                .with(ADMIN))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    mockMvc
        .perform(
            post("/api/v1/admin/courses")
                .contentType(MediaType.TEXT_PLAIN)
                .content("{\"title\":\"텍스트 과정\",\"category\":\"DATA\"}")
                .with(ADMIN))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    mockMvc
        .perform(get("/api/v1/courses").param("keyword", "폼 과정"))
        .andExpect(jsonPath("$.totalElements").value(0));
  }

  @Test
  void createCourse_asUser_isForbidden() throws Exception {
    mockMvc
        .perform(
            json(post("/api/v1/admin/courses"), "{\"title\":\"과정\",\"category\":\"DATA\"}")
                .with(USER))
        .andExpect(status().isForbidden())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(403))
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  @Test
  void createCourse_anonymous_isUnauthenticatedWithBasicChallenge() throws Exception {
    mockMvc
        .perform(json(post("/api/v1/admin/courses"), "{\"title\":\"과정\",\"category\":\"DATA\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"EduHub\""))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(401))
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }

  // ---- 관리자 상세 ----

  @Test
  void getCourse_returnsVersionAndSessionsInSeoulTime() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/courses/{id}", seedId("클린 아키텍처")).with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("클린 아키텍처"))
        .andExpect(jsonPath("$.version").value(0))
        .andExpect(jsonPath("$.sessions", hasSize(3)))
        .andExpect(jsonPath("$.sessions[0].startsAt").value("2020-03-02T09:00:00+09:00"))
        .andExpect(jsonPath("$.sessions[0].status").value("CLOSED"))
        .andExpect(jsonPath("$.sessions[1].version").value(0))
        .andExpect(jsonPath("$.sessions[1].courseId").value(seedId("클린 아키텍처")))
        .andExpect(jsonPath("$.sessions[1].remainingSeats").value(30));
  }

  @Test
  void getCourse_unknown_isNotFound() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/courses/{id}", 999_999).with(ADMIN))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  void getCourse_anonymousOrUser_isRejected() throws Exception {
    long id = seedId("클린 아키텍처");
    mockMvc
        .perform(get("/api/v1/admin/courses/{id}", id))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    mockMvc
        .perform(get("/api/v1/admin/courses/{id}", id).with(USER))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  // ---- 과정 수정 ----

  @Test
  void updateCourse_changesFieldsAndIncrementsVersion() throws Exception {
    long id = createCourse("수정 전 과정");

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/courses/{id}", id),
                    "{\"title\":\"수정 후 과정\",\"category\":\"LEADERSHIP\",\"version\":0}")
                .with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("수정 후 과정"))
        .andExpect(jsonPath("$.category").value("LEADERSHIP"))
        .andExpect(jsonPath("$.version").value(1));
    mockMvc
        .perform(get("/api/v1/courses/{id}", id))
        .andExpect(jsonPath("$.title").value("수정 후 과정"))
        .andExpect(jsonPath("$.categoryName").value("리더십"));
  }

  @Test
  void updateCourse_staleVersion_isConcurrentModification() throws Exception {
    long id = createCourse("버전 과정");

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/courses/{id}", id),
                    "{\"title\":\"늦은 수정\",\"category\":\"DATA\",\"version\":7}")
                .with(ADMIN))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
  }

  @Test
  void updateCourse_closedCourse_isCourseClosed() throws Exception {
    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/courses/{id}", seedId("테스트 주도 개발")),
                    "{\"title\":\"재개 시도\",\"category\":\"DATA\",\"version\":0}")
                .with(ADMIN))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("COURSE_CLOSED"));
  }

  @Test
  void updateCourse_missingVersion_isValidationFailed() throws Exception {
    long id = createCourse("버전 없는 수정");

    mockMvc
        .perform(
            json(put("/api/v1/admin/courses/{id}", id), "{\"title\":\"수정\",\"category\":\"DATA\"}")
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void updateCourse_unknown_isNotFound() throws Exception {
    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/courses/{id}", 999_999),
                    "{\"title\":\"수정\",\"category\":\"DATA\",\"version\":0}")
                .with(ADMIN))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  // ---- 과정 종료 ----

  @Test
  void closeCourse_closesOpenSessionsAndIsIdempotent() throws Exception {
    long id = createCourse("종료할 과정");
    createSession(id, START, END, 10);
    createSession(id, "2099-04-01T09:00:00+09:00", "2099-04-01T12:00:00+09:00", 5);
    long otherCourseId = createCourse("영향 없는 과정");
    createSession(otherCourseId, START, END, 7);

    mockMvc
        .perform(json(post("/api/v1/admin/courses/{id}/close", id), "{\"version\":0}").with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"))
        .andExpect(jsonPath("$.statusName").value("종료"))
        .andExpect(jsonPath("$.version").value(1));
    mockMvc
        .perform(get("/api/v1/courses/{id}", id))
        .andExpect(jsonPath("$.status").value("CLOSED"))
        .andExpect(jsonPath("$.sessions[0].status").value("CLOSED"))
        .andExpect(jsonPath("$.sessions[1].status").value("CLOSED"));
    // 다른 과정과 그 회차는 그대로
    mockMvc
        .perform(get("/api/v1/courses/{id}", otherCourseId))
        .andExpect(jsonPath("$.status").value("OPEN"))
        .andExpect(jsonPath("$.sessions[0].status").value("OPEN"))
        .andExpect(jsonPath("$.sessions[0].capacity").value(7));

    // 다시 종료: 그대로 200, version 변화 없음
    mockMvc
        .perform(json(post("/api/v1/admin/courses/{id}/close", id), "{\"version\":1}").with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"))
        .andExpect(jsonPath("$.version").value(1));
    // 이미 종료된 것을 다시 종료하면 오래된 version이어도 200 (version은 상태가 바뀔 때만 검사)
    mockMvc
        .perform(json(post("/api/v1/admin/courses/{id}/close", id), "{\"version\":0}").with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"))
        .andExpect(jsonPath("$.version").value(1));
  }

  /**
   * 데이터가 어긋나 종료된 과정 아래 OPEN 회차가 남은 경우(API로는 만들 수 없어 저장소로 직접 넣음): 회차 수정은 409 COURSE_CLOSED, 과정을 다시
   * 종료하면 남은 회차도 닫힌다.
   */
  @Test
  void openSessionUnderClosedCourse_isReadOnlyAndReCloseClosesIt() throws Exception {
    Course closedCourse =
        courseRepository.save(new Course("어긋난 종료 과정", CourseCategory.DATA, CourseStatus.CLOSED));
    long sessionId =
        courseSessionRepository
            .saveAndFlush(
                new CourseSession(
                    closedCourse,
                    OffsetDateTime.parse(START),
                    OffsetDateTime.parse(END),
                    "본사",
                    10,
                    CourseSessionStatus.OPEN))
            .getId();

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", sessionId),
                    sessionUpdateJson(START, END, 20, 0))
                .with(ADMIN))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("COURSE_CLOSED"));

    mockMvc
        .perform(
            json(post("/api/v1/admin/courses/{id}/close", closedCourse.getId()), "{\"version\":99}")
                .with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"));
    mockMvc
        .perform(get("/api/v1/courses/{id}", closedCourse.getId()))
        .andExpect(jsonPath("$.sessions[0].status").value("CLOSED"));
  }

  /**
   * @NotBlank는 trim() 기준이라 전각 공백(U+3000)을 통과시킨다. strip() 후 비면 400.
   */
  @Test
  void blankAfterStrip_titleOrLocation_isValidationFailed() throws Exception {
    mockMvc
        .perform(
            json(
                    post("/api/v1/admin/courses"),
                    "{\"title\":\"\u3000\u3000\",\"category\":\"DATA\"}")
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    long id = createCourse("공백 검사 과정");
    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/courses/{id}", id),
                    "{\"title\":\"\u3000\",\"category\":\"DATA\",\"version\":0}")
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    mockMvc
        .perform(
            json(
                    post("/api/v1/admin/courses/{id}/sessions", id),
                    sessionJson(START, END, 10, "\u3000"))
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    mockMvc
        .perform(get("/api/v1/courses/{id}", id))
        .andExpect(jsonPath("$.title").value("공백 검사 과정"))
        .andExpect(jsonPath("$.sessions", hasSize(0)));
  }

  @Test
  void closeCourse_unknown_isNotFound() throws Exception {
    mockMvc
        .perform(
            json(post("/api/v1/admin/courses/{id}/close", 999_999), "{\"version\":0}").with(ADMIN))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  void closeCourse_asUser_isForbidden() throws Exception {
    long id = createCourse("권한 과정");

    mockMvc
        .perform(json(post("/api/v1/admin/courses/{id}/close", id), "{\"version\":0}").with(USER))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    mockMvc.perform(get("/api/v1/courses/{id}", id)).andExpect(jsonPath("$.status").value("OPEN"));
  }

  // ---- 회차 등록 ----

  @Test
  void createSession_returnsCreatedInSeoulTimeAndAppearsInPublicDetail() throws Exception {
    long id = createCourse("회차 과정");

    mockMvc
        .perform(
            json(
                    post("/api/v1/admin/courses/{id}/sessions", id),
                    sessionJson("2099-03-02T00:00:00Z", "2099-03-02T09:00:00Z", 20))
                .with(ADMIN))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isNumber())
        .andExpect(jsonPath("$.courseId").value(id))
        .andExpect(jsonPath("$.startsAt").value(START))
        .andExpect(jsonPath("$.endsAt").value(END))
        .andExpect(jsonPath("$.location").value("본사 3층 대회의실"))
        .andExpect(jsonPath("$.capacity").value(20))
        .andExpect(jsonPath("$.remainingSeats").value(20))
        .andExpect(jsonPath("$.status").value("OPEN"))
        .andExpect(jsonPath("$.version").value(0));
    mockMvc
        .perform(get("/api/v1/courses/{id}", id))
        .andExpect(jsonPath("$.sessions", hasSize(1)))
        .andExpect(jsonPath("$.sessions[0].startsAt").value(START));
  }

  @Test
  void createSession_dateTimeWithoutOffset_isValidationFailed() throws Exception {
    long id = createCourse("오프셋 과정");

    mockMvc
        .perform(
            json(
                    post("/api/v1/admin/courses/{id}/sessions", id),
                    sessionJson("2099-03-02T09:00:00", "2099-03-02T18:00:00", 20))
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void createSession_endNotAfterStart_isValidationFailed() throws Exception {
    long id = createCourse("일정 과정");

    mockMvc
        .perform(
            json(post("/api/v1/admin/courses/{id}/sessions", id), sessionJson(START, START, 20))
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void createSession_startInPast_isStartInPast() throws Exception {
    long id = createCourse("과거 과정");

    mockMvc
        .perform(
            json(
                    post("/api/v1/admin/courses/{id}/sessions", id),
                    sessionJson("2020-03-02T09:00:00+09:00", "2020-03-02T18:00:00+09:00", 20))
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("SESSION_START_IN_PAST"));
  }

  @Test
  void createSession_invalidCapacityOrLocation_isValidationFailed() throws Exception {
    long id = createCourse("정원 과정");

    mockMvc
        .perform(
            json(post("/api/v1/admin/courses/{id}/sessions", id), sessionJson(START, END, 0))
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    mockMvc
        .perform(
            json(
                    post("/api/v1/admin/courses/{id}/sessions", id),
                    "{\"startsAt\":\""
                        + START
                        + "\",\"endsAt\":\""
                        + END
                        + "\",\"location\":\" \",\"capacity\":10}")
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void createSession_closedCourse_isCourseClosed() throws Exception {
    mockMvc
        .perform(
            json(
                    post("/api/v1/admin/courses/{id}/sessions", seedId("테스트 주도 개발")),
                    sessionJson(START, END, 10))
                .with(ADMIN))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("COURSE_CLOSED"));
  }

  @Test
  void createSession_unknownCourse_isNotFound() throws Exception {
    mockMvc
        .perform(
            json(post("/api/v1/admin/courses/{id}/sessions", 999_999), sessionJson(START, END, 10))
                .with(ADMIN))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  // ---- 회차 수정 ----

  @Test
  void updateSession_changesFieldsAndIncrementsVersion() throws Exception {
    long sessionId = createSession(createCourse("회차 수정 과정"), START, END, 20);

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", sessionId),
                    sessionJson("2099-03-03T10:00:00+09:00", "2099-03-03T12:00:00+09:00", 25, "온라인")
                        .replace("}", ",\"version\":0}"))
                .with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.startsAt").value("2099-03-03T10:00:00+09:00"))
        .andExpect(jsonPath("$.endsAt").value("2099-03-03T12:00:00+09:00"))
        .andExpect(jsonPath("$.location").value("온라인"))
        .andExpect(jsonPath("$.capacity").value(25))
        .andExpect(jsonPath("$.remainingSeats").value(25))
        .andExpect(jsonPath("$.version").value(1));
  }

  @Test
  void updateSession_staleVersion_isConcurrentModification() throws Exception {
    long sessionId = createSession(createCourse("회차 버전 과정"), START, END, 20);

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", sessionId),
                    sessionUpdateJson(START, END, 20, 3))
                .with(ADMIN))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
  }

  @Test
  void updateSession_closedSession_isSessionClosed() throws Exception {
    long sessionId = createSession(createCourse("종료 회차 과정"), START, END, 20);
    mockMvc
        .perform(
            json(post("/api/v1/admin/course-sessions/{id}/close", sessionId), "{\"version\":0}")
                .with(ADMIN))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", sessionId),
                    sessionUpdateJson(START, END, 20, 1))
                .with(ADMIN))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SESSION_CLOSED"));
  }

  @Test
  void updateSession_alreadyStarted_isSessionAlreadyStarted() throws Exception {
    long sessionId = saveStartedOpenSession();

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", sessionId),
                    sessionUpdateJson(START, END, 20, 0))
                .with(ADMIN))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SESSION_ALREADY_STARTED"));
  }

  @Test
  void updateSession_newStartInPast_isStartInPast() throws Exception {
    long sessionId = createSession(createCourse("과거로 수정 과정"), START, END, 20);

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", sessionId),
                    sessionUpdateJson("2020-01-01T09:00:00+09:00", END, 20, 0))
                .with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("SESSION_START_IN_PAST"));
  }

  @Test
  void updateSession_capacityBelowConfirmed_isRejected() throws Exception {
    long sessionId = createSession(createCourse("정원 축소 과정"), START, END, 20);
    when(seatCounter.countConfirmed(anyCollection())).thenReturn(Map.of(sessionId, 5));

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", sessionId),
                    sessionUpdateJson(START, END, 4, 0))
                .with(ADMIN))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CAPACITY_BELOW_CONFIRMED"));
    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", sessionId),
                    sessionUpdateJson(START, END, 5, 0))
                .with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.capacity").value(5))
        .andExpect(jsonPath("$.remainingSeats").value(0));
  }

  @Test
  void updateSession_unknown_isNotFound() throws Exception {
    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", 999_999),
                    sessionUpdateJson(START, END, 20, 0))
                .with(ADMIN))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
  }

  @Test
  void updateSession_asUser_isForbidden() throws Exception {
    long sessionId = createSession(createCourse("회차 권한 과정"), START, END, 20);

    mockMvc
        .perform(
            json(
                    put("/api/v1/admin/course-sessions/{id}", sessionId),
                    sessionUpdateJson(START, END, 30, 0))
                .with(USER))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  // ---- 회차 종료 ----

  @Test
  void closeSession_startedSession_isClosedAndIdempotent() throws Exception {
    long sessionId = saveStartedOpenSession();

    mockMvc
        .perform(
            json(post("/api/v1/admin/course-sessions/{id}/close", sessionId), "{\"version\":0}")
                .with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CLOSED"))
        .andExpect(jsonPath("$.statusName").value("종료"))
        .andExpect(jsonPath("$.version").value(1));
    mockMvc
        .perform(
            json(post("/api/v1/admin/course-sessions/{id}/close", sessionId), "{\"version\":1}")
                .with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));
  }

  @Test
  void closeSession_unknown_isNotFound() throws Exception {
    mockMvc
        .perform(
            json(post("/api/v1/admin/course-sessions/{id}/close", 999_999), "{\"version\":0}")
                .with(ADMIN))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
  }

  @Test
  void closeSession_missingBodyVersion_isValidationFailed() throws Exception {
    long sessionId = createSession(createCourse("종료 검증 과정"), START, END, 20);

    mockMvc
        .perform(
            json(post("/api/v1/admin/course-sessions/{id}/close", sessionId), "{}").with(ADMIN))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  /** 응답에 엔티티 내부(연관 객체 등)가 노출되지 않는다. */
  @Test
  void responses_doNotExposeEntityInternals() throws Exception {
    long sessionId = createSession(createCourse("노출 검사 과정"), START, END, 20);

    mockMvc
        .perform(
            json(post("/api/v1/admin/course-sessions/{id}/close", sessionId), "{\"version\":0}")
                .with(ADMIN))
        .andExpect(jsonPath("$.course").doesNotExist())
        .andExpect(content().string(not(containsString("hibernateLazyInitializer"))));
  }

  // ---- 도우미 ----

  private long createCourse(String title) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                json(
                        post("/api/v1/admin/courses"),
                        "{\"title\":\"" + title + "\",\"category\":\"DEVELOPMENT\"}")
                    .with(ADMIN))
            .andExpect(status().isCreated())
            .andReturn();
    return idOf(result);
  }

  private long createSession(long courseId, String startsAt, String endsAt, int capacity)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                json(
                        post("/api/v1/admin/courses/{id}/sessions", courseId),
                        sessionJson(startsAt, endsAt, capacity))
                    .with(ADMIN))
            .andExpect(status().isCreated())
            .andReturn();
    return idOf(result);
  }

  /** 이미 시작한 OPEN 회차. API로는 만들 수 없으므로 저장소로 직접 넣는다 (테스트 트랜잭션으로 롤백). */
  private long saveStartedOpenSession() {
    Course course =
        courseRepository.save(new Course("시작한 회차 과정", CourseCategory.DATA, CourseStatus.OPEN));
    OffsetDateTime startedAt = OffsetDateTime.now(ZoneOffset.UTC).minusHours(1);
    return courseSessionRepository
        .saveAndFlush(
            new CourseSession(
                course, startedAt, startedAt.plusHours(8), "본사", 10, CourseSessionStatus.OPEN))
        .getId();
  }

  private static String sessionJson(String startsAt, String endsAt, int capacity) {
    return sessionJson(startsAt, endsAt, capacity, "본사 3층 대회의실");
  }

  private static String sessionJson(String startsAt, String endsAt, int capacity, String location) {
    return "{\"startsAt\":\""
        + startsAt
        + "\",\"endsAt\":\""
        + endsAt
        + "\",\"location\":\""
        + location
        + "\",\"capacity\":"
        + capacity
        + "}";
  }

  private static String sessionUpdateJson(
      String startsAt, String endsAt, int capacity, long version) {
    return sessionJson(startsAt, endsAt, capacity).replace("}", ",\"version\":" + version + "}");
  }

  private static MockHttpServletRequestBuilder json(
      MockHttpServletRequestBuilder builder, String body) {
    return builder.contentType(MediaType.APPLICATION_JSON).content(body);
  }

  private static long idOf(MvcResult result) throws Exception {
    Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    return id.longValue();
  }

  private long seedId(String title) {
    return courseRepository.findAll(CourseRepository.titleContainsIgnoreCase(title)).stream()
        .filter(course -> course.getTitle().equals(title))
        .findFirst()
        .orElseThrow()
        .getId();
  }
}
