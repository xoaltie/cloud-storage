package com.github.xoaltie.cloudstorage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer(@Value("${app.testcontainers.postgres.image}") String image) {
        return new PostgreSQLContainer(DockerImageName.parse(image));
    }

    @Bean
    MinIOContainer minIOContainer(@Value("${app.testcontainers.minio.image}") String image) {
        return new MinIOContainer(DockerImageName.parse(image).asCompatibleSubstituteFor("minio/minio"));
    }

    @Bean
    DynamicPropertyRegistrar minioPropertiesRegistrar(MinIOContainer minIOContainer) {
        return registrar -> {
            registrar.add("s3.endpoint", minIOContainer::getS3URL);
            registrar.add("s3.credentials.access-key", minIOContainer::getUserName);
            registrar.add("s3.credentials.secret-key", minIOContainer::getPassword);
        };
    }

//    @Bean
//    @ServiceConnection(name = "redis")
//    GenericContainer<?> redisContainer() {
//        return new GenericContainer<>(DockerImageName.parse("redis:latest")).withExposedPorts(6379);
//    }

}
