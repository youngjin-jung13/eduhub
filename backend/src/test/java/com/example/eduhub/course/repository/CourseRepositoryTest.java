package com.example.eduhub.course.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;

/** FR-03: course.version(V3), 락 조회, 낙관적 락. 테스트 트랜잭션으로 롤백한다 (시드를 바꾸지 않음). */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class CourseRepositoryTest {

  @Autowired private CourseRepository courseRepository;
  @Autowired private TestEntityManager entityManager;

  /** V3의 DEFAULT 0이 V3 이전에 들어간 시드 행(V1_1)에 채워졌는지. */
  @Test
  void seedCoursesHaveDefaultVersionZero() {
    List<Course> all = courseRepository.findAll();

    assertThat(all).hasSize(17);
    assertThat(all).extracting(Course::getVersion).containsOnly(0L);
  }

  @Test
  void findByIdForUpdate_returnsCourse() {
    Course saved = saveCourse();
    entityManager.clear();

    assertThat(courseRepository.findByIdForUpdate(saved.getId()))
        .get()
        .extracting(Course::getTitle)
        .isEqualTo("저장소 테스트 과정");
    assertThat(courseRepository.findByIdForUpdate(999_999L)).isEmpty();
  }

  @Test
  void update_incrementsVersion() {
    Course saved = saveCourse();
    assertThat(saved.getVersion()).isZero();

    saved.update("바뀐 과정명", CourseCategory.LEADERSHIP);
    courseRepository.flush();
    assertThat(saved.getVersion()).isEqualTo(1L);

    saved.close();
    courseRepository.flush();
    assertThat(saved.getVersion()).isEqualTo(2L);
  }

  @Test
  void unchangedUpdate_keepsVersion() {
    Course saved = saveCourse();

    saved.update(saved.getTitle(), saved.getCategory());
    courseRepository.flush();

    assertThat(saved.getVersion()).isZero();
  }

  /** 다른 트랜잭션이 먼저 커밋해 DB의 version이 올라간 상황: JPA 버전 검사가 잡는다 (GlobalExceptionHandler → 409). */
  @Test
  void staleEntity_flushFailsWithOptimisticLockException() {
    Course saved = saveCourse();
    entityManager
        .getEntityManager()
        .createNativeQuery("update course set version = version + 1 where id = :id")
        .setParameter("id", saved.getId())
        .executeUpdate();

    saved.update("늦은 수정", CourseCategory.DATA);

    assertThatThrownBy(() -> courseRepository.flush())
        .isInstanceOf(ObjectOptimisticLockingFailureException.class);
  }

  private Course saveCourse() {
    return courseRepository.saveAndFlush(
        new Course("저장소 테스트 과정", CourseCategory.DATA, CourseStatus.OPEN));
  }
}
