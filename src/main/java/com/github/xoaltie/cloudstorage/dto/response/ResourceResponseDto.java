package com.github.xoaltie.cloudstorage.dto.response;

import com.github.xoaltie.cloudstorage.entity.ResourceType;

public record ResourceResponseDto(String path, String name, Long size, ResourceType type) {
    public ResourceResponseDto {
        if (type == ResourceType.DIRECTORY) {
            size = null;
        }
    }
}
