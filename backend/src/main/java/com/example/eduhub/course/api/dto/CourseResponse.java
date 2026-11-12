package com.example.eduhub.course.api.dto;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "교육과정 목록 항목")
public record CourseResponse(
    @Schema(description = "과정 ID", example = "1") Long id,
    @Schema(description = "과정명", example = "클린 아키텍처") String title,
    @Schema(description = "분류 코드", example = "DEVELOPMENT") CourseCategory category,
    @Schema(description = "분류 이름", example = "개발") String categoryName,
    @Schema(description = "상태 코드", example = "OPEN") CourseStatus status,
    @Schema(description = "상태 이름", example = "운영중") String statusName) {

  public static CourseResponse from(Course course) {
    return new CourseResponse(
        course.getId(),
        course.getTitle(),
        course.getCategory(),
        course.getCategory().getLabel(),
        course.getStatus(),
        course.getStatus().getLabel());
  }
}
