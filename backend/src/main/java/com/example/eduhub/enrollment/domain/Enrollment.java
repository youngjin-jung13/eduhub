package com.example.eduhub.enrollment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 수강 신청. 스키마는 Flyway(V4__create_enrollment.sql)가 관리한다.
 *
 * <p>회차는 연관 매핑 대신 ID 값으로 갖는다 (FR-04 설계 §2.2: course 엔티티를 직접 로딩하지 않아 도메인 경계와 N+1을 함께 막는다).
 *
 * <p>FR-08 수료 처리: 확정(CONFIRMED)만 수료(COMPLETED)로 바뀐다. 대기·취소·이미 수료는 서비스가 사유를 돌려준다 (D-06).
 */
@Entity
@Table(name = "enrollment")
public class Enrollment {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "session_id", nullable = false)
  private Long sessionId;

  @Column(name = "user_id", nullable = false, length = 50)
  private String userId;

  @Column(name = "user_name", nullable = false, length = 50)
  private String userName;

  @Column(length = 100)
  private String department;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(nullable = false, length = 20)
  private EnrollmentStatus status;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;

  @Version
  @Column(nullable = false)
  private Long version;

  protected Enrollment() {}

  public Enrollment(
      Long sessionId,
      String userId,
      String userName,
      String department,
      EnrollmentStatus status,
      OffsetDateTime now) {
    this.sessionId = sessionId;
    this.userId = userId;
    this.userName = userName;
    this.department = department;
    this.status = status;
    this.createdAt = now;
    this.updatedAt = now;
  }

  /** 확정(CONFIRMED)만 수료로 바꿀 수 있다 (D-06). */
  public boolean isCompletable() {
    return status == EnrollmentStatus.CONFIRMED;
  }

  /**
   * 수료 처리 (FR-08, D-03·D-06). 확정 상태가 아니면 호출하지 않는다 — 서비스가 {@link #isCompletable()}로 먼저 거르고 사유를 돌려준다.
   */
  public void complete(OffsetDateTime now) {
    if (!isCompletable()) {
      throw new IllegalStateException("확정 상태가 아닌 신청은 수료 처리할 수 없습니다: " + status);
    }
    this.status = EnrollmentStatus.COMPLETED;
    this.updatedAt = now;
  }

  public Long getId() {
    return id;
  }

  public Long getSessionId() {
    return sessionId;
  }

  public String getUserId() {
    return userId;
  }

  public String getUserName() {
    return userName;
  }

  public String getDepartment() {
    return department;
  }

  public EnrollmentStatus getStatus() {
    return status;
  }

  public OffsetDateTime getCreatedAt() {
    return createdAt;
  }

  public OffsetDateTime getUpdatedAt() {
    return updatedAt;
  }

  public Long getVersion() {
    return version;
  }
}
