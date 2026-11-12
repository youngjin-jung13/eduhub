package com.example.eduhub.course.domain;

/** 교육과정 분류. */
public enum CourseCategory {
  DEVELOPMENT("개발"),
  LEADERSHIP("리더십"),
  DATA("데이터");

  private final String label;

  CourseCategory(String label) {
    this.label = label;
  }

  public String getLabel() {
    return label;
  }
}
