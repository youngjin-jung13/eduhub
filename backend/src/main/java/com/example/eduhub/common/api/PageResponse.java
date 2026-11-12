package com.example.eduhub.common.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

/** 페이지 응답. Spring Data의 Page를 그대로 직렬화하지 않고 필요한 필드만 노출한다. */
@Schema(description = "페이지 응답")
public record PageResponse<T>(
    @Schema(description = "현재 페이지 항목") List<T> content,
    @Schema(description = "현재 페이지 번호 (0부터)", example = "0") int page,
    @Schema(description = "페이지 크기", example = "10") int size,
    @Schema(description = "전체 항목 수", example = "17") long totalElements,
    @Schema(description = "전체 페이지 수", example = "2") int totalPages) {

  public static <T> PageResponse<T> from(Page<T> page) {
    return new PageResponse<>(
        page.getContent(),
        page.getNumber(),
        page.getSize(),
        page.getTotalElements(),
        page.getTotalPages());
  }
}
