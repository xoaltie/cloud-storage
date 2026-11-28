package com.github.xoaltie.cloudstorage.mapper;

import com.github.xoaltie.cloudstorage.dto.response.ResourceResponseDto;
import com.github.xoaltie.cloudstorage.entity.Resource;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;
import java.util.Map;

@Mapper(componentModel = "spring")
public interface ResourceMapper {
    List<ResourceResponseDto> toDtoList(List<Resource> resources, @Context Map<Long, String> pathsByParentId);

    @Mapping(source = ".", target = "path", qualifiedByName = "resolveFromMap")
    ResourceResponseDto toDto(Resource resource, @Context Map<Long, String> pathsByParentId);

    @Named("resolveFromMap")
    default String resolveFromMap(Resource resource, @Context Map<Long, String> pathsByParentId) {
        if (resource.getParent() == null) {
            return "/";
        }
        return pathsByParentId.get(resource.getParent().getId());
    }
}
