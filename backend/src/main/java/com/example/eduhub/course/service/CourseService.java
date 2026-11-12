package com.example.eduhub.course.service;

import com.example.eduhub.course.api.dto.CourseResponse;
import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.repository.CourseRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
public class CourseService {

  private final CourseRepository courseRepository;

  public CourseService(CourseRepository courseRepository) {
    this.courseRepository = courseRepository;
  }

  /** FR-01: 과정명(부분, 대소문자 무시)과 분류(정확히 일치)로 검색한다. 조건이 비어 있으면 무시한다. */
  public Page<CourseResponse> search(String keyword, CourseCategory category, Pageable pageable) {
    List<Specification<Course>> conditions = new ArrayList<>();
    if (StringUtils.hasText(keyword)) {
      conditions.add(CourseRepository.titleContainsIgnoreCase(keyword.trim()));
    }
    if (category != null) {
      conditions.add(CourseRepository.categoryEquals(category));
    }
    return courseRepository
        .findAll(Specification.allOf(conditions), pageable)
        .map(CourseResponse::from);
  }
}
