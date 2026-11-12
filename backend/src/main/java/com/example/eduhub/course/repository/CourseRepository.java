package com.example.eduhub.course.repository;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CourseRepository
    extends JpaRepository<Course, Long>, JpaSpecificationExecutor<Course> {

  /** 과정명 부분 일치(대소문자 무시). */
  static Specification<Course> titleContainsIgnoreCase(String keyword) {
    String pattern = "%" + keyword.toLowerCase() + "%";
    return (root, query, cb) -> cb.like(cb.lower(root.get("title")), pattern);
  }

  /** 분류 정확히 일치. */
  static Specification<Course> categoryEquals(CourseCategory category) {
    return (root, query, cb) -> cb.equal(root.get("category"), category);
  }
}
