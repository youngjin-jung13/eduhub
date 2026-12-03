package com.example.eduhub.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.example.eduhub.common.config.ClockConfig;
import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import com.example.eduhub.course.api.dto.AdminCourseDetailResponse;
import com.example.eduhub.course.api.dto.AdminCourseResponse;
import com.example.eduhub.course.api.dto.AdminCourseSessionResponse;
import com.example.eduhub.course.api.dto.CloseRequest;
import com.example.eduhub.course.api.dto.CourseCreateRequest;
import com.example.eduhub.course.api.dto.CourseSessionCreateRequest;
import com.example.eduhub.course.api.dto.CourseSessionUpdateRequest;
import com.example.eduhub.course.api.dto.CourseUpdateRequest;
import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseSessionStatus;
import com.example.eduhub.course.domain.CourseStatus;
import com.example.eduhub.course.repository.CourseRepository;
import com.example.eduhub.course.repository.CourseSessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CourseAdminServiceTest {

  private static final Long COURSE_ID = 1L;
  private static final Long SESSION_ID = 10L;

  /** 고정 시각: 2030-01-01 09:00 (Asia/Seoul). */
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2030-01-01T00:00:00Z"), ClockConfig.SERVICE_ZONE);

  private static final OffsetDateTime NOW = OffsetDateTime.now(CLOCK);
  private static final OffsetDateTime START = OffsetDateTime.parse("2030-02-01T09:00:00+09:00");
  private static final OffsetDateTime END = START.plusHours(8);

  @Mock private CourseRepository courseRepository;
  @Mock private CourseSessionRepository courseSessionRepository;
  @Mock private ObjectProvider<SessionSeatCounter> seatCounterProvider;
  @Mock private SessionSeatCounter seatCounter;

  private CourseAdminService service;

  @BeforeEach
  void setUp() {
    service =
        new CourseAdminService(
            courseRepository, courseSessionRepository, seatCounterProvider, CLOCK);
  }

  // ---- 과정 등록 ----

  @Test
  void createCourse_savesOpenCourseWithStrippedTitle() {
    when(courseRepository.saveAndFlush(any(Course.class)))
        .thenAnswer(
            invocation -> {
              Course saved = invocation.getArgument(0);
              ReflectionTestUtils.setField(saved, "id", 99L);
              ReflectionTestUtils.setField(saved, "version", 0L);
              return saved;
            });

    AdminCourseResponse response =
        service.createCourse(new CourseCreateRequest("  새 과정  ", CourseCategory.DATA));

    ArgumentCaptor<Course> captor = ArgumentCaptor.forClass(Course.class);
    verify(courseRepository).saveAndFlush(captor.capture());
    assertThat(captor.getValue().getStatus()).isEqualTo(CourseStatus.OPEN);
    assertThat(response.id()).isEqualTo(99L);
    assertThat(response.title()).isEqualTo("새 과정");
    assertThat(response.category()).isEqualTo(CourseCategory.DATA);
    assertThat(response.status()).isEqualTo(CourseStatus.OPEN);
    assertThat(response.statusName()).isEqualTo("운영중");
    assertThat(response.version()).isZero();
  }

  /**
   * @NotBlank는 trim() 기준이라 전각 공백(U+3000)만 있는 값을 통과시킨다. 서비스가 strip() 후 다시 막는다.
   */
  @Test
  void createCourse_blankTitleAfterStrip_isValidationFailed() {
    assertCode(
        () -> service.createCourse(new CourseCreateRequest("\u3000\u3000", CourseCategory.DATA)),
        ErrorCode.VALIDATION_FAILED);
    verifyNoInteractions(courseRepository);
  }

  @Test
  void updateCourse_blankTitleAfterStrip_isValidationFailed() {
    assertCode(
        () ->
            service.updateCourse(
                COURSE_ID, new CourseUpdateRequest("\u3000", CourseCategory.DATA, 0L)),
        ErrorCode.VALIDATION_FAILED);
    verifyNoInteractions(courseRepository);
  }

  // ---- 관리자 상세 ----

  @Test
  void getCourse_returnsVersionAndSessionsWithRemainingSeats() {
    Course course = course(CourseStatus.OPEN, 3L);
    CourseSession first = session(course, 10L, START, 20, CourseSessionStatus.OPEN, 1L);
    CourseSession second = session(course, 11L, START.plusDays(7), 5, CourseSessionStatus.OPEN, 0L);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(List.of(first, second));
    when(seatCounterProvider.getIfAvailable()).thenReturn(seatCounter);
    when(seatCounter.countConfirmed(List.of(10L, 11L))).thenReturn(Map.of(10L, 7, 11L, 9));

    AdminCourseDetailResponse detail = service.getCourse(COURSE_ID);

    assertThat(detail.version()).isEqualTo(3L);
    assertThat(detail.sessions())
        .extracting(AdminCourseSessionResponse::id)
        .containsExactly(10L, 11L);
    assertThat(detail.sessions())
        .extracting(AdminCourseSessionResponse::remainingSeats)
        .containsExactly(13, 0);
    assertThat(detail.sessions())
        .extracting(AdminCourseSessionResponse::version)
        .containsExactly(1L, 0L);
    assertThat(detail.sessions().get(0).courseId()).isEqualTo(COURSE_ID);
    assertThat(detail.sessions().get(0).startsAt()).isEqualTo(START);
  }

  @Test
  void getCourse_withoutCounter_remainingEqualsCapacity() {
    Course course = course(CourseStatus.OPEN, 0L);
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(COURSE_ID))
        .thenReturn(List.of(session(course, 10L, START, 20, CourseSessionStatus.OPEN, 0L)));
    when(seatCounterProvider.getIfAvailable()).thenReturn(null);

    assertThat(service.getCourse(COURSE_ID).sessions().get(0).remainingSeats()).isEqualTo(20);
  }

  @Test
  void getCourse_notFound() {
    when(courseRepository.findById(COURSE_ID)).thenReturn(Optional.empty());

    assertCode(() -> service.getCourse(COURSE_ID), ErrorCode.COURSE_NOT_FOUND);
  }

  // ---- 과정 수정 ----

  @Test
  void updateCourse_locksAndUpdates() {
    Course course = course(CourseStatus.OPEN, 2L);
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.of(course));

    AdminCourseResponse response =
        service.updateCourse(
            COURSE_ID, new CourseUpdateRequest(" 바뀐 과정명 ", CourseCategory.LEADERSHIP, 2L));

    assertThat(response.title()).isEqualTo("바뀐 과정명");
    assertThat(response.category()).isEqualTo(CourseCategory.LEADERSHIP);
    assertThat(course.getTitle()).isEqualTo("바뀐 과정명");
    verify(courseRepository).flush();
    verify(courseRepository, never()).findById(anyLong());
  }

  @Test
  void updateCourse_versionMismatch_isConcurrentModificationAndUnchanged() {
    Course course = course(CourseStatus.OPEN, 3L);
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.of(course));

    assertCode(
        () ->
            service.updateCourse(
                COURSE_ID, new CourseUpdateRequest("바뀐 과정명", CourseCategory.DATA, 2L)),
        ErrorCode.CONCURRENT_MODIFICATION);
    assertThat(course.getTitle()).isEqualTo("과정");
  }

  @Test
  void updateCourse_closedCourse_isCourseClosed() {
    when(courseRepository.findByIdForUpdate(COURSE_ID))
        .thenReturn(Optional.of(course(CourseStatus.CLOSED, 0L)));

    assertCode(
        () ->
            service.updateCourse(
                COURSE_ID, new CourseUpdateRequest("바뀐 과정명", CourseCategory.DATA, 0L)),
        ErrorCode.COURSE_CLOSED);
  }

  @Test
  void updateCourse_notFound() {
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.empty());

    assertCode(
        () ->
            service.updateCourse(COURSE_ID, new CourseUpdateRequest("과정", CourseCategory.DATA, 0L)),
        ErrorCode.COURSE_NOT_FOUND);
  }

  // ---- 과정 종료 ----

  @Test
  void closeCourse_closesCourseAndOpenSessions_lockingCourseThenSessions() {
    Course course = course(CourseStatus.OPEN, 0L);
    CourseSession open = session(course, 10L, START, 20, CourseSessionStatus.OPEN, 0L);
    CourseSession started =
        session(course, 11L, NOW.minusDays(1), 20, CourseSessionStatus.OPEN, 0L);
    CourseSession closed = session(course, 12L, START, 20, CourseSessionStatus.CLOSED, 0L);
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findAllByCourseIdOrderByIdForUpdate(COURSE_ID))
        .thenReturn(List.of(open, started, closed));

    AdminCourseResponse response = service.closeCourse(COURSE_ID, new CloseRequest(0L));

    assertThat(response.status()).isEqualTo(CourseStatus.CLOSED);
    assertThat(response.statusName()).isEqualTo("종료");
    assertThat(course.getStatus()).isEqualTo(CourseStatus.CLOSED);
    assertThat(List.of(open, started, closed))
        .extracting(CourseSession::getStatus)
        .containsOnly(CourseSessionStatus.CLOSED);
    InOrder order = inOrder(courseRepository, courseSessionRepository);
    order.verify(courseRepository).findByIdForUpdate(COURSE_ID);
    order.verify(courseSessionRepository).findAllByCourseIdOrderByIdForUpdate(COURSE_ID);
    order.verify(courseRepository).flush();
  }

  @Test
  void closeCourse_alreadyClosed_isIdempotent() {
    Course course = course(CourseStatus.CLOSED, 4L);
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findAllByCourseIdOrderByIdForUpdate(COURSE_ID))
        .thenReturn(List.of());

    AdminCourseResponse response = service.closeCourse(COURSE_ID, new CloseRequest(4L));

    assertThat(response.status()).isEqualTo(CourseStatus.CLOSED);
    assertThat(response.version()).isEqualTo(4L);
  }

  /** 멱등 종료는 version을 검사하지 않는다 (상태가 바뀔 때만 검사). */
  @Test
  void closeCourse_alreadyClosedWithStaleVersion_returnsCurrentState() {
    when(courseRepository.findByIdForUpdate(COURSE_ID))
        .thenReturn(Optional.of(course(CourseStatus.CLOSED, 4L)));
    when(courseSessionRepository.findAllByCourseIdOrderByIdForUpdate(COURSE_ID))
        .thenReturn(List.of());

    AdminCourseResponse response = service.closeCourse(COURSE_ID, new CloseRequest(3L));

    assertThat(response.status()).isEqualTo(CourseStatus.CLOSED);
    assertThat(response.version()).isEqualTo(4L);
  }

  /** 데이터가 어긋나 종료된 과정에 OPEN 회차가 남아 있으면, 다시 종료할 때 과정 → 회차 순으로 잠그고 닫는다. */
  @Test
  void closeCourse_alreadyClosed_closesLeftoverOpenSessions() {
    Course course = course(CourseStatus.CLOSED, 4L);
    CourseSession leftover = session(course, 10L, START, 20, CourseSessionStatus.OPEN, 0L);
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.findAllByCourseIdOrderByIdForUpdate(COURSE_ID))
        .thenReturn(List.of(leftover));

    service.closeCourse(COURSE_ID, new CloseRequest(0L));

    assertThat(leftover.getStatus()).isEqualTo(CourseSessionStatus.CLOSED);
    InOrder order = inOrder(courseRepository, courseSessionRepository);
    order.verify(courseRepository).findByIdForUpdate(COURSE_ID);
    order.verify(courseSessionRepository).findAllByCourseIdOrderByIdForUpdate(COURSE_ID);
    order.verify(courseRepository).flush();
  }

  @Test
  void closeCourse_versionMismatch_doesNotLockSessions() {
    Course course = course(CourseStatus.OPEN, 1L);
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.of(course));

    assertCode(
        () -> service.closeCourse(COURSE_ID, new CloseRequest(0L)),
        ErrorCode.CONCURRENT_MODIFICATION);
    assertThat(course.getStatus()).isEqualTo(CourseStatus.OPEN);
    verifyNoInteractions(courseSessionRepository);
  }

  @Test
  void closeCourse_notFound() {
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.empty());

    assertCode(
        () -> service.closeCourse(COURSE_ID, new CloseRequest(0L)), ErrorCode.COURSE_NOT_FOUND);
  }

  // ---- 회차 등록 ----

  @Test
  void createSession_locksCourseAndSavesOpenSession() {
    Course course = course(CourseStatus.OPEN, 0L);
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.of(course));
    when(courseSessionRepository.saveAndFlush(any(CourseSession.class)))
        .thenAnswer(
            invocation -> {
              CourseSession saved = invocation.getArgument(0);
              ReflectionTestUtils.setField(saved, "id", 50L);
              ReflectionTestUtils.setField(saved, "version", 0L);
              return saved;
            });

    AdminCourseSessionResponse response =
        service.createSession(COURSE_ID, new CourseSessionCreateRequest(START, END, " 본사 3층 ", 20));

    assertThat(response.id()).isEqualTo(50L);
    assertThat(response.courseId()).isEqualTo(COURSE_ID);
    assertThat(response.location()).isEqualTo("본사 3층");
    assertThat(response.capacity()).isEqualTo(20);
    assertThat(response.remainingSeats()).isEqualTo(20);
    assertThat(response.status()).isEqualTo(CourseSessionStatus.OPEN);
    assertThat(response.version()).isZero();
    verify(courseRepository).findByIdForUpdate(COURSE_ID);
    verifyNoInteractions(seatCounterProvider);
  }

  @Test
  void createSession_closedCourse_isCourseClosed() {
    when(courseRepository.findByIdForUpdate(COURSE_ID))
        .thenReturn(Optional.of(course(CourseStatus.CLOSED, 0L)));

    assertCode(
        () ->
            service.createSession(COURSE_ID, new CourseSessionCreateRequest(START, END, "본사", 20)),
        ErrorCode.COURSE_CLOSED);
    verify(courseSessionRepository, never()).saveAndFlush(any());
  }

  @Test
  void createSession_startBeforeNow_isStartInPast() {
    when(courseRepository.findByIdForUpdate(COURSE_ID))
        .thenReturn(Optional.of(course(CourseStatus.OPEN, 0L)));

    assertCode(
        () ->
            service.createSession(
                COURSE_ID, new CourseSessionCreateRequest(NOW.minusMinutes(1), END, "본사", 20)),
        ErrorCode.SESSION_START_IN_PAST);
  }

  @Test
  void createSession_startExactlyNow_isStartInPast() {
    when(courseRepository.findByIdForUpdate(COURSE_ID))
        .thenReturn(Optional.of(course(CourseStatus.OPEN, 0L)));

    assertCode(
        () -> service.createSession(COURSE_ID, new CourseSessionCreateRequest(NOW, END, "본사", 20)),
        ErrorCode.SESSION_START_IN_PAST);
  }

  @Test
  void createSession_blankLocationAfterStrip_isValidationFailed() {
    assertCode(
        () ->
            service.createSession(
                COURSE_ID, new CourseSessionCreateRequest(START, END, " \u3000 ", 20)),
        ErrorCode.VALIDATION_FAILED);
    verifyNoInteractions(courseRepository, courseSessionRepository);
  }

  @Test
  void createSession_endNotAfterStart_isValidationFailed() {
    when(courseRepository.findByIdForUpdate(COURSE_ID))
        .thenReturn(Optional.of(course(CourseStatus.OPEN, 0L)));

    assertCode(
        () ->
            service.createSession(
                COURSE_ID, new CourseSessionCreateRequest(START, START, "본사", 20)),
        ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void createSession_courseNotFound() {
    when(courseRepository.findByIdForUpdate(COURSE_ID)).thenReturn(Optional.empty());

    assertCode(
        () ->
            service.createSession(COURSE_ID, new CourseSessionCreateRequest(START, END, "본사", 20)),
        ErrorCode.COURSE_NOT_FOUND);
  }

  // ---- 회차 수정 ----

  @Test
  void updateSession_locksOnlySessionAndUpdates() {
    Course course = course(CourseStatus.OPEN, 0L);
    CourseSession session = session(course, SESSION_ID, START, 20, CourseSessionStatus.OPEN, 1L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));
    when(seatCounterProvider.getIfAvailable()).thenReturn(seatCounter);
    when(seatCounter.countConfirmed(List.of(SESSION_ID))).thenReturn(Map.of(SESSION_ID, 3));
    OffsetDateTime newStart = START.plusDays(1);

    AdminCourseSessionResponse response =
        service.updateSession(
            SESSION_ID,
            new CourseSessionUpdateRequest(newStart, newStart.plusHours(4), " 온라인 ", 10, 1L));

    assertThat(response.startsAt()).isEqualTo(newStart);
    assertThat(response.location()).isEqualTo("온라인");
    assertThat(response.capacity()).isEqualTo(10);
    assertThat(response.remainingSeats()).isEqualTo(7);
    assertThat(response.endsAt()).isEqualTo(newStart.plusHours(4));
    verify(courseSessionRepository).flush();
    // 회차 수정은 과정 행을 잠그거나 엔티티로 읽지 않는다. 회차 락 이후 상태만 따로 읽는다.
    InOrder order = inOrder(courseSessionRepository, courseRepository);
    order.verify(courseSessionRepository).findByIdForUpdate(SESSION_ID);
    order.verify(courseRepository).findStatusById(COURSE_ID);
    verifyNoMoreInteractions(courseRepository);
  }

  @Test
  void updateSession_courseClosed_isCourseClosedEvenIfSessionOpen() {
    CourseSession session =
        session(course(CourseStatus.OPEN, 0L), SESSION_ID, START, 20, CourseSessionStatus.OPEN, 0L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));
    when(courseRepository.findStatusById(COURSE_ID)).thenReturn(Optional.of(CourseStatus.CLOSED));

    assertCode(
        () -> service.updateSession(SESSION_ID, updateRequest(30, 0L)), ErrorCode.COURSE_CLOSED);
    assertThat(session.getCapacity()).isEqualTo(20);
  }

  @Test
  void updateSession_blankLocationAfterStrip_isValidationFailed() {
    assertCode(
        () ->
            service.updateSession(
                SESSION_ID, new CourseSessionUpdateRequest(START, END, "\u3000", 20, 0L)),
        ErrorCode.VALIDATION_FAILED);
    verifyNoInteractions(courseSessionRepository);
  }

  @Test
  void updateSession_notFound() {
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.empty());

    assertCode(
        () -> service.updateSession(SESSION_ID, updateRequest(20, 0L)),
        ErrorCode.SESSION_NOT_FOUND);
  }

  @Test
  void updateSession_versionMismatch_isConcurrentModification() {
    CourseSession session =
        session(course(CourseStatus.OPEN, 0L), SESSION_ID, START, 20, CourseSessionStatus.OPEN, 2L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

    assertCode(
        () -> service.updateSession(SESSION_ID, updateRequest(20, 1L)),
        ErrorCode.CONCURRENT_MODIFICATION);
    verifyNoInteractions(seatCounterProvider);
  }

  @Test
  void updateSession_closedSession_isSessionClosed() {
    CourseSession session =
        session(
            course(CourseStatus.OPEN, 0L), SESSION_ID, START, 20, CourseSessionStatus.CLOSED, 0L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

    assertCode(
        () -> service.updateSession(SESSION_ID, updateRequest(20, 0L)), ErrorCode.SESSION_CLOSED);
  }

  @Test
  void updateSession_startedSession_isAlreadyStarted() {
    CourseSession session =
        session(course(CourseStatus.OPEN, 0L), SESSION_ID, NOW, 20, CourseSessionStatus.OPEN, 0L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

    assertCode(
        () -> service.updateSession(SESSION_ID, updateRequest(20, 0L)),
        ErrorCode.SESSION_ALREADY_STARTED);
  }

  @Test
  void updateSession_newStartInPast_isStartInPast() {
    CourseSession session =
        session(course(CourseStatus.OPEN, 0L), SESSION_ID, START, 20, CourseSessionStatus.OPEN, 0L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

    assertCode(
        () ->
            service.updateSession(
                SESSION_ID, new CourseSessionUpdateRequest(NOW.minusDays(1), END, "본사", 20, 0L)),
        ErrorCode.SESSION_START_IN_PAST);
  }

  @Test
  void updateSession_capacityBelowConfirmed_isRejectedUsingCounter() {
    CourseSession session =
        session(course(CourseStatus.OPEN, 0L), SESSION_ID, START, 10, CourseSessionStatus.OPEN, 0L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));
    when(seatCounterProvider.getIfAvailable()).thenReturn(seatCounter);
    when(seatCounter.countConfirmed(anyCollection())).thenReturn(Map.of(SESSION_ID, 5));

    assertCode(
        () -> service.updateSession(SESSION_ID, updateRequest(4, 0L)),
        ErrorCode.CAPACITY_BELOW_CONFIRMED);
    assertThat(session.getCapacity()).isEqualTo(10);
    InOrder order = inOrder(courseSessionRepository, seatCounter);
    order.verify(courseSessionRepository).findByIdForUpdate(SESSION_ID);
    order.verify(seatCounter).countConfirmed(List.of(SESSION_ID));
  }

  @Test
  void updateSession_withoutCounter_treatsConfirmedAsZero() {
    CourseSession session =
        session(course(CourseStatus.OPEN, 0L), SESSION_ID, START, 10, CourseSessionStatus.OPEN, 0L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));
    when(seatCounterProvider.getIfAvailable()).thenReturn(null);

    AdminCourseSessionResponse response = service.updateSession(SESSION_ID, updateRequest(1, 0L));

    assertThat(response.capacity()).isEqualTo(1);
    assertThat(response.remainingSeats()).isEqualTo(1);
  }

  // ---- 회차 종료 ----

  @Test
  void closeSession_startedSession_isClosed() {
    CourseSession session =
        session(
            course(CourseStatus.OPEN, 0L),
            SESSION_ID,
            NOW.minusDays(1),
            20,
            CourseSessionStatus.OPEN,
            0L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

    AdminCourseSessionResponse response = service.closeSession(SESSION_ID, new CloseRequest(0L));

    assertThat(response.status()).isEqualTo(CourseSessionStatus.CLOSED);
    assertThat(response.statusName()).isEqualTo("종료");
    verify(courseSessionRepository).flush();
    verifyNoInteractions(courseRepository);
  }

  @Test
  void closeSession_alreadyClosed_isIdempotent() {
    CourseSession session =
        session(
            course(CourseStatus.OPEN, 0L), SESSION_ID, START, 20, CourseSessionStatus.CLOSED, 5L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

    AdminCourseSessionResponse response = service.closeSession(SESSION_ID, new CloseRequest(5L));

    assertThat(response.status()).isEqualTo(CourseSessionStatus.CLOSED);
    assertThat(response.version()).isEqualTo(5L);
  }

  @Test
  void closeSession_alreadyClosedWithStaleVersion_returnsCurrentState() {
    CourseSession session =
        session(
            course(CourseStatus.OPEN, 0L), SESSION_ID, START, 20, CourseSessionStatus.CLOSED, 5L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

    AdminCourseSessionResponse response = service.closeSession(SESSION_ID, new CloseRequest(1L));

    assertThat(response.status()).isEqualTo(CourseSessionStatus.CLOSED);
    assertThat(response.version()).isEqualTo(5L);
    verify(courseSessionRepository, never()).flush();
  }

  @Test
  void closeSession_versionMismatch_isConcurrentModification() {
    CourseSession session =
        session(course(CourseStatus.OPEN, 0L), SESSION_ID, START, 20, CourseSessionStatus.OPEN, 1L);
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

    assertCode(
        () -> service.closeSession(SESSION_ID, new CloseRequest(0L)),
        ErrorCode.CONCURRENT_MODIFICATION);
    assertThat(session.getStatus()).isEqualTo(CourseSessionStatus.OPEN);
  }

  @Test
  void closeSession_notFound() {
    when(courseSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.empty());

    assertCode(
        () -> service.closeSession(SESSION_ID, new CloseRequest(0L)), ErrorCode.SESSION_NOT_FOUND);
  }

  // ---- 도우미 ----

  private static CourseSessionUpdateRequest updateRequest(int capacity, Long version) {
    return new CourseSessionUpdateRequest(START, END, "본사", capacity, version);
  }

  private static Course course(CourseStatus status, Long version) {
    Course course = new Course("과정", CourseCategory.DEVELOPMENT, status);
    ReflectionTestUtils.setField(course, "id", COURSE_ID);
    ReflectionTestUtils.setField(course, "version", version);
    return course;
  }

  private static CourseSession session(
      Course course,
      Long id,
      OffsetDateTime startsAt,
      int capacity,
      CourseSessionStatus status,
      Long version) {
    CourseSession session =
        new CourseSession(course, startsAt, startsAt.plusHours(8), "본사", capacity, status);
    ReflectionTestUtils.setField(session, "id", id);
    ReflectionTestUtils.setField(session, "version", version);
    return session;
  }

  private static void assertCode(ThrowingCallable call, ErrorCode expected) {
    assertThatThrownBy(call)
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(expected);
  }
}
