package com.example.eduhub.course.api.dto;

import com.example.eduhub.course.domain.Course;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** FR-02 상세와 같은 구조에 version을 더한 관리자용 상세. */
@Schema(description = "관리자용 과정 상세 (version, 회차 포함)")
public record AdminCourseDetailResponse(
    @Schema(description = "과정 ID", example = "1") Long id,
    @Schema(description = "과정명", example = "클린 아키텍처") String title,
    @Schema(description = "분류 코드", example = "DEVELOPMENT") CourseCategory category,
    @Schema(description = "분류 이름", example = "개발") String categoryName,
    @Schema(description = "상태 코드", example = "OPEN") CourseStatus status,
    @Schema(description = "상태 이름", example = "운영중") String statusName,
    @Schema(description = "version (수정·종료 요청에 그대로 보낸다)", example = "0") long version,
    @Schema(description = "회차 목록 (시작 일시 순, 같으면 ID 순)") List<AdminCourseSessionResponse> sessions) {

  public static AdminCourseDetailResponse from(
      Course course, List<AdminCourseSessionResponse> sessions) {
    return new AdminCourseDetailResponse(
        course.getId(),
        course.getTitle(),
        course.getCategory(),
        course.getCategory().getLabel(),
        course.getStatus(),
        course.getStatus().getLabel(),
        course.getVersion(),
        List.copyOf(sessions));
  }
}
