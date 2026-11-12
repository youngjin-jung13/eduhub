package com.example.eduhub.course.api;

import com.example.eduhub.common.api.PageResponse;
import com.example.eduhub.course.api.dto.CourseResponse;
import com.example.eduhub.course.domain.CourseCategory;
import com.example.eduhub.course.service.CourseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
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

  @Operation(summary = "교육과정 목록 조회", description = "과정명·분류로 검색하고 페이지 단위로 조회한다. (FR-01)")
  @GetMapping
  public PageResponse<CourseResponse> list(
      @Parameter(description = "과정명 검색어 (부분 일치, 대소문자 무시)", example = "kotlin")
          @RequestParam(required = false)
          String keyword,
      @Parameter(description = "분류 (정확히 일치). 생략하면 전체", example = "DEVELOPMENT")
          @RequestParam(required = false)
          CourseCategory category,
      @Parameter(description = "페이지 번호 (0부터)", example = "0")
          @RequestParam(defaultValue = "0")
          @Min(0)
          int page,
      @Parameter(description = "페이지 크기 (1~100)", example = "10")
          @RequestParam(defaultValue = "10")
          @Min(1)
          @Max(100)
          int size) {
    var pageable = PageRequest.of(page, size, Sort.by("id"));
    return PageResponse.from(courseService.search(keyword, category, pageable));
  }
}
