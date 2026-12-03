package com.example.eduhub.course.domain;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 교육과정 회차. 스키마는 Flyway(V2__create_course_session.sql)가 관리한다.
 *
 * <p>과정 연관은 LAZY로 둔다 (NFR-02). Course 쪽에는 회차 컬렉션을 두지 않고 Repository로 따로 조회한다.
 *
 * <p>상태 전이: (등록) → OPEN → CLOSED. 종료된 회차는 읽기 전용이고 재개하지 않는다 (FR-03 Q5 결정). 일시 비교의 "지금"은 호출하는 서비스가
 * 주입된 Clock으로 구해 넘긴다.
 */
@Entity
@Table(name = "course_session")
public class CourseSession {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "course_id", nullable = false)
  private Course course;

  @Column(name = "starts_at", nullable = false)
  private OffsetDateTime startsAt;

  @Column(name = "ends_at", nullable = false)
  private OffsetDateTime endsAt;

  @Column(nullable = false, length = 200)
  private String location;

  @Column(nullable = false)
  private int capacity;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(nullable = false, length = 20)
  private CourseSessionStatus status;

  /** FR-03 관리자 동시 수정 방지(낙관적 락). */
  @Version
  @Column(nullable = false)
  private Long version;

  protected CourseSession() {}

  public CourseSession(
      Course course,
      OffsetDateTime startsAt,
      OffsetDateTime endsAt,
      String location,
      int capacity,
      CourseSessionStatus status) {
    this.course = course;
    this.startsAt = startsAt;
    this.endsAt = endsAt;
    this.location = location;
    this.capacity = capacity;
    this.status = status;
  }

  /**
   * 회차를 등록한다 (FR-03). 상태는 OPEN.
   *
   * <p>검사 순서: 종료된 과정(409 COURSE_CLOSED) → 종료 일시 &gt; 시작 일시(400) → 시작 일시가 현재 이하(400
   * SESSION_START_IN_PAST) → 정원 &gt; 0(400).
   */
  public static CourseSession create(
      Course course,
      OffsetDateTime startsAt,
      OffsetDateTime endsAt,
      String location,
      int capacity,
      OffsetDateTime now) {
    course.ensureOpen();
    validateSchedule(startsAt, endsAt, now);
    validateCapacity(capacity);
    return new CourseSession(
        course, startsAt, endsAt, location, capacity, CourseSessionStatus.OPEN);
  }

  /**
   * 일정·장소·정원을 바꾼다 (FR-03 PUT 전체 수정).
   *
   * <p>검사 순서: 종료된 회차(409 SESSION_CLOSED) → 이미 시작한 회차(저장된 시작 일시 ≤ 현재, 409 SESSION_ALREADY_STARTED) →
   * 새 일정(400) → 정원 &gt; 0(400) → 확정 인원보다 작게 줄이기(409 CAPACITY_BELOW_CONFIRMED).
   *
   * @param confirmedCount 이 회차의 확정 인원. 회차 행 락을 잡은 뒤 센 값이어야 한다.
   */
  public void update(
      OffsetDateTime startsAt,
      OffsetDateTime endsAt,
      String location,
      int capacity,
      int confirmedCount,
      OffsetDateTime now) {
    if (isClosed()) {
      throw new BusinessException(ErrorCode.SESSION_CLOSED);
    }
    if (!this.startsAt.isAfter(now)) {
      throw new BusinessException(ErrorCode.SESSION_ALREADY_STARTED);
    }
    validateSchedule(startsAt, endsAt, now);
    validateCapacity(capacity);
    if (capacity < this.capacity && capacity < confirmedCount) {
      throw new BusinessException(ErrorCode.CAPACITY_BELOW_CONFIRMED);
    }
    // 같은 시각이면 오프셋이 달라도(DB는 UTC, 요청은 +09:00) 바꾸지 않는다. 불필요한 version 증가를 막는다.
    if (!this.startsAt.isEqual(startsAt)) {
      this.startsAt = startsAt;
    }
    if (!this.endsAt.isEqual(endsAt)) {
      this.endsAt = endsAt;
    }
    this.location = location;
    this.capacity = capacity;
  }

  /**
   * 회차를 종료한다. 이미 시작한 회차도 종료할 수 있다. 이미 종료된 회차면 아무것도 바꾸지 않는다 (멱등).
   *
   * @return 상태가 바뀌었으면 true
   */
  public boolean close() {
    if (isClosed()) {
      return false;
    }
    this.status = CourseSessionStatus.CLOSED;
    return true;
  }

  public boolean isClosed() {
    return status == CourseSessionStatus.CLOSED;
  }

  private static void validateSchedule(
      OffsetDateTime startsAt, OffsetDateTime endsAt, OffsetDateTime now) {
    if (!endsAt.isAfter(startsAt)) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "종료 일시는 시작 일시보다 뒤여야 합니다.");
    }
    // 시작 일시가 현재 이하이면 "미래가 아님" (저장된 값이 현재 이하이면 이미 시작한 것으로 보는 규칙과 같은 경계).
    if (!startsAt.isAfter(now)) {
      throw new BusinessException(ErrorCode.SESSION_START_IN_PAST);
    }
  }

  private static void validateCapacity(int capacity) {
    if (capacity <= 0) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "정원은 1 이상이어야 합니다.");
    }
  }

  public Long getId() {
    return id;
  }

  public Course getCourse() {
    return course;
  }

  public OffsetDateTime getStartsAt() {
    return startsAt;
  }

  public OffsetDateTime getEndsAt() {
    return endsAt;
  }

  public String getLocation() {
    return location;
  }

  public int getCapacity() {
    return capacity;
  }

  public CourseSessionStatus getStatus() {
    return status;
  }

  public Long getVersion() {
    return version;
  }
}
