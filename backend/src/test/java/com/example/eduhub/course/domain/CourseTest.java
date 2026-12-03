package com.example.eduhub.course.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.eduhub.common.error.BusinessException;
import com.example.eduhub.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

class CourseTest {

  @Test
  void update_openCourse_changesTitleAndCategory() {
    Course course = new Course("이전 과정명", CourseCategory.DEVELOPMENT, CourseStatus.OPEN);

    course.update("새 과정명", CourseCategory.DATA);

    assertThat(course.getTitle()).isEqualTo("새 과정명");
    assertThat(course.getCategory()).isEqualTo(CourseCategory.DATA);
    assertThat(course.getStatus()).isEqualTo(CourseStatus.OPEN);
  }

  @Test
  void update_closedCourse_isRejectedAndUnchanged() {
    Course course = new Course("종료 과정", CourseCategory.DEVELOPMENT, CourseStatus.CLOSED);

    assertThatThrownBy(() -> course.update("새 과정명", CourseCategory.DATA))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(ErrorCode.COURSE_CLOSED);
    assertThat(course.getTitle()).isEqualTo("종료 과정");
    assertThat(course.getCategory()).isEqualTo(CourseCategory.DEVELOPMENT);
  }

  @Test
  void close_openCourse_becomesClosed() {
    Course course = new Course("과정", CourseCategory.DATA, CourseStatus.OPEN);

    assertThat(course.close()).isTrue();
    assertThat(course.getStatus()).isEqualTo(CourseStatus.CLOSED);
    assertThat(course.isClosed()).isTrue();
  }

  @Test
  void close_alreadyClosed_isIdempotent() {
    Course course = new Course("과정", CourseCategory.DATA, CourseStatus.CLOSED);

    assertThat(course.close()).isFalse();
    assertThat(course.getStatus()).isEqualTo(CourseStatus.CLOSED);
  }

  @Test
  void ensureOpen_closedCourse_throwsCourseClosed() {
    Course open = new Course("과정", CourseCategory.DATA, CourseStatus.OPEN);
    Course closed = new Course("과정", CourseCategory.DATA, CourseStatus.CLOSED);

    open.ensureOpen();
    assertThatThrownBy(closed::ensureOpen)
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(ErrorCode.COURSE_CLOSED);
  }
}
