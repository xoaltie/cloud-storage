package com.github.xoaltie.cloudstorage.dto.request;

import com.github.xoaltie.cloudstorage.validation.annotation.PathSegment;
import jakarta.validation.constraints.NotBlank;

public record ResourceSearchRequestDto(
        @NotBlank
        @PathSegment
        String query
) {
}
