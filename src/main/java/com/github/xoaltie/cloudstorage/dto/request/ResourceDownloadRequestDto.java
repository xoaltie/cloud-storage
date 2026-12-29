package com.github.xoaltie.cloudstorage.dto.request;

import com.github.xoaltie.cloudstorage.validation.annotation.Path;
import jakarta.validation.constraints.NotBlank;

public record ResourceDownloadRequestDto(
        @NotBlank
        @Path
        String path
) {
}
