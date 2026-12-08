package com.github.xoaltie.cloudstorage.dto.request;

import com.github.xoaltie.cloudstorage.validation.Path;
import jakarta.validation.constraints.NotBlank;

public record ResourceMoveRequestDto(
        @NotBlank
        @Path
        String from,
        @NotBlank
        @Path
        String to
) {
}
