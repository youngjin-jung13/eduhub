package com.example.eduhub.course.repository;

import com.example.eduhub.course.domain.CourseSession;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface CourseSessionRepository extends JpaRepository<CourseSession, Long> {

  /** 과정의 회차를 시작 일시 오름차순, 같으면 ID 오름차순으로 조회한다 (FR-02 R3). */
  List<CourseSession> findByCourseIdOrderByStartsAtAscIdAsc(Long courseId);

  /**
   * 회차 행 하나만 쓰기 락으로 조회한다 (FR-03 회차 수정·종료, FR-04 신청이 공유).
   *
   * <p>과정과 조인하지 않는다 (join fetch 금지). 조인하면 PostgreSQL에서 과정 행까지 잠길 수 있어 락 순서(과정 → 회차)가 흐려진다 (FR-03
   * §6.2, FR-04 §6.2). 과정 상태가 필요하면 락을 얻은 뒤 별도 쿼리(CourseRepository.findStatusById)로 읽는다.
   *
   * <p>락 대기 상한은 힌트가 아니라 DB 설정이 정한다 ({@link CourseRepository#LOCK_TIMEOUT_MILLIS} 참고).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(
      @QueryHint(
          name = "jakarta.persistence.lock.timeout",
          value = CourseRepository.LOCK_TIMEOUT_MILLIS))
  @Query("select s from CourseSession s where s.id = :id")
  Optional<CourseSession> findByIdForUpdate(@Param("id") Long id);

  /**
   * 과정의 회차 전부를 ID 오름차순으로 쓰기 락을 걸어 조회한다 (FR-03 과정 종료). 과정 행 락을 먼저 잡은 뒤 호출한다.
   *
   * <p>{@code s.course.id}는 외래 키 컬럼으로 바로 비교되어 과정 테이블과 조인하지 않는다.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(
      @QueryHint(
          name = "jakarta.persistence.lock.timeout",
          value = CourseRepository.LOCK_TIMEOUT_MILLIS))
  @Query("select s from CourseSession s where s.course.id = :courseId order by s.id")
  List<CourseSession> findAllByCourseIdOrderByIdForUpdate(@Param("courseId") Long courseId);
}
