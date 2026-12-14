package com.github.xoaltie.cloudstorage.runner;

import com.github.xoaltie.cloudstorage.config.S3Properties;
import com.github.xoaltie.cloudstorage.repository.S3Repository;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class S3InitializerRunner implements ApplicationRunner {
    private final S3Repository s3Repository;
    private final S3Properties s3Properties;

    public S3InitializerRunner(S3Repository s3Repository, S3Properties s3Properties) {
        this.s3Repository = s3Repository;
        this.s3Properties = s3Properties;
    }

    @Override
    public void run(@NonNull ApplicationArguments args) {
        if (!s3Repository.bucketExists(s3Properties.buckets().userFiles())) {
            s3Repository.createBucket(s3Properties.buckets().userFiles());
        }
    }
}
