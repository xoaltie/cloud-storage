package com.github.xoaltie.cloudstorage.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.github.xoaltie.cloudstorage.entity.ResourceType;

public record ResourceResponseDto(
        String path,
        String name,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        Long size,
        ResourceType type) {
    public ResourceResponseDto {
        if (type == ResourceType.DIRECTORY) {
            size = null;
        }
    }
}
