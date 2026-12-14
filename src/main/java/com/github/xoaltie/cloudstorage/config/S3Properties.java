package com.github.xoaltie.cloudstorage.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "s3")
@Validated
public record S3Properties(
        @NotBlank
        String endpoint,
        @Valid
        @NotNull
        Credentials credentials,
        @Valid
        @NotNull
        Buckets buckets
) {
    public record Credentials(
            @NotBlank
            String accessKey,
            @NotBlank
            String secretKey
    ) {
    }

    public record Buckets(
            @NotBlank
            String userFiles
    ) {
    }
}
