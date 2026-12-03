package com.example.eduhub.enrollment.repository;

import com.example.eduhub.enrollment.domain.Enrollment;
import com.example.eduhub.enrollment.domain.EnrollmentStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

  /** 회차의 신청을 상태로 걸러 신청 순(신청 시각, ID)으로 조회한다. 대기 순번도 이 순서다. */
  List<Enrollment> findBySessionIdAndStatusInOrderByCreatedAtAscIdAsc(
      Long sessionId, Collection<EnrollmentStatus> statuses);

  /** 회차별 상태별 신청 수. 결과 행: [sessionId(Long), count(Long)]. */
  @Query(
      "select e.sessionId, count(e) from Enrollment e"
          + " where e.sessionId in :sessionIds and e.status in :statuses group by e.sessionId")
  List<Object[]> countBySessionIdsAndStatuses(
      @Param("sessionIds") Collection<Long> sessionIds,
      @Param("statuses") Collection<EnrollmentStatus> statuses);

  /**
   * 회차의 신청 중 요청한 ID만 ID 오름차순으로 쓰기 락을 걸어 조회한다 (FR-08 수료 처리).
   *
   * <p>ID 순서로 잠가 두 관리자가 겹치는 목록을 동시에 처리해도 교착이 생기지 않게 한다. 다른 회차의 ID는 결과에 나오지 않는다.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from Enrollment e where e.sessionId = :sessionId and e.id in :ids order by e.id")
  List<Enrollment> findAllBySessionIdAndIdInForUpdate(
      @Param("sessionId") Long sessionId, @Param("ids") Collection<Long> ids);
}
