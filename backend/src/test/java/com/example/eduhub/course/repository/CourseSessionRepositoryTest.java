package com.example.eduhub.course.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseSession;
import com.example.eduhub.course.domain.CourseSessionStatus;
import com.example.eduhub.course.domain.CourseStatus;
import jakarta.persistence.PersistenceException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

/**
 * 테스트마다 자기 과정·회차를 만들어 쓰고 @DataJpaTest 트랜잭션으로 롤백한다 (시드 데이터를 바꾸지 않음).
 *
 * <p>ddl-auto: validate는 NOT NULL·CHECK·FK를 보지 않으므로 제약은 이 테스트로만 확인된다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class CourseSessionRepositoryTest {

  private static final OffsetDateTime BASE = OffsetDateTime.parse("2099-03-02T09:00:00+09:00");

  @Autowired private CourseRepository courseRepository;
  @Autowired private CourseSessionRepository courseSessionRepository;
  @Autowired private TestEntityManager entityManager;

  private Course course;

  @BeforeEach
  void setUp() {
    course =
        courseRepository.save(new Course("회차 저장소 테스트 과정", CourseCategory.DATA, CourseStatus.OPEN));
  }

  @Test
  void findByCourseId_ordersByStartsAtThenId() {
    CourseSession later = save(BASE.plusDays(7), 20);
    CourseSession sameStartFirst = save(BASE, 10);
    CourseSession sameStartSecond = save(BASE, 15);
    CourseSession earliest = save(BASE.minusYears(79), 5);

    List<CourseSession> result =
        courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(course.getId());

    assertThat(result)
        .extracting(CourseSession::getId)
        .containsExactly(
            earliest.getId(), sameStartFirst.getId(), sameStartSecond.getId(), later.getId());
  }

  @Test
  void save_persistsAllColumnsAndInitialVersion() {
    CourseSession saved = save(BASE, 20);
    entityManager.flush();
    entityManager.clear();

    CourseSession found =
        courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(course.getId()).get(0);

    assertThat(found).isNotSameAs(saved);
    assertThat(found.getId()).isEqualTo(saved.getId());
    assertThat(found.getStartsAt().toInstant()).isEqualTo(BASE.toInstant());
    // default_storage=NORMALIZE_UTC: H2도 PostgreSQL처럼 UTC로 읽힌다. +09:00 응답은 DTO 변환만이 보장한다.
    assertThat(found.getStartsAt().getOffset()).isEqualTo(ZoneOffset.UTC);
    assertThat(found.getEndsAt().toInstant()).isEqualTo(BASE.plusHours(9).toInstant());
    assertThat(found.getLocation()).isEqualTo("본사 3층 대회의실");
    assertThat(found.getCapacity()).isEqualTo(20);
    assertThat(found.getStatus()).isEqualTo(CourseSessionStatus.OPEN);
    assertThat(found.getVersion()).isZero();
  }

  @Test
  void findByCourseId_otherCourseHasNoSessions() {
    save(BASE, 20);
    Course other =
        courseRepository.save(new Course("회차 없는 테스트 과정", CourseCategory.DATA, CourseStatus.OPEN));

    assertThat(courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(other.getId()))
        .isEmpty();
  }

  @Test
  void insertWithoutVersion_usesDatabaseDefaultZero() {
    insertNative("OPEN");
    entityManager.clear();

    List<CourseSession> found =
        courseSessionRepository.findByCourseIdOrderByStartsAtAscIdAsc(course.getId());

    assertThat(found).hasSize(1);
    assertThat(found.get(0).getVersion()).isZero();
    assertThat(found.get(0).getStatus()).isEqualTo(CourseSessionStatus.OPEN);
  }

  @Test
  void invalidStatus_violatesCheck() {
    assertThatThrownBy(() -> insertNative("PENDING"))
        .isInstanceOf(PersistenceException.class)
        .satisfies(
            ex ->
                assertThat(NestedExceptionUtils.getMostSpecificCause(ex).getMessage())
                    .containsIgnoringCase("ck_course_session_status"));
  }

  @Test
  void capacityZero_violatesCheck() {
    assertViolation(
        new CourseSession(course, BASE, BASE.plusHours(1), "본사", 0, CourseSessionStatus.OPEN));
  }

  @Test
  void endsAtNotAfterStartsAt_violatesCheck() {
    assertViolation(new CourseSession(course, BASE, BASE, "본사", 10, CourseSessionStatus.OPEN));
  }

  @Test
  void blankLocation_violatesCheck() {
    assertViolation(
        new CourseSession(course, BASE, BASE.plusHours(1), "   ", 10, CourseSessionStatus.OPEN));
  }

  // ---- FR-03 락 조회·version ----

  @Test
  void findByIdForUpdate_returnsOnlyThatSession() {
    CourseSession target = save(BASE, 20);
    save(BASE.plusDays(1), 10);
    entityManager.clear();

    assertThat(courseSessionRepository.findByIdForUpdate(target.getId()))
        .get()
        .extracting(CourseSession::getId)
        .isEqualTo(target.getId());
    assertThat(courseSessionRepository.findByIdForUpdate(999_999L)).isEmpty();
  }

  /** 과정 종료의 락 순서: 시작 일시가 아니라 ID 오름차순. 다른 과정의 회차는 포함하지 않는다. */
  @Test
  void findAllByCourseIdOrderByIdForUpdate_ordersById() {
    CourseSession first = save(BASE.plusDays(7), 20);
    CourseSession second = save(BASE, 10);
    CourseSession third = save(BASE.minusYears(79), 5);
    Course other =
        courseRepository.save(new Course("다른 테스트 과정", CourseCategory.DATA, CourseStatus.OPEN));
    courseSessionRepository.saveAndFlush(
        new CourseSession(other, BASE, BASE.plusHours(1), "본사", 10, CourseSessionStatus.OPEN));
    entityManager.clear();

    List<CourseSession> locked =
        courseSessionRepository.findAllByCourseIdOrderByIdForUpdate(course.getId());

    assertThat(locked)
        .extracting(CourseSession::getId)
        .containsExactly(first.getId(), second.getId(), third.getId());
  }

  @Test
  void update_incrementsSessionVersion() {
    CourseSession saved = save(BASE, 20);
    assertThat(saved.getVersion()).isZero();

    saved.update(BASE, BASE.plusHours(9), "온라인", 30, 0, BASE.minusDays(1));
    courseSessionRepository.flush();
    assertThat(saved.getVersion()).isEqualTo(1L);

    saved.close();
    courseSessionRepository.flush();
    assertThat(saved.getVersion()).isEqualTo(2L);
  }

  /** DB에서 UTC로 읽힌 값과 같은 순간을 +09:00으로 보내도 변경으로 보지 않는다. */
  @Test
  void updateWithSameInstant_keepsSessionVersion() {
    CourseSession saved = save(BASE, 20);
    entityManager.clear();
    CourseSession loaded = courseSessionRepository.findByIdForUpdate(saved.getId()).orElseThrow();

    loaded.update(BASE, BASE.plusHours(9), "본사 3층 대회의실", 20, 0, BASE.minusDays(1));
    courseSessionRepository.flush();

    assertThat(loaded.getVersion()).isZero();
  }

  private void assertViolation(CourseSession session) {
    assertThatThrownBy(() -> courseSessionRepository.saveAndFlush(session))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  /** version 컬럼을 빼고 삽입한다 (시드와 같은 방식, DB 기본값 사용). */
  private void insertNative(String status) {
    entityManager
        .getEntityManager()
        .createNativeQuery(
            "insert into course_session (course_id, starts_at, ends_at, location, capacity, status)"
                + " values (:courseId, timestamp with time zone '2099-03-02 09:00:00+09:00',"
                + " timestamp with time zone '2099-03-02 18:00:00+09:00', '본사', 10, :status)")
        .setParameter("courseId", course.getId())
        .setParameter("status", status)
        .executeUpdate();
  }

  private CourseSession save(OffsetDateTime startsAt, int capacity) {
    return courseSessionRepository.saveAndFlush(
        new CourseSession(
            course,
            startsAt,
            startsAt.plusHours(9),
            "본사 3층 대회의실",
            capacity,
            CourseSessionStatus.OPEN));
  }
}
