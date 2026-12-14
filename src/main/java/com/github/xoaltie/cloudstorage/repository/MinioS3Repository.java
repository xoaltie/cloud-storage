package com.github.xoaltie.cloudstorage.repository;

import com.github.xoaltie.cloudstorage.exception.S3Exception;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.errors.MinioException;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class MinioS3Repository implements S3Repository {
    private final MinioClient minioClient;

    public MinioS3Repository(MinioClient minioClient) {
        this.minioClient = minioClient;
    }

    @Override
    public void createBucket(String bucketName) {
        Objects.requireNonNull(bucketName, "Bucket name must not be null");

        try {
            minioClient.makeBucket(
                    MakeBucketArgs
                            .builder()
                            .bucket(bucketName)
                            .build()
            );
        } catch (MinioException | IllegalStateException e) {
            throw new S3Exception("Failed to create bucket '%s'".formatted(bucketName), e);
        }
    }

    @Override
    public boolean bucketExists(String bucketName) {
        Objects.requireNonNull(bucketName, "Bucket name must not be null");

        try {
            return minioClient.bucketExists(
                    BucketExistsArgs
                            .builder()
                            .bucket(bucketName)
                            .build()
            );
        } catch (MinioException | IllegalStateException e) {
            throw new S3Exception("Failed to check whether bucket '%s' exists".formatted(bucketName), e);
        }
    }
}
