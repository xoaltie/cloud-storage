package com.github.xoaltie.cloudstorage.dto.response;

import org.springframework.core.io.Resource;

public record ResourceDownloadResponseDto(
        String filename,
        Resource resource
) {
}
