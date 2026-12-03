package com.example.eduhub.course.api;

import com.example.eduhub.common.api.PageResponse;
import com.example.eduhub.course.api.dto.CourseDetailResponse;
import com.example.eduhub.course.api.dto.CourseResponse;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.domain.CourseStatus;
import com.example.eduhub.course.service.CourseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Course", description = "교육과정 조회")
@RestController
@RequestMapping("/api/v1/courses")
public class CourseController {

  private final CourseService courseService;

  public CourseController(CourseService courseService) {
    this.courseService = courseService;
  }

  @Operation(summary = "교육과정 목록 조회", description = "과정명·분류·상태로 검색하고 페이지 단위로 조회한다. (FR-01)")
  @GetMapping
  public PageResponse<CourseResponse> list(
      @Parameter(description = "과정명 검색어 (부분 일치, 대소문자 무시)", example = "kotlin")
          @RequestParam(required = false)
          String keyword,
      @Parameter(description = "분류 (정확히 일치). 생략하면 전체", example = "DEVELOPMENT")
          @RequestParam(required = false)
          CourseCategory category,
      @Parameter(description = "상태 (정확히 일치). 생략하면 전체", example = "OPEN")
          @RequestParam(required = false)
          CourseStatus status,
      @Parameter(description = "페이지 번호 (0부터)", example = "0")
          @RequestParam(defaultValue = "0")
          @Min(0)
          int page,
      @Parameter(description = "페이지 크기 (1~100)", example = "10")
          @RequestParam(defaultValue = "10")
          @Min(1)
          @Max(100)
          int size,
      @Parameter(
              description =
                  "관리자 목록용. true면 설정된 고정 과정을 먼저 정렬한다 (고정 과정(설정 순서) → 나머지 ID 오름차순)."
                      + " 검색·필터를 먼저 적용한다. 고정 과정명이 설정된 프로필(현재 local)에서만 효과가 있고,"
                      + " 설정이 없거나 false면 ID 오름차순",
              example = "false")
          @RequestParam(defaultValue = "false")
          boolean pinned) {
    var pageable = PageRequest.of(page, size, Sort.by("id"));
    return PageResponse.from(courseService.search(keyword, category, status, pinned, pageable));
  }

  @Operation(summary = "교육과정 상세 조회", description = "과정 정보와 회차(일정, 장소, 정원, 남은 자리)를 조회한다. (FR-02)")
  @ApiResponse(responseCode = "200", description = "조회 성공")
  @ApiResponse(
      responseCode = "400",
      description = "과정 ID가 숫자가 아니거나 0 이하 (code=VALIDATION_FAILED)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "과정이 없음 (code=COURSE_NOT_FOUND)",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @GetMapping("/{courseId}")
  public CourseDetailResponse detail(
      @Parameter(description = "과정 ID", example = "1") @PathVariable @Positive Long courseId) {
    return courseService.getDetail(courseId);
  }
}
