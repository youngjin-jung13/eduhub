package com.example.eduhub.course.domain;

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
