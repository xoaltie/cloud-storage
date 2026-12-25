package com.github.xoaltie.cloudstorage.controller;

import com.github.xoaltie.cloudstorage.dto.request.ResourceDeleteRequestDto;
import com.github.xoaltie.cloudstorage.dto.request.ResourceFindRequestDto;
import com.github.xoaltie.cloudstorage.dto.request.ResourceMoveRequestDto;
import com.github.xoaltie.cloudstorage.dto.request.ResourceSearchRequestDto;
import com.github.xoaltie.cloudstorage.dto.request.ResourceUploadRequestDto;
import com.github.xoaltie.cloudstorage.dto.response.ResourceResponseDto;
import com.github.xoaltie.cloudstorage.service.ResourceService;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/resource")
public class ResourceController {
    private final ResourceService resourceService;

    public ResourceController(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public ResourceResponseDto find(@Validated ResourceFindRequestDto dto) {
        return resourceService.find(1L, dto.path());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<ResourceResponseDto> upload(@Validated ResourceUploadRequestDto dto) {
        return resourceService.upload(1L, dto.path(), dto.objects());
    }

    @GetMapping("/search")
    @ResponseStatus(HttpStatus.OK)
    public List<ResourceResponseDto> search(@Validated ResourceSearchRequestDto dto) {
        return resourceService.search(1L, dto.query());
    }

    @PostMapping("/move")
    @ResponseStatus(HttpStatus.OK)
    public ResourceResponseDto move(@Validated ResourceMoveRequestDto dto) {
        return resourceService.move(1L, dto.from(), dto.to());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Validated ResourceDeleteRequestDto dto) {
        resourceService.delete(1L, dto.path());
    }
}
