package com.example.eduhub.course.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class CourseSessionTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2030-01-01T09:00:00+09:00");
  private static final OffsetDateTime START = OffsetDateTime.parse("2030-02-01T09:00:00+09:00");
  private static final OffsetDateTime END = START.plusHours(8);

  private final Course openCourse = new Course("과정", CourseCategory.DATA, CourseStatus.OPEN);

  // ---- create ----

  @Test
  void create_validInput_isOpen() {
    CourseSession session = CourseSession.create(openCourse, START, END, "본사", 20, NOW);

    assertThat(session.getCourse()).isSameAs(openCourse);
    assertThat(session.getStartsAt()).isEqualTo(START);
    assertThat(session.getEndsAt()).isEqualTo(END);
    assertThat(session.getLocation()).isEqualTo("본사");
    assertThat(session.getCapacity()).isEqualTo(20);
    assertThat(session.getStatus()).isEqualTo(CourseSessionStatus.OPEN);
  }

  @Test
  void create_startExactlyNow_isStartInPast() {
    assertCode(
        () -> CourseSession.create(openCourse, NOW, NOW.plusHours(1), "본사", 1, NOW),
        ErrorCode.SESSION_START_IN_PAST);
  }

  @Test
  void create_startOneSecondAfterNow_isAllowed() {
    CourseSession session =
        CourseSession.create(openCourse, NOW.plusSeconds(1), NOW.plusHours(1), "본사", 1, NOW);

    assertThat(session.getStartsAt()).isEqualTo(NOW.plusSeconds(1));
  }

  @Test
  void create_closedCourse_isCourseClosed() {
    Course closed = new Course("과정", CourseCategory.DATA, CourseStatus.CLOSED);

    assertCode(
        () -> CourseSession.create(closed, START, END, "본사", 20, NOW), ErrorCode.COURSE_CLOSED);
  }

  @Test
  void create_startInPast_isStartInPast() {
    assertCode(
        () -> CourseSession.create(openCourse, NOW.minusSeconds(1), END, "본사", 20, NOW),
        ErrorCode.SESSION_START_IN_PAST);
  }

  /** 오프셋이 달라도 같은 순간으로 비교한다 (UTC 00:00 = 서울 09:00 = NOW). */
  @Test
  void create_pastInOtherOffset_isStartInPast() {
    OffsetDateTime oneSecondBeforeNowInUtc =
        OffsetDateTime.of(2029, 12, 31, 23, 59, 59, 0, ZoneOffset.UTC);

    assertCode(
        () -> CourseSession.create(openCourse, oneSecondBeforeNowInUtc, END, "본사", 20, NOW),
        ErrorCode.SESSION_START_IN_PAST);
  }

  @Test
  void create_endsNotAfterStarts_isValidationFailed() {
    assertCode(
        () -> CourseSession.create(openCourse, START, START, "본사", 20, NOW),
        ErrorCode.VALIDATION_FAILED);
    assertCode(
        () -> CourseSession.create(openCourse, START, START.minusHours(1), "본사", 20, NOW),
        ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void create_zeroCapacity_isValidationFailed() {
    assertCode(
        () -> CourseSession.create(openCourse, START, END, "본사", 0, NOW),
        ErrorCode.VALIDATION_FAILED);
  }

  // ---- update ----

  @Test
  void update_futureOpenSession_changesAllFields() {
    CourseSession session = openSession(START, 20);
    OffsetDateTime newStart = START.plusDays(1);

    session.update(newStart, newStart.plusHours(2), "온라인", 30, 0, NOW);

    assertThat(session.getStartsAt()).isEqualTo(newStart);
    assertThat(session.getEndsAt()).isEqualTo(newStart.plusHours(2));
    assertThat(session.getLocation()).isEqualTo("온라인");
    assertThat(session.getCapacity()).isEqualTo(30);
  }

  /** 같은 순간을 다른 오프셋으로 보내면 값을 바꾸지 않는다 (불필요한 version 증가 방지). */
  @Test
  void update_sameInstantDifferentOffset_keepsStoredValue() {
    OffsetDateTime storedUtc = START.withOffsetSameInstant(ZoneOffset.UTC);
    CourseSession session =
        new CourseSession(
            openCourse,
            storedUtc,
            END.withOffsetSameInstant(ZoneOffset.UTC),
            "본사",
            20,
            CourseSessionStatus.OPEN);

    session.update(START, END, "본사", 20, 0, NOW);

    assertThat(session.getStartsAt()).isSameAs(storedUtc);
  }

  @Test
  void update_closedSession_isSessionClosed() {
    CourseSession session =
        new CourseSession(openCourse, START, END, "본사", 20, CourseSessionStatus.CLOSED);

    assertCode(() -> session.update(START, END, "온라인", 20, 0, NOW), ErrorCode.SESSION_CLOSED);
    assertThat(session.getLocation()).isEqualTo("본사");
  }

  @Test
  void update_startedSession_isAlreadyStarted() {
    CourseSession startedNow = openSession(NOW, 20);
    CourseSession startedBefore = openSession(NOW.minusDays(1), 20);

    assertCode(
        () -> startedNow.update(START, END, "본사", 20, 0, NOW), ErrorCode.SESSION_ALREADY_STARTED);
    assertCode(
        () -> startedBefore.update(START, END, "본사", 20, 0, NOW),
        ErrorCode.SESSION_ALREADY_STARTED);
  }

  @Test
  void update_newStartInPast_isStartInPast() {
    CourseSession session = openSession(START, 20);

    assertCode(
        () -> session.update(NOW.minusHours(1), END, "본사", 20, 0, NOW),
        ErrorCode.SESSION_START_IN_PAST);
  }

  /** 경계: 새 시작 일시가 현재와 같으면 미래가 아니다 (이미 시작 판정과 같은 경계). */
  @Test
  void update_newStartExactlyNow_isStartInPast() {
    CourseSession session = openSession(START, 20);

    assertCode(() -> session.update(NOW, END, "본사", 20, 0, NOW), ErrorCode.SESSION_START_IN_PAST);
  }

  @Test
  void update_endsNotAfterStarts_isValidationFailed() {
    CourseSession session = openSession(START, 20);

    assertCode(() -> session.update(START, START, "본사", 20, 0, NOW), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void update_capacityBelowConfirmed_isRejected() {
    CourseSession session = openSession(START, 20);

    assertCode(
        () -> session.update(START, END, "본사", 4, 5, NOW), ErrorCode.CAPACITY_BELOW_CONFIRMED);
    assertThat(session.getCapacity()).isEqualTo(20);
  }

  @Test
  void update_capacityReducedToConfirmed_isAllowed() {
    CourseSession session = openSession(START, 20);

    session.update(START, END, "본사", 5, 5, NOW);

    assertThat(session.getCapacity()).isEqualTo(5);
  }

  @Test
  void update_capacityIncreased_ignoresConfirmed() {
    CourseSession session = openSession(START, 3);

    session.update(START, END, "본사", 4, 10, NOW);

    assertThat(session.getCapacity()).isEqualTo(4);
  }

  // ---- close ----

  @Test
  void close_openSession_becomesClosed() {
    CourseSession session = openSession(START, 20);

    assertThat(session.close()).isTrue();
    assertThat(session.getStatus()).isEqualTo(CourseSessionStatus.CLOSED);
  }

  @Test
  void close_startedSession_isAllowed() {
    CourseSession session = openSession(NOW.minusDays(1), 20);

    assertThat(session.close()).isTrue();
    assertThat(session.isClosed()).isTrue();
  }

  @Test
  void close_alreadyClosed_isIdempotent() {
    CourseSession session =
        new CourseSession(openCourse, START, END, "본사", 20, CourseSessionStatus.CLOSED);

    assertThat(session.close()).isFalse();
    assertThat(session.getStatus()).isEqualTo(CourseSessionStatus.CLOSED);
  }

  private CourseSession openSession(OffsetDateTime startsAt, int capacity) {
    return new CourseSession(
        openCourse, startsAt, startsAt.plusHours(8), "본사", capacity, CourseSessionStatus.OPEN);
  }

  private static void assertCode(ThrowingCallable call, ErrorCode expected) {
    assertThatThrownBy(call)
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(expected);
  }
}
