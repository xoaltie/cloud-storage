package com.github.xoaltie.cloudstorage.dto.request;

import com.github.xoaltie.cloudstorage.validation.Path;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public record ResourceUploadRequestDto(
        @NotBlank
        @Path
        String path,
        List<MultipartFile> objects
) {
}
