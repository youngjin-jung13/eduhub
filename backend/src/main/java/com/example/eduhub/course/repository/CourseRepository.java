package com.example.eduhub.course.repository;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface CourseRepository
    extends JpaRepository<Course, Long>, JpaSpecificationExecutor<Course> {

  /**
   * 비관적 락 대기 상한(ms) 힌트. 실제 대기 상한은 이 힌트가 아니라 DB 설정이 정한다:
   *
   * <ul>
   *   <li>Hibernate 6.6 PostgreSQLDialect는 이 힌트의 0(NOWAIT)·-2(SKIP LOCKED)만 SQL에 반영하고 양수 값은 무시한다.
   *       그래서 dev(PostgreSQL)는 application-dev.yml의 {@code connection-init-sql: SET lock_timeout =
   *       '3s'}로 연결 단위 상한을 건다. 초과하면 SQLSTATE 55P03 → Spring의
   *       CannotAcquireLockException(PessimisticLockingFailureException) → GlobalExceptionHandler가
   *       409 LOCK_TIMEOUT으로 응답한다.
   *   <li>H2(test·local)는 자체 LOCK_TIMEOUT 설정(기본 수 초)을 따른다.
   *   <li>PostgreSQL에서의 실제 동작 확인은 FR-04 테스트 DB 전략에서 한다 (미검증).
   * </ul>
   *
   * <p>힌트는 다른 방언에서 반영될 수 있고 해가 없어 그대로 둔다.
   */
  String LOCK_TIMEOUT_MILLIS = "3000";

  /** 과정명 부분 일치(대소문자 무시). */
  static Specification<Course> titleContainsIgnoreCase(String keyword) {
    String pattern = "%" + keyword.toLowerCase() + "%";
    return (root, query, cb) -> cb.like(cb.lower(root.get("title")), pattern);
  }

  /** 분류 정확히 일치. */
  static Specification<Course> categoryEquals(CourseCategory category) {
    return (root, query, cb) -> cb.equal(root.get("category"), category);
  }

  /** 상태 정확히 일치. */
  static Specification<Course> statusEquals(CourseStatus status) {
    return (root, query, cb) -> cb.equal(root.get("status"), status);
  }

  /**
   * 고정 과정을 먼저 정렬하는 조건 (FR-03 결정 "관리자 목록 상단 고정"). 필터는 걸지 않고 ORDER BY만 설정한다.
   *
   * <p>순서: 과정명이 {@code pinnedTitles}의 i번째와 같으면 순위 i, 아니면 {@code pinnedTitles.size()} → 같은 순위 안에서는
   * ID 오름차순. DB 쿼리에서 정렬하므로 페이지 경계·전체 건수가 정렬과 일치한다. 과정명은 바인딩 파라미터로 비교한다.
   *
   * <p>호출 측은 정렬 없는 {@code Pageable}을 함께 넘겨야 한다 (정렬이 있으면 Spring Data가 이 ORDER BY를 덮어쓴다). Spring
   * Data는 같은 조건을 count 쿼리에도 쓰므로, 결과 타입이 Long인 count 쿼리에는 ORDER BY를 걸지 않는다.
   */
  static Specification<Course> orderByPinnedTitlesThenId(List<String> pinnedTitles) {
    List<String> titles = List.copyOf(pinnedTitles);
    return (root, query, cb) -> {
      Class<?> resultType = query.getResultType();
      if (resultType == Long.class || resultType == long.class) {
        return null;
      }
      Expression<String> title = root.get("title");
      CriteriaBuilder.Case<Integer> rank = cb.<Integer>selectCase();
      for (int i = 0; i < titles.size(); i++) {
        rank = rank.when(cb.equal(title, titles.get(i)), cb.literal(i));
      }
      query.orderBy(cb.asc(rank.otherwise(cb.literal(titles.size()))), cb.asc(root.get("id")));
      return null;
    };
  }

  /** 상태만 읽는다 (엔티티를 1차 캐시에 올리지 않음, 락 없음). 회차 행 락을 잡은 뒤 과정 상태를 확인할 때 쓴다 (FR-03 §6.2, FR-04 §6.2). */
  @Query("select c.status from Course c where c.id = :id")
  Optional<CourseStatus> findStatusById(@Param("id") Long id);

  /**
   * 과정 행을 쓰기 락으로 조회한다 (FR-03 수정·종료·회차 추가).
   *
   * <p>락 순서 규칙: 과정 → 회차(ID 오름차순). 회차 락을 잡은 뒤에 이 메서드를 호출하지 않는다.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MILLIS))
  @Query("select c from Course c where c.id = :id")
  Optional<Course> findByIdForUpdate(@Param("id") Long id);
}
