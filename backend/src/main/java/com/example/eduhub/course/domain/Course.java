package com.example.eduhub.course.domain;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 교육과정. 스키마는 Flyway(V1__create_course.sql, V3__add_course_version.sql)가 관리한다.
 *
 * <p>상태 전이: (등록) → OPEN → CLOSED. 종료된 과정은 읽기 전용이고 재개하지 않는다 (FR-03 Q5 결정).
 */
@Entity
@Table(name = "course")
public class Course {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 200)
  private String title;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(nullable = false, length = 20)
  private CourseCategory category;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(nullable = false, length = 20)
  private CourseStatus status;

  /** FR-03 관리자 동시 수정 방지(낙관적 락). */
  @Version
  @Column(nullable = false)
  private Long version;

  protected Course() {}

  public Course(String title, CourseCategory category, CourseStatus status) {
    this.title = title;
    this.category = category;
    this.status = status;
  }

  /** 과정명·분류를 바꾼다. 종료된 과정은 수정할 수 없다. */
  public void update(String title, CourseCategory category) {
    ensureOpen();
    this.title = title;
    this.category = category;
  }

  /**
   * 과정을 종료한다. 이미 종료된 과정이면 아무것도 바꾸지 않는다 (멱등).
   *
   * @return 상태가 바뀌었으면 true
   */
  public boolean close() {
    if (isClosed()) {
      return false;
    }
    this.status = CourseStatus.CLOSED;
    return true;
  }

  /** 종료된 과정이면 COURSE_CLOSED. 수정·회차 추가 전에 쓴다. */
  public void ensureOpen() {
    if (isClosed()) {
      throw new BusinessException(ErrorCode.COURSE_CLOSED);
    }
  }

  public boolean isClosed() {
    return status == CourseStatus.CLOSED;
  }

  public Long getId() {
    return id;
  }

  public String getTitle() {
    return title;
  }

  public CourseCategory getCategory() {
    return category;
  }

  public CourseStatus getStatus() {
    return status;
  }

  public Long getVersion() {
    return version;
  }
}
