package com.example.eduhub.enrollment.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseSessionStatus;
import com.example.eduhub.course.domain.CourseStatus;
import com.example.eduhub.course.repository.CourseRepository;
import com.example.eduhub.course.repository.CourseSessionRepository;
import com.example.eduhub.course.service.CourseService;
import com.example.eduhub.enrollment.domain.Enrollment;
import com.example.eduhub.enrollment.domain.EnrollmentStatus;
import com.example.eduhub.enrollment.repository.EnrollmentRepository;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-08 관리자 명단·수료 처리 통합 테스트 (교재 5회차 Step 11 규칙: D-04~D-06).
 *
 * <p>자기 전용 과정·회차·신청을 만들고 @Transactional로 롤백한다. 이미 시작한 회차는 2020년, 시작 전 회차는 2099년.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminEnrollmentControllerTest {

  private static final RequestPostProcessor ADMIN = user("test-admin").roles("ADMIN");
  private static final RequestPostProcessor USER = user("test-user").roles("USER");
  private static final OffsetDateTime T0 = OffsetDateTime.parse("2020-01-01T10:00:00+09:00");

  @Autowired private MockMvc mockMvc;
  @Autowired private CourseRepository courseRepository;
  @Autowired private CourseSessionRepository courseSessionRepository;
  @Autowired private EnrollmentRepository enrollmentRepository;
  @Autowired private CourseService courseService;

  private Long started;
  private Long upcoming;
  private Enrollment kim;
  private Enrollment lee;
  private Enrollment waiting2;
  private Enrollment waiting1;
  private Enrollment cancelled;
  private Enrollment kimUpcoming;

  @BeforeEach
  void setUp() {
    Course course =
        courseRepository.save(
            new Course("FR08 명단 테스트 과정", CourseCategory.DEVELOPMENT, CourseStatus.OPEN));
    started = session(course, "2020-03-02T09:00:00+09:00", 2);
    upcoming = session(course, "2099-04-02T09:00:00+09:00", 5);
    kim = save(started, "E1001", "김사원", "개발1팀", EnrollmentStatus.CONFIRMED, 0);
    lee = save(started, "E1002", "이사원", null, EnrollmentStatus.CONFIRMED, 1);
    // 신청 시각이 ID 순서와 달라도 대기 순번은 신청 시각 기준
    waiting2 = save(started, "E1004", "정사원", "개발2팀", EnrollmentStatus.WAITING, 3);
    waiting1 = save(started, "E1003", "최사원", "개발2팀", EnrollmentStatus.WAITING, 2);
    cancelled = save(started, "E1005", "한사원", "개발1팀", EnrollmentStatus.CANCELLED, 4);
    kimUpcoming = save(upcoming, "E1001", "김사원", "개발1팀", EnrollmentStatus.CONFIRMED, 0);
  }

  private Long session(Course course, String startsAt, int capacity) {
    OffsetDateTime start = OffsetDateTime.parse(startsAt);
    return courseSessionRepository
        .save(
            new CourseSession(
                course, start, start.plusHours(9), "본사 2층 교육장", capacity, CourseSessionStatus.OPEN))
        .getId();
  }

  private Enrollment save(
      Long sid, String userId, String name, String dept, EnrollmentStatus st, int minutes) {
    return enrollmentRepository.saveAndFlush(
        new Enrollment(sid, userId, name, dept, st, T0.plusMinutes(minutes)));
  }

  @Test
  void roster_showsConfirmedAndWaitingInOrder_withUserIdAndName() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/course-sessions/{id}/roster", started).with(ADMIN))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.courseTitle").value("FR08 명단 테스트 과정"))
        .andExpect(jsonPath("$.capacity").value(2))
        .andExpect(jsonPath("$.startsAt").value("2020-03-02T09:00:00+09:00"))
        .andExpect(jsonPath("$.completedCount").value(0))
        .andExpect(jsonPath("$.confirmed", hasSize(2)))
        .andExpect(jsonPath("$.confirmed[0].userName").value("김사원"))
        .andExpect(jsonPath("$.confirmed[0].userId").value("E1001"))
        .andExpect(jsonPath("$.confirmed[0].statusName").value("확정"))
        .andExpect(jsonPath("$.confirmed[0].waitingNumber").value(nullValue()))
        .andExpect(jsonPath("$.confirmed[1].department").value(nullValue()))
        .andExpect(jsonPath("$.waiting", hasSize(2)))
        .andExpect(jsonPath("$.waiting[0].userName").value("최사원"))
        .andExpect(jsonPath("$.waiting[0].waitingNumber").value(1))
        .andExpect(jsonPath("$.waiting[1].userName").value("정사원"))
        .andExpect(jsonPath("$.waiting[1].waitingNumber").value(2));
  }

  @Test
  void complete_onlyConfirmed_othersReturnedWithReason() throws Exception {
    Long otherSessionEnrollment = kimUpcoming.getId();
    complete(
            started,
            kim.getId(),
            waiting1.getId(),
            cancelled.getId(),
            otherSessionEnrollment,
            999_999_999L)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completed", hasSize(1)))
        .andExpect(jsonPath("$.completed[0]").value(kim.getId()))
        .andExpect(jsonPath("$.failed", hasSize(4)))
        .andExpect(jsonPath("$.failed[0].enrollmentId").value(waiting1.getId()))
        .andExpect(jsonPath("$.failed[0].userName").value("최사원"))
        .andExpect(jsonPath("$.failed[0].reason").value("대기 중인 신청"))
        .andExpect(jsonPath("$.failed[1].reason").value("취소된 신청"))
        .andExpect(jsonPath("$.failed[2].reason").value("이 회차 신청 내역 없음"))
        .andExpect(jsonPath("$.failed[2].userName").value(nullValue()))
        .andExpect(jsonPath("$.failed[3].reason").value("이 회차 신청 내역 없음"));

    // 같은 사람을 다시 수료 처리하면 실패 사유로
    complete(started, kim.getId())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completed", hasSize(0)))
        .andExpect(jsonPath("$.failed[0].reason").value("이미 수료 처리됨"));

    mockMvc
        .perform(get("/api/v1/admin/course-sessions/{id}/roster", started).with(ADMIN))
        .andExpect(jsonPath("$.completedCount").value(1))
        .andExpect(jsonPath("$.confirmed[0].status").value("COMPLETED"))
        .andExpect(jsonPath("$.confirmed[0].statusName").value("수료"))
        .andExpect(jsonPath("$.confirmed[1].status").value("CONFIRMED"));
    assertThat(enrollmentRepository.findById(kimUpcoming.getId()).orElseThrow().getStatus())
        .isEqualTo(EnrollmentStatus.CONFIRMED);
  }

  @Test
  void complete_beforeSessionStartDate_returns409WithStartDate() throws Exception {
    complete(upcoming, kimUpcoming.getId())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SESSION_NOT_STARTED"))
        .andExpect(jsonPath("$.detail").value("회차 시작일(2099-04-02) 전에는 수료 처리할 수 없습니다."));
    assertThat(enrollmentRepository.findById(kimUpcoming.getId()).orElseThrow().getStatus())
        .isEqualTo(EnrollmentStatus.CONFIRMED);
  }

  @Test
  void unknownSession_returns404() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/course-sessions/{id}/roster", 999_999_999L).with(ADMIN))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
    complete(999_999_999L, kim.getId())
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
  }

  @Test
  void emptyIds_returns400() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/admin/course-sessions/{id}/completions", started)
                .with(ADMIN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enrollmentIds\":[]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void nonAdmin_isForbidden_andAnonymous_isUnauthorized() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/course-sessions/{id}/roster", started).with(USER))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/v1/admin/course-sessions/{id}/roster", started))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            post("/api/v1/admin/course-sessions/{id}/completions", started)
                .with(USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(ids(kim.getId())))
        .andExpect(status().isForbidden());
  }

  @Test
  void formPost_isRejectedWith415() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/admin/course-sessions/{id}/completions", started)
                .with(ADMIN)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .content("enrollmentIds=" + kim.getId()))
        .andExpect(status().isUnsupportedMediaType());
  }

  @Test
  void remainingSeats_countsConfirmedAndCompleted_butNotWaitingOrCancelled() throws Exception {
    complete(started, kim.getId()).andExpect(status().isOk());
    Long courseId = courseSessionRepository.findById(started).orElseThrow().getCourse().getId();
    var detail = courseService.getDetail(courseId);
    var startedSession =
        detail.sessions().stream().filter(s -> s.id().equals(started)).findFirst().orElseThrow();
    assertThat(startedSession.remainingSeats()).isZero();
    var upcomingSession =
        detail.sessions().stream().filter(s -> s.id().equals(upcoming)).findFirst().orElseThrow();
    assertThat(upcomingSession.remainingSeats()).isEqualTo(4);
  }

  private ResultActions complete(Long sessionId, Long... ids) throws Exception {
    return mockMvc.perform(
        post("/api/v1/admin/course-sessions/{id}/completions", sessionId)
            .with(ADMIN)
            .contentType(MediaType.APPLICATION_JSON)
            .content(ids(ids)));
  }

  private static String ids(Long... ids) {
    StringBuilder sb = new StringBuilder("{\"enrollmentIds\":[");
    for (int i = 0; i < ids.length; i++) {
      if (i > 0) {
        sb.append(',');
      }
      sb.append(ids[i]);
    }
    return sb.append("]}").toString();
  }
}
