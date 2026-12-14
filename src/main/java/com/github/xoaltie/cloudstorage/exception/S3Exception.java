package com.github.xoaltie.cloudstorage.exception;

public class S3Exception extends RuntimeException {
    public S3Exception(String message, Throwable cause) {
        super(message, cause);
    }
}
