package com.example.eduhub.enrollment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.eduhub.common.config.ClockConfig;
import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import com.example.eduhub.course.domain.CourseSessionStatus;
import com.example.eduhub.course.service.CourseService;
import com.example.eduhub.course.service.SessionSummary;
import com.example.eduhub.enrollment.api.dto.CompletionResultResponse;
import com.example.eduhub.enrollment.domain.Enrollment;
import com.example.eduhub.enrollment.domain.EnrollmentStatus;
import com.example.eduhub.enrollment.repository.EnrollmentRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** D-04 경계: "시작일 당일부터"를 서비스 기준 시간대(Asia/Seoul)의 날짜로 판단하는지 고정 시각으로 검사한다. */
class EnrollmentAdminServiceTest {

  private static final Long SESSION_ID = 7L;

  /** 회차 시작: 2026-12-10 09:00 (서울). UTC로는 2026-12-10 00:00. */
  private static final OffsetDateTime STARTS_AT = OffsetDateTime.parse("2026-12-10T09:00:00+09:00");

  private final EnrollmentRepository repository = mock(EnrollmentRepository.class);
  private final CourseService courseService = mock(CourseService.class);

  private EnrollmentAdminService serviceAt(String seoulDateTime) {
    Clock clock =
        Clock.fixed(
            ZonedDateTime.parse(seoulDateTime + "+09:00[Asia/Seoul]").toInstant(),
            ClockConfig.SERVICE_ZONE);
    when(courseService.getSessionSummary(SESSION_ID))
        .thenReturn(
            new SessionSummary(
                SESSION_ID,
                1L,
                "과정",
                STARTS_AT,
                STARTS_AT.plusHours(9),
                "본사",
                10,
                CourseSessionStatus.OPEN));
    return new EnrollmentAdminService(repository, courseService, clock);
  }

  @Test
  void dayBeforeStartDate_lateNightSeoul_isRejected() {
    // 서울 12-09 23:59 = UTC 12-09 14:59. 시작일 전날이므로 409
    EnrollmentAdminService service = serviceAt("2026-12-09T23:59:59");
    assertThatThrownBy(() -> service.complete(SESSION_ID, List.of(1L)))
        .isInstanceOf(BusinessException.class)
        .satisfies(
            e -> {
              BusinessException be = (BusinessException) e;
              assertThat(be.getErrorCode()).isEqualTo(ErrorCode.SESSION_NOT_STARTED);
              assertThat(be.getMessage()).contains("2026-12-10");
            });
  }

  @Test
  void startDate_earlyMorningSeoul_beforeStartTime_isAllowed() {
    // 서울 12-10 00:00 (UTC로는 아직 12-09). 시작 시각(09:00) 전이지만 시작일 당일이므로 처리한다
    EnrollmentAdminService service = serviceAt("2026-12-10T00:00:00");
    Enrollment confirmed =
        new Enrollment(
            SESSION_ID, "E1001", "김사원", null, EnrollmentStatus.CONFIRMED, STARTS_AT.minusDays(9));
    ReflectionTestUtils.setField(confirmed, "id", 1L);
    when(repository.findAllBySessionIdAndIdInForUpdate(eq(SESSION_ID), any()))
        .thenReturn(List.of(confirmed));

    CompletionResultResponse result = service.complete(SESSION_ID, List.of(1L, 1L));

    assertThat(result.completed()).containsExactly(1L);
    assertThat(result.failed()).isEmpty();
    assertThat(confirmed.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);
  }
}
