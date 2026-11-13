package com.example.eduhub.course.api.dto;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** 목록(CourseResponse)과 계약을 따로 진화시키기 위해 별도 레코드로 둔다. */
@Schema(description = "교육과정 상세")
public record CourseDetailResponse(
    @Schema(description = "과정 ID", example = "1") Long id,
    @Schema(description = "과정명", example = "클린 아키텍처") String title,
    @Schema(description = "분류 코드", example = "DEVELOPMENT") CourseCategory category,
    @Schema(description = "분류 이름", example = "개발") String categoryName,
    @Schema(description = "상태 코드", example = "OPEN") CourseStatus status,
    @Schema(description = "상태 이름", example = "운영중") String statusName,
    @Schema(description = "회차 목록 (시작 일시 순, 같으면 ID 순)") List<CourseSessionResponse> sessions) {

  public static CourseDetailResponse from(Course course, List<CourseSessionResponse> sessions) {
    return new CourseDetailResponse(
        course.getId(),
        course.getTitle(),
        course.getCategory(),
        course.getCategory().getLabel(),
        course.getStatus(),
        course.getStatus().getLabel(),
        List.copyOf(sessions));
  }
}
