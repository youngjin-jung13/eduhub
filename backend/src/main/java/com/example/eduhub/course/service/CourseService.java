package com.example.eduhub.course.service;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import com.example.eduhub.course.api.dto.CourseDetailResponse;
import com.example.eduhub.course.api.dto.CourseResponse;
import com.example.eduhub.course.api.dto.CourseSessionResponse;
import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.repository.CourseRepository;
import com.example.eduhub.course.repository.CourseSessionRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
public class CourseService {

  private static final Logger log = LoggerFactory.getLogger(CourseService.class);

  private final CourseRepository courseRepository;
  private final CourseSessionRepository courseSessionRepository;

  /**
   * FR-02 기간에만 선택 주입한다 (구현 EnrollmentSeatCounter는 FR-04에서 추가). FR-04에서 필수 주입으로 바꿔 구현 빈이 빠지면 기동이
   * 실패하게 한다.
   */
  private final ObjectProvider<SessionSeatCounter> seatCounterProvider;

  /** 카운터 빈이 없다는 경고는 요청마다가 아니라 한 번만 남긴다. */
  private final AtomicBoolean missingCounterWarned = new AtomicBoolean(false);

  public CourseService(
      CourseRepository courseRepository,
      CourseSessionRepository courseSessionRepository,
      ObjectProvider<SessionSeatCounter> seatCounterProvider) {
    this.courseRepository = courseRepository;
    this.courseSessionRepository = courseSessionRepository;
    this.seatCounterProvider = seatCounterProvider;
  }

  /** FR-01: 과정명(부분, 대소문자 무시)과 분류(정확히 일치)로 검색한다. 조건이 비어 있으면 무시한다. */
  public Page<CourseResponse> search(String keyword, CourseCategory category, Pageable pageable) {
    List<Specification<Course>> conditions = new ArrayList<>();
    if (StringUtils.hasText(keyword)) {
      conditions.add(CourseRepository.titleContainsIgnoreCase(keyword.trim()));
    }
    if (category != null) {
      conditions.add(CourseRepository.categoryEquals(category));
    }
    return courseRepository
        .findAll(Specification.allOf(conditions), pageable)
        .map(CourseResponse::from);
  }

  /**
   * FR-02: 과정 상세와 회차 목록(시작 일시·ID 순). 남은 자리 = max(0, 정원 − 확정 인원).
   *
   * <p>종료 과정(Q4)과 지난 회차(Q5)도 결정 전까지 그대로 보여 준다. 남은 자리는 조회 시점 값이다.
   */
  public CourseDetailResponse getDetail(Long courseId) {
    Course course =
        courseRepository
            .findById(courseId)
            .orElseThrow(() -> new BusinessException(ErrorCode.COURSE_NOT_FOUND));
    List<CourseSession> sessions =
        courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(courseId);
    Map<Long, Integer> confirmed = countConfirmed(sessions);
    List<CourseSessionResponse> sessionResponses =
        sessions.stream()
            .map(
                session -> {
                  // 결과에 없거나 null인 회차는 확정 인원 0
                  Integer count = confirmed.get(session.getId());
                  int confirmedCount = count == null ? 0 : count;
                  int remaining = Math.max(0, session.getCapacity() - confirmedCount);
                  return CourseSessionResponse.from(session, remaining);
                })
            .toList();
    return CourseDetailResponse.from(course, sessionResponses);
  }

  private Map<Long, Integer> countConfirmed(List<CourseSession> sessions) {
    if (sessions.isEmpty()) {
      return Map.of();
    }
    SessionSeatCounter counter = seatCounterProvider.getIfAvailable();
    if (counter == null) {
      warnMissingCounterOnce();
      return Map.of();
    }
    List<Long> sessionIds = sessions.stream().map(CourseSession::getId).toList();
    return Objects.requireNonNull(
        counter.countConfirmed(sessionIds), "SessionSeatCounter.countConfirmed returned null");
  }

  private void warnMissingCounterOnce() {
    if (missingCounterWarned.compareAndSet(false, true)) {
      log.warn(
          "SessionSeatCounter bean is not available; remainingSeats will equal capacity"
              + " (expected only before FR-04)");
    }
  }
}
