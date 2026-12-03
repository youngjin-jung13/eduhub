package com.example.eduhub.course.service;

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
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseStatus;
import com.example.eduhub.course.repository.CourseRepository;
import com.example.eduhub.course.repository.CourseSessionRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-03 관리자 과정·회차 등록·수정·종료.
 *
 * <ul>
 *   <li>권한: URL 규칙(/api/v1/admin/**)과 별개로 이 클래스에도 ADMIN 권한을 건다 (두 겹, NFR-03).
 *   <li>동시 수정: 요청의 version과 락으로 읽은 현재 version이 다르면 409 CONCURRENT_MODIFICATION.
 *   <li>락 순서: 과정 → 회차(ID 오름차순). 회차 수정·종료는 회차 행만 잠그고 과정을 읽지 않는다 (FR-04 신청과 같은 락).
 *   <li>응답 version은 변경을 flush한 뒤의 값이다.
 * </ul>
 */
@Service
@Transactional
@PreAuthorize("hasRole('ADMIN')")
public class CourseAdminService {

  private final CourseRepository courseRepository;
  private final CourseSessionRepository courseSessionRepository;

  /** FR-04 전에는 구현 빈이 없다 → 확정 인원 0. FR-04에서 CourseService와 함께 필수 주입으로 바꾼다. */
  private final ObjectProvider<SessionSeatCounter> seatCounterProvider;

  private final Clock clock;

  public CourseAdminService(
      CourseRepository courseRepository,
      CourseSessionRepository courseSessionRepository,
      ObjectProvider<SessionSeatCounter> seatCounterProvider,
      Clock clock) {
    this.courseRepository = courseRepository;
    this.courseSessionRepository = courseSessionRepository;
    this.seatCounterProvider = seatCounterProvider;
    this.clock = clock;
  }

  /** 과정 등록. 상태는 바로 OPEN (임시 저장 상태는 미결 Q10). */
  public AdminCourseResponse createCourse(CourseCreateRequest request) {
    String title = requireText(request.title(), "과정명");
    Course course =
        courseRepository.saveAndFlush(new Course(title, request.category(), CourseStatus.OPEN));
    return AdminCourseResponse.from(course);
  }

  /** 관리자 상세: FR-02 상세와 같은 구조 + version. 락을 잡지 않는다. */
  @Transactional(readOnly = true)
  public AdminCourseDetailResponse getCourse(Long courseId) {
    Course course =
        courseRepository
            .findById(courseId)
            .orElseThrow(() -> new BusinessException(ErrorCode.COURSE_NOT_FOUND));
    List<CourseSession> sessions =
        courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(courseId);
    Map<Long, Integer> confirmed = countConfirmedOf(sessions);
    List<AdminCourseSessionResponse> sessionResponses =
        sessions.stream()
            .map(
                session ->
                    AdminCourseSessionResponse.from(
                        session, remainingSeats(session, confirmed.get(session.getId()))))
            .toList();
    return AdminCourseDetailResponse.from(course, sessionResponses);
  }

  public AdminCourseResponse updateCourse(Long courseId, CourseUpdateRequest request) {
    String title = requireText(request.title(), "과정명");
    Course course = lockCourse(courseId);
    checkVersion(course.getVersion(), request.version());
    course.update(title, request.category());
    courseRepository.flush();
    return AdminCourseResponse.from(course);
  }

  /**
   * 과정 종료. 같은 트랜잭션에서 그 과정의 OPEN 회차를 모두 CLOSED로 바꾼다 (Q3 결정).
   *
   * <p>락 순서: 과정 행 → 회차 행 전부(ID 오름차순).
   *
   * <p>멱등: 이미 종료된 과정이면 요청 version을 검사하지 않고 200으로 현재 상태를 돌려준다 (version은 상태가 실제로 바뀔 때만 검사). 이때도 회차를
   * 잠가 남아 있는 OPEN 회차가 있으면 닫는다 — "종료된 과정 ⇒ 읽기 전용"을 데이터가 어긋난 경우에도 지키기 위해서다 (정상 흐름에서는 바뀌는 것이 없다).
   */
  public AdminCourseResponse closeCourse(Long courseId, CloseRequest request) {
    Course course = lockCourse(courseId);
    if (!course.isClosed()) {
      checkVersion(course.getVersion(), request.version());
    }
    List<CourseSession> sessions =
        courseSessionRepository.findAllByCourseIdOrderByIdForUpdate(courseId);
    course.close();
    sessions.forEach(CourseSession::close);
    courseRepository.flush();
    return AdminCourseResponse.from(course);
  }

  /**
   * 회차 등록. 과정 행을 잠가 과정 종료와 직렬화한다 (종료가 새 회차를 놓쳐 종료된 과정에 OPEN 회차가 남는 것을 막는다).
   *
   * <p>새 회차는 신청이 없으므로 남은 자리 = 정원.
   */
  public AdminCourseSessionResponse createSession(
      Long courseId, CourseSessionCreateRequest request) {
    String location = requireText(request.location(), "장소");
    Course course = lockCourse(courseId);
    CourseSession session =
        CourseSession.create(
            course, request.startsAt(), request.endsAt(), location, request.capacity(), now());
    courseSessionRepository.saveAndFlush(session);
    return AdminCourseSessionResponse.from(session, session.getCapacity());
  }

  /**
   * 회차 수정. 회차 행만 잠그고, 정원 축소 검사의 확정 인원은 그 락 아래에서 센다 (S7).
   *
   * <p>과정 상태는 락을 얻은 뒤 상태만 읽는 별도 쿼리로 확인한다 (조인·session.getCourse() 로딩 없음 → 과정 행을 잠그지 않고 1차 캐시에도 올리지
   * 않는다). 과정이 종료됐으면 회차가 OPEN으로 남아 있어도 수정할 수 없다.
   */
  public AdminCourseSessionResponse updateSession(
      Long sessionId, CourseSessionUpdateRequest request) {
    String location = requireText(request.location(), "장소");
    CourseSession session = lockSession(sessionId);
    checkVersion(session.getVersion(), request.version());
    // getCourse().getId()는 지연 로딩 프록시의 식별자만 읽는다 (과정 SELECT 없음).
    Long courseId = session.getCourse().getId();
    if (courseRepository.findStatusById(courseId).orElse(null) == CourseStatus.CLOSED) {
      throw new BusinessException(ErrorCode.COURSE_CLOSED);
    }
    int confirmed = countConfirmed(sessionId);
    session.update(
        request.startsAt(), request.endsAt(), location, request.capacity(), confirmed, now());
    courseSessionRepository.flush();
    return AdminCourseSessionResponse.from(session, remainingSeats(session, confirmed));
  }

  /** 회차 종료. 이미 시작한 회차도 종료할 수 있다. 이미 종료된 회차면 요청 version을 검사하지 않고 200으로 현재 상태를 돌려준다 (멱등). */
  public AdminCourseSessionResponse closeSession(Long sessionId, CloseRequest request) {
    CourseSession session = lockSession(sessionId);
    if (!session.isClosed()) {
      checkVersion(session.getVersion(), request.version());
      session.close();
      courseSessionRepository.flush();
    }
    return AdminCourseSessionResponse.from(
        session, remainingSeats(session, countConfirmed(sessionId)));
  }

  /**
   * 앞뒤 공백을 strip()으로 지운 값. @NotBlank는 trim() 기준이라 전각 공백(U+3000) 같은 유니코드 공백만 있는 값을 통과시키므로 여기서 다시
   * 검사한다 (400 VALIDATION_FAILED).
   */
  private static String requireText(String value, String fieldName) {
    String stripped = value == null ? "" : value.strip();
    if (stripped.isEmpty()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, fieldName + "은(는) 공백일 수 없습니다.");
    }
    return stripped;
  }

  private Course lockCourse(Long courseId) {
    return courseRepository
        .findByIdForUpdate(courseId)
        .orElseThrow(() -> new BusinessException(ErrorCode.COURSE_NOT_FOUND));
  }

  private CourseSession lockSession(Long sessionId) {
    return courseSessionRepository
        .findByIdForUpdate(sessionId)
        .orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND));
  }

  private static void checkVersion(Long current, Long requested) {
    if (!Objects.equals(current, requested)) {
      throw new BusinessException(ErrorCode.CONCURRENT_MODIFICATION);
    }
  }

  private OffsetDateTime now() {
    return OffsetDateTime.now(clock);
  }

  private int countConfirmed(Long sessionId) {
    Integer count = countConfirmedByIds(List.of(sessionId)).get(sessionId);
    return count == null ? 0 : count;
  }

  private Map<Long, Integer> countConfirmedOf(List<CourseSession> sessions) {
    if (sessions.isEmpty()) {
      return Map.of();
    }
    return countConfirmedByIds(sessions.stream().map(CourseSession::getId).toList());
  }

  private Map<Long, Integer> countConfirmedByIds(List<Long> sessionIds) {
    SessionSeatCounter counter = seatCounterProvider.getIfAvailable();
    if (counter == null) {
      // 경고는 CourseService가 한 번 남긴다 (FR-04 전까지 예상된 상태).
      return Map.of();
    }
    return Objects.requireNonNull(
        counter.countConfirmed(sessionIds), "SessionSeatCounter.countConfirmed returned null");
  }

  private static int remainingSeats(CourseSession session, Integer confirmed) {
    return Math.max(0, session.getCapacity() - (confirmed == null ? 0 : confirmed));
  }
}
