package com.example.eduhub.enrollment.service;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import com.example.eduhub.course.service.CourseService;
import com.example.eduhub.course.service.SessionSummary;
import com.example.eduhub.enrollment.api.dto.CompletionResultResponse;
import com.example.eduhub.enrollment.api.dto.CompletionResultResponse.Failure;
import com.example.eduhub.enrollment.api.dto.RosterEntryResponse;
import com.example.eduhub.enrollment.api.dto.SessionRosterResponse;
import com.example.eduhub.enrollment.domain.Enrollment;
import com.example.eduhub.enrollment.domain.EnrollmentStatus;
import com.example.eduhub.enrollment.repository.EnrollmentRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-08 관리자 회차 명단 조회와 수료 처리. 수료 처리는 관리자만 한다 (D-03). 권한은 URL 규칙과 이 클래스의 @PreAuthorize 두 겹.
 *
 * <ul>
 *   <li>확정자 = 확정·수료 (신청 순), 대기자 = 대기 (신청 순 = 대기 순번). 취소는 명단에 나오지 않는다.
 *   <li>D-04: 회차 시작일(Asia/Seoul) 당일부터 수료 처리할 수 있다. 그 전이면 409 SESSION_NOT_STARTED.
 *   <li>D-05: 여러 명 중 일부가 안 되면 되는 사람만 처리하고, 안 된 사람은 사유와 함께 돌려준다.
 *   <li>D-06: 확정(CONFIRMED)만 수료로 바꾼다. 대기·취소·이미 수료·이 회차 신청 아님은 사유를 돌려준다.
 * </ul>
 */
@Service
@Transactional
@PreAuthorize("hasRole('ADMIN')")
public class EnrollmentAdminService {

  static final String REASON_ALREADY_COMPLETED = "이미 수료 처리됨";
  static final String REASON_WAITING = "대기 중인 신청";
  static final String REASON_CANCELLED = "취소된 신청";
  static final String REASON_NOT_IN_SESSION = "이 회차 신청 내역 없음";

  private final EnrollmentRepository enrollmentRepository;
  private final CourseService courseService;
  private final Clock clock;

  public EnrollmentAdminService(
      EnrollmentRepository enrollmentRepository, CourseService courseService, Clock clock) {
    this.enrollmentRepository = enrollmentRepository;
    this.courseService = courseService;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public SessionRosterResponse getRoster(Long sessionId) {
    return buildRoster(courseService.getSessionSummary(sessionId));
  }

  public CompletionResultResponse complete(Long sessionId, List<Long> enrollmentIds) {
    SessionSummary session = courseService.getSessionSummary(sessionId);
    // 시작 일시는 SessionSummary에서 이미 Asia/Seoul로 바뀌어 있다. "오늘"도 같은 시간대의 Clock으로 구한다.
    LocalDate startDate = session.startsAt().toLocalDate();
    if (LocalDate.now(clock).isBefore(startDate)) {
      throw new BusinessException(
          ErrorCode.SESSION_NOT_STARTED, "회차 시작일(" + startDate + ") 전에는 수료 처리할 수 없습니다.");
    }

    Set<Long> ids = new LinkedHashSet<>(enrollmentIds);
    Map<Long, Enrollment> found =
        enrollmentRepository.findAllBySessionIdAndIdInForUpdate(sessionId, ids).stream()
            .collect(Collectors.toMap(Enrollment::getId, Function.identity()));

    OffsetDateTime now = OffsetDateTime.now(clock);
    List<Long> completed = new ArrayList<>();
    List<Failure> failed = new ArrayList<>();
    for (Long id : ids) {
      Enrollment e = found.get(id);
      if (e == null) {
        failed.add(new Failure(id, null, null, REASON_NOT_IN_SESSION));
      } else if (e.isCompletable()) {
        e.complete(now);
        completed.add(id);
      } else {
        failed.add(new Failure(id, e.getUserId(), e.getUserName(), reasonOf(e.getStatus())));
      }
    }
    return new CompletionResultResponse(completed, failed);
  }

  private static String reasonOf(EnrollmentStatus status) {
    return switch (status) {
      case COMPLETED -> REASON_ALREADY_COMPLETED;
      case WAITING -> REASON_WAITING;
      case CANCELLED -> REASON_CANCELLED;
      case CONFIRMED -> throw new IllegalStateException("확정 신청은 수료 처리 대상이다");
    };
  }

  private SessionRosterResponse buildRoster(SessionSummary session) {
    List<RosterEntryResponse> confirmed =
        enrollmentRepository
            .findBySessionIdAndStatusInOrderByCreatedAtAscIdAsc(
                session.sessionId(), EnrollmentStatus.SEAT_TAKING)
            .stream()
            .map(e -> RosterEntryResponse.from(e, null))
            .toList();
    List<Enrollment> waitingRows =
        enrollmentRepository.findBySessionIdAndStatusInOrderByCreatedAtAscIdAsc(
            session.sessionId(), List.of(EnrollmentStatus.WAITING));
    List<RosterEntryResponse> waiting = new ArrayList<>(waitingRows.size());
    for (int i = 0; i < waitingRows.size(); i++) {
      waiting.add(RosterEntryResponse.from(waitingRows.get(i), i + 1));
    }
    return SessionRosterResponse.of(session, confirmed, waiting);
  }
}
