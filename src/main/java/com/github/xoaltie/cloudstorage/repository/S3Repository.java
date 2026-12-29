package com.github.xoaltie.cloudstorage.repository;

import java.io.InputStream;
import java.util.List;

public interface S3Repository {
    void createBucket(String bucketName);

    boolean bucketExists(String bucketName);

    void putObject(String bucketName, String objectName, InputStream stream, Long size);

    InputStream getObject(String bucketName, String objectName);

    void removeObject(String bucketName, String objectName);

    void removeObjects(String bucketName, List<String> objectNames);
}
