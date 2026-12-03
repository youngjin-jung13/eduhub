package com.example.eduhub.enrollment.service;

import com.example.eduhub.course.service.SessionSeatCounter;
import com.example.eduhub.enrollment.domain.EnrollmentStatus;
import com.example.eduhub.enrollment.repository.EnrollmentRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * course의 포트 {@link SessionSeatCounter} 구현. 확정·수료를 자리를 차지한 인원으로 센다 (대기·취소는 제외).
 *
 * <p>한 번의 group by 쿼리로 센다 (N+1 없음, NFR-02).
 */
@Component
@Transactional(readOnly = true)
public class EnrollmentSeatCounter implements SessionSeatCounter {

  private final EnrollmentRepository enrollmentRepository;

  public EnrollmentSeatCounter(EnrollmentRepository enrollmentRepository) {
    this.enrollmentRepository = enrollmentRepository;
  }

  @Override
  public Map<Long, Integer> countConfirmed(Collection<Long> sessionIds) {
    Map<Long, Integer> result = new HashMap<>();
    for (Object[] row :
        enrollmentRepository.countBySessionIdsAndStatuses(
            sessionIds, EnrollmentStatus.SEAT_TAKING)) {
      result.put((Long) row[0], ((Long) row[1]).intValue());
    }
    return result;
  }
}
