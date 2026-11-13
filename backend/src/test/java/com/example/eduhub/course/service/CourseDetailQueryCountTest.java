package com.example.eduhub.course.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.eduhub.course.api.dto.CourseDetailResponse;
import com.example.eduhub.course.repository.CourseRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * NFR-02: 과정 상세 조회의 SQL 실행 수를 정확히 검사한다 (N+1 방지). 통계는 이 테스트에서만 켠다.
 *
 * <p>FR-02 기간(SessionSeatCounter 구현 없음): 회차 유무와 관계없이 2회. FR-04에서 구현이 생기면 회차 있음 = 3회로 바꾼다.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@ActiveProfiles("test")
class CourseDetailQueryCountTest {

  @Autowired private CourseService courseService;
  @Autowired private CourseRepository courseRepository;
  @Autowired private EntityManagerFactory entityManagerFactory;

  private Statistics statistics;

  @BeforeEach
  void setUp() {
    statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
  }

  @Test
  void detail_withSessions_executesTwoStatements() {
    long courseId = idOf("클린 아키텍처");
    statistics.clear();

    CourseDetailResponse detail = courseService.getDetail(courseId);

    assertThat(detail.sessions()).hasSize(3);
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
  }

  @Test
  void detail_withoutSessions_executesTwoStatements() {
    long courseId = idOf("Spring Boot 기초");
    statistics.clear();

    CourseDetailResponse detail = courseService.getDetail(courseId);

    assertThat(detail.sessions()).isEmpty();
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
  }

  private long idOf(String title) {
    return courseRepository.findAll(CourseRepository.titleContainsIgnoreCase(title)).stream()
        .filter(course -> course.getTitle().equals(title))
        .findFirst()
        .orElseThrow()
        .getId();
  }
}
