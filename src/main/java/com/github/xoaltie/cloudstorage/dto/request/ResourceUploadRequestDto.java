package com.github.xoaltie.cloudstorage.dto.request;

import com.github.xoaltie.cloudstorage.validation.annotation.Path;
import com.github.xoaltie.cloudstorage.validation.annotation.UploadFilePaths;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public record ResourceUploadRequestDto(
        @NotBlank
        @Path
        String path,
        @NotEmpty
        @UploadFilePaths
        List<MultipartFile> objects
) {
}
