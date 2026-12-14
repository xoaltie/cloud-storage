package com.github.xoaltie.cloudstorage.repository;

public interface S3Repository {
    void createBucket(String bucketName);

    boolean bucketExists(String bucketName);
}
