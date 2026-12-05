package com.github.xoaltie.cloudstorage.controller;

import com.github.xoaltie.cloudstorage.dto.request.DirectoryCreateRequestDto;
import com.github.xoaltie.cloudstorage.dto.request.DirectoryFindRequestDto;
import com.github.xoaltie.cloudstorage.dto.response.ResourceResponseDto;
import com.github.xoaltie.cloudstorage.service.ResourceService;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/directory")
public class DirectoryController {
    private final ResourceService resourceService;

    public DirectoryController(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<ResourceResponseDto> findDirectContents(@Validated DirectoryFindRequestDto dto) {
        return resourceService.findDirectoryDirectContents(1L, dto.path());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResourceResponseDto create(@Validated DirectoryCreateRequestDto dto) {
        return resourceService.createDirectory(1L, dto.path());
    }
}
