package com.github.xoaltie.cloudstorage.repository;

import com.github.xoaltie.cloudstorage.exception.S3Exception;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.RemoveObjectsArgs;
import io.minio.Result;
import io.minio.errors.MinioException;
import io.minio.messages.DeleteRequest;
import io.minio.messages.DeleteResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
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

    @Override
    public void putObject(String bucketName, String objectName, InputStream stream, Long size) {
        Objects.requireNonNull(bucketName, "Bucket name must not be null");
        Objects.requireNonNull(objectName, "Object name must not be null");
        Objects.requireNonNull(stream, "Stream must not be null");

        try {
            minioClient.putObject(
                    PutObjectArgs
                            .builder()
                            .bucket(bucketName)
                            .object(objectName)
                            .stream(stream, size, -1L)
                            .build()
            );
        } catch (MinioException | IllegalStateException e) {
            throw new S3Exception("Failed to put object '%s' in bucket '%s'".formatted(objectName, bucketName), e);
        }
    }

    @Override
    public InputStream getObject(String bucketName, String objectName) {
        try {
            return minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectName)
                            .build());
        } catch (MinioException e) {
            throw new S3Exception("Failed to get object '%s' in bucket '%s'".formatted(objectName, bucketName), e);
        }
    }

    @Override
    public void removeObject(String bucketName, String objectName) {
        Objects.requireNonNull(bucketName, "Bucket name must not be null");
        Objects.requireNonNull(objectName, "Object name must not be null");

        try {
            minioClient.removeObject(
                    RemoveObjectArgs
                            .builder()
                            .bucket(bucketName)
                            .object(objectName)
                            .build()
            );
        } catch (MinioException | IllegalStateException e) {
            throw new S3Exception("Failed to remove object '%s' in bucket '%s'".formatted(objectName, bucketName), e);
        }
    }

    @Override
    public void removeObjects(String bucketName, List<String> objectNames) {
        Objects.requireNonNull(bucketName, "Bucket name must not be null");
        Objects.requireNonNull(objectNames, "Object names must not be null");

        List<DeleteRequest.Object> deleteObjects = new ArrayList<>();
        for (String objectName : objectNames) {
            deleteObjects.add(new DeleteRequest.Object(objectName));
        }

        Iterable<Result<DeleteResult.Error>> results = minioClient.removeObjects(
                RemoveObjectsArgs
                        .builder()
                        .bucket(bucketName)
                        .objects(deleteObjects)
                        .build()
        );
        for (Result<DeleteResult.Error> result : results) {
            try {
                DeleteResult.Error error = result.get();
                log.warn("Error in deleting object %s; %s".formatted(error.objectName(), error.message()));
            } catch (MinioException | IllegalStateException e) {
                throw new S3Exception("Failed to remove objects '%s' in bucket '%s'".formatted(objectNames, bucketName), e);
            }
        }
    }
}
