package com.github.xoaltie.cloudstorage.service;

import com.github.xoaltie.cloudstorage.TestcontainersConfiguration;
import com.github.xoaltie.cloudstorage.config.S3Properties;
import com.github.xoaltie.cloudstorage.dto.response.ResourceResponseDto;
import com.github.xoaltie.cloudstorage.entity.Resource;
import com.github.xoaltie.cloudstorage.entity.ResourceType;
import com.github.xoaltie.cloudstorage.exception.InvalidResourcePathException;
import com.github.xoaltie.cloudstorage.exception.ResourceAlreadyExistsException;
import com.github.xoaltie.cloudstorage.exception.ResourceNotFoundException;
import com.github.xoaltie.cloudstorage.repository.ResourceRepository;
import com.github.xoaltie.cloudstorage.repository.S3Repository;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.RemoveObjectsArgs;
import io.minio.Result;
import io.minio.errors.MinioException;
import io.minio.messages.DeleteRequest;
import io.minio.messages.DeleteResult;
import io.minio.messages.Item;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ResourceServiceIntegrationTest {
    private final Faker faker = new Faker(Locale.of("en"));
    @Autowired
    private JdbcClient jdbcClient;
    @Autowired
    private MinioClient minioClient;
    @Autowired
    private S3Properties s3Properties;
    @Autowired
    private ResourceService service;
    @Autowired
    private ResourceRepository resourceRepository;
    @Autowired
    private S3Repository s3Repository;

    @BeforeEach
    void setUp() {
        jdbcClient.sql("TRUNCATE TABLE users, resources RESTART IDENTITY CASCADE")
                .update();
        cleanBucket(s3Properties.buckets().userFiles());
    }

    @Nested
    class FindDirectoryDirectContents {
        @Test
        void shouldReturnRootDirectContents() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            List<ResourceResponseDto> expectedResources = List.of(
                    new ResourceResponseDto("/", "Documents", null, ResourceType.DIRECTORY),
                    new ResourceResponseDto("/", "videos", null, ResourceType.DIRECTORY),
                    new ResourceResponseDto("/", "schema.sql", 15360L, ResourceType.FILE));

            assertThat(service.findDirectoryDirectContents(userId, "/")).containsExactlyInAnyOrderElementsOf(expectedResources);
        }

        @Test
        void shouldReturnOnlyUserResources() {
            Long firstUserId = seedUser();
            Long secondUserId = seedUser();
            seedResourcesMetadata(firstUserId);
            seedDirectoryMetadata("temp", null, secondUserId);
            List<ResourceResponseDto> expectedResources = List.of(
                    new ResourceResponseDto("/", "Documents", null, ResourceType.DIRECTORY),
                    new ResourceResponseDto("/", "videos", null, ResourceType.DIRECTORY),
                    new ResourceResponseDto("/", "schema.sql", 15360L, ResourceType.FILE));

            assertThat(service.findDirectoryDirectContents(firstUserId, "/")).containsExactlyInAnyOrderElementsOf(expectedResources);
        }

        @Test
        void shouldReturnDirectContentsWhenDirectoryIsNested() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            List<ResourceResponseDto> expectedResources = List.of(
                    new ResourceResponseDto("Documents/", "readme.md", 2048L, ResourceType.FILE),
                    new ResourceResponseDto("Documents/", "Personal", null, ResourceType.DIRECTORY)
            );

            assertThat(service.findDirectoryDirectContents(userId, "documents/")).containsExactlyInAnyOrderElementsOf(expectedResources);
        }

        @Test
        void shouldReturnEmptyListWhenDirectoryIsEmpty() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThat(service.findDirectoryDirectContents(userId, "documents/personal/")).isEmpty();
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenDirectoryDoesNotExist() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.findDirectoryDirectContents(userId, "folder/")).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    class CreateDirectory {
        @Test
        void shouldThrowInvalidResourcePathExceptionWhenPathIsRoot() {
            Long userId = seedUser();

            assertThatThrownBy(() -> service.createDirectory(userId, "/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenParentDirectoryDoesNotExist() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.createDirectory(userId, "folder/test1/")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldCreateDirectoryInRoot() {
            Long userId = seedUser();
            String[] pathSegments = {"folder"};
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("/", "folder", null, ResourceType.DIRECTORY);

            assertThat(service.createDirectory(userId, "folder/")).isEqualTo(expectedResourceDto);
            assertThat(resourceRepository.findResource(userId, pathSegments)).hasValueSatisfying(resource -> {
                assertThat(resource.getId()).isNotNull();
                assertThat(resource.getName()).isEqualTo("folder");
                assertThat(resource.getType()).isEqualTo(ResourceType.DIRECTORY);
                assertThat(resource.getSize()).isNull();
                assertThat(resource.getParent()).isNull();
                assertThat(resource.getUserId()).isEqualTo(userId);
            });
        }

        @Test
        void shouldCreateDirectoryInNestedDirectory() {
            Long userId = seedUser();
            Resource parentDirectory = seedDirectoryMetadata("folder", null, userId);
            String[] pathSegments = {"folder", "test_folder"};
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("folder/", "test_folder", null, ResourceType.DIRECTORY);

            assertThat(service.createDirectory(userId, "folder/test_folder/")).isEqualTo(expectedResourceDto);
            assertThat(resourceRepository.findResource(userId, pathSegments)).hasValueSatisfying(resource -> {
                assertThat(resource.getId()).isNotNull();
                assertThat(resource.getName()).isEqualTo("test_folder");
                assertThat(resource.getType()).isEqualTo(ResourceType.DIRECTORY);
                assertThat(resource.getSize()).isNull();
                assertThat(resource.getUserId()).isEqualTo(userId);
                assertThat(resource.getParent())
                        .isNotNull()
                        .extracting(Resource::getId)
                        .isEqualTo(parentDirectory.getId());
            });
        }

        @Test
        void shouldThrowResourceAlreadyExistsExceptionWhenDirectoryAlreadyExists() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.createDirectory(userId, "documents")).isInstanceOf(ResourceAlreadyExistsException.class);
        }
    }

    @Nested
    class Find {
        @Test
        void shouldThrowInvalidResourcePathExceptionWhenPathIsRoot() {
            Long userId = seedUser();

            assertThatThrownBy(() -> service.find(userId, "/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenResourceDoesNotExist() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.find(userId, "folder/")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldReturnFileInRoot() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("/", "schema.sql", 15360L, ResourceType.FILE);

            assertThat(service.find(userId, "schema.sql")).isEqualTo(expectedResourceDto);
        }

        @Test
        void shouldReturnDirectoryInRoot() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("/", "Documents", null, ResourceType.DIRECTORY);

            assertThat(service.find(userId, "documents/")).isEqualTo(expectedResourceDto);
        }

        @Test
        void shouldReturnFileInNestedDirectory() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("Documents/", "readme.md", 2048L, ResourceType.FILE);

            assertThat(service.find(userId, "documents/readme.md")).isEqualTo(expectedResourceDto);
        }

        @Test
        void shouldReturnDirectoryInNestedDirectory() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("Documents/", "Personal", null, ResourceType.DIRECTORY);

            assertThat(service.find(userId, "documents/personal/")).isEqualTo(expectedResourceDto);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenResourceBelongsToAnotherUser() {
            Long firstUserId = seedUser();
            seedResourcesMetadata(firstUserId);
            Long secondUserId = seedUser();
            seedFileMetadata("testfile.txt", 142L, null, secondUserId);

            assertThatThrownBy(() -> service.find(firstUserId, "testfile.txt")).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    class Search {
        @Test
        void shouldReturnResourcesWhenNameContainsQuery() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            List<ResourceResponseDto> expectedResources = List.of(
                    new ResourceResponseDto("/", "Documents", null, ResourceType.DIRECTORY),
                    new ResourceResponseDto("Documents/", "readme.md", 2048L, ResourceType.FILE)
            );

            assertThat(service.search(userId, "me")).containsExactlyInAnyOrderElementsOf(expectedResources);
        }

        @Test
        void shouldReturnEmptyListWhenQueryDoesNotMatch() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThat(service.search(userId, "folder")).isEmpty();
        }

        @Test
        void shouldReturnEmptyListWhenResourceBelongsToAnotherUser() {
            Long firstUserId = seedUser();
            seedResourcesMetadata(firstUserId);
            Long secondUserId = seedUser();
            seedFileMetadata("testfile.txt", 142L, null, secondUserId);

            assertThat(service.search(firstUserId, "testfile")).isEmpty();
        }
    }

    @Nested
    class Move {
        @Test
        void shouldThrowInvalidResourcePathExceptionWhenSourcePathIsRoot() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.move(userId, "/", "documents/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowInvalidResourcePathExceptionWhenTargetPathIsRoot() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.move(userId, "documents/", "/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenSourceResourceDoesNotExist() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.move(userId, "folder/", "documents/folder/")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldThrowInvalidResourcePathExceptionWhenDirectoryIsMovedIntoItsSubdirectory() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.move(userId, "documents/", "documents/personal/documents/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowInvalidResourcePathExceptionWhenParentDirectoryIsFile() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.move(userId, "schema.sql", "videos/pArty.mp4/schema.sql")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowResourceAlreadyExistsExceptionWhenTargetResourceAlreadyExists() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.move(userId, "schema.sql", "documents/readme.md")).isInstanceOf(ResourceAlreadyExistsException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenResourceBelongsToAnotherUser() {
            Long firstUserId = seedUser();
            seedResourcesMetadata(firstUserId);
            Long secondUserId = seedUser();
            seedFileMetadata("testfile.txt", 142L, null, secondUserId);

            assertThatThrownBy(() -> service.move(firstUserId, "testfile.txt", "file.txt")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldMoveFileToDirectory() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            String[] sourcePathSegments = {"schema.sql"};
            String[] targetPathSegments = {"documents", "schema.sql"};
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("Documents/", "schema.sql", 15360L, ResourceType.FILE);

            assertThat(service.move(userId, "schema.sql", "documents/schema.sql")).isEqualTo(expectedResourceDto);
            assertThat(resourceRepository.findResource(userId, sourcePathSegments)).isEmpty();
            assertThat(resourceRepository.findResource(userId, targetPathSegments)).hasValueSatisfying(resource -> {
                assertThat(resource.getId()).isNotNull();
                assertThat(resource.getName()).isEqualTo("schema.sql");
                assertThat(resource.getType()).isEqualTo(ResourceType.FILE);
                assertThat(resource.getSize()).isEqualTo(15360L);
                assertThat(resource.getParent()).isNotNull();
                assertThat(resource.getUserId()).isEqualTo(userId);
            });
        }

        @Test
        void shouldMoveDirectory() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            String[] sourcePathSegments = {"videos"};
            String[] targetPathSegments = {"documents", "new_videos"};
            String[] targetChildPathSegments = {"documents", "new_videos", "party.mp4"};
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("Documents/", "new_videos", null, ResourceType.DIRECTORY);

            assertThat(service.move(userId, "videos/", "documents/new_videos/")).isEqualTo(expectedResourceDto);
            assertThat(resourceRepository.findResource(userId, sourcePathSegments)).isEmpty();
            assertThat(resourceRepository.findResource(userId, targetPathSegments)).hasValueSatisfying(resource -> {
                assertThat(resource.getId()).isNotNull();
                assertThat(resource.getName()).isEqualTo("new_videos");
                assertThat(resource.getType()).isEqualTo(ResourceType.DIRECTORY);
                assertThat(resource.getSize()).isNull();
                assertThat(resource.getParent()).isNotNull();
                assertThat(resource.getUserId()).isEqualTo(userId);
            });
            assertThat(resourceRepository.findResource(userId, targetChildPathSegments)).hasValueSatisfying(resource -> {
                assertThat(resource.getId()).isNotNull();
                assertThat(resource.getName()).isEqualTo("party.mp4");
                assertThat(resource.getType()).isEqualTo(ResourceType.FILE);
                assertThat(resource.getSize()).isEqualTo(4124L);
                assertThat(resource.getParent()).isNotNull();
                assertThat(resource.getUserId()).isEqualTo(userId);
            });
        }

        @Test
        void shouldMoveResourceAndCreateParentDirectories() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            String[] sourcePathSegments = {"schema.sql"};
            String[] targetPathSegments = {"folder", "test", "schema.sql"};
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("folder/test/", "schema.sql", 15360L, ResourceType.FILE);

            assertThat(service.move(userId, "schema.sql", "folder/test/schema.sql")).isEqualTo(expectedResourceDto);
            assertThat(resourceRepository.findResource(userId, sourcePathSegments)).isEmpty();
            assertThat(resourceRepository.findResource(userId, targetPathSegments)).hasValueSatisfying(resource -> {
                assertThat(resource.getId()).isNotNull();
                assertThat(resource.getName()).isEqualTo("schema.sql");
                assertThat(resource.getType()).isEqualTo(ResourceType.FILE);
                assertThat(resource.getSize()).isEqualTo(15360L);
                assertThat(resource.getParent()).isNotNull();
                assertThat(resource.getUserId()).isEqualTo(userId);
            });
        }
    }

    @Nested
    class Upload {
        @Test
        void shouldThrowResourceNotFoundExceptionWhenUploadDirectoryDoesNotExist() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            List<MultipartFile> uploadObjects = List.of(
                    new MockMultipartFile("objects", "testfile.txt", "text/plain", "test".getBytes())
            );

            assertThatThrownBy(() -> service.upload(userId, "folder/", uploadObjects)).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldThrowInvalidResourcePathExceptionWhenParentDirectoryIsFile() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            List<MultipartFile> uploadObjects = List.of(
                    new MockMultipartFile("objects", "readme.md/testfile.txt", "text/plain", "test".getBytes())
            );

            assertThatThrownBy(() -> service.upload(userId, "documents/", uploadObjects)).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowResourceAlreadyExistsExceptionWhenUploadResourceExists() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            List<MultipartFile> uploadObjects = List.of(
                    new MockMultipartFile("objects", "readme.md", "text/markdown", "test".getBytes())
            );

            assertThatThrownBy(() -> service.upload(userId, "documents/", uploadObjects)).isInstanceOf(ResourceAlreadyExistsException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenUploadDirectoryBelongsToAnotherUser() {
            Long firstUserId = seedUser();
            seedResourcesMetadata(firstUserId);
            Long secondUserId = seedUser();
            seedDirectoryMetadata("folder", null, secondUserId);
            List<MultipartFile> uploadObjects = List.of(
                    new MockMultipartFile("objects", "readme.md", "text/markdown", "test".getBytes())
            );

            assertThatThrownBy(() -> service.upload(firstUserId, "folder/", uploadObjects)).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldUploadFileInRoot() {
            Long userId = seedUser();
            String userPrefix = "user-%d-files/".formatted(userId);
            String[] pathSegments = {"testfile.txt"};
            List<Resource> metadataObject = new ArrayList<>();
            byte[] content = "test".getBytes();
            List<MultipartFile> uploadObjects = List.of(
                    new MockMultipartFile("objects", "testfile.txt", "text/plain", content)
            );
            List<ResourceResponseDto> expectedResources = List.of(
                    new ResourceResponseDto("/", "testfile.txt", (long) content.length, ResourceType.FILE)
            );

            assertThat(service.upload(userId, "/", uploadObjects)).containsExactlyInAnyOrderElementsOf(expectedResources);
            assertThat(resourceRepository.findResource(userId, pathSegments)).hasValueSatisfying(resource -> {
                assertThat(resource.getId()).isNotNull();
                assertThat(resource.getName()).isEqualTo("testfile.txt");
                assertThat(resource.getType()).isEqualTo(ResourceType.FILE);
                assertThat(resource.getSize()).isEqualTo(content.length);
                assertThat(resource.getParent()).isNull();
                assertThat(resource.getUserId()).isEqualTo(userId);
                assertThat(resource.getObjectKey()).isNotNull();

                metadataObject.add(resource);
            });

            Iterable<Result<Item>> s3Object = listObjects(s3Properties.buckets().userFiles(), userPrefix);
            List<String> metadataObjectKeys = metadataObject.stream()
                    .map(Resource::getObjectKey)
                    .toList();
            List<String> s3ObjectKeys = StreamSupport.stream(s3Object.spliterator(), false)
                    .map(itemResult -> {
                        try {
                            return itemResult.get().objectName();
                        } catch (MinioException e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .toList();

            assertThat(s3ObjectKeys).containsExactlyInAnyOrderElementsOf(metadataObjectKeys);
        }

        @Test
        void shouldUploadFilesInDirectory() {
            Long userId = seedUser();
            String userPrefix = "user-%d-files/".formatted(userId);
            List<Resource> metadataObjects = new ArrayList<>();
            seedResourcesMetadata(userId);
            List<String[]> pathSegments = List.of(
                    new String[]{"documents", "testfile.txt"},
                    new String[]{"documents", "folder1", "testfile.txt"},
                    new String[]{"documents", "folder2", "testfile.txt"},
                    new String[]{"documents", "folder1", "folder2", "testfile.txt"}
            );
            byte[] content = "test".getBytes();
            List<MultipartFile> uploadObjects = List.of(
                    new MockMultipartFile("objects", "testfile.txt", "text/plain", content),
                    new MockMultipartFile("objects", "folder1/testfile.txt", "text/plain", content),
                    new MockMultipartFile("objects", "folder2/testfile.txt", "text/plain", content),
                    new MockMultipartFile("objects", "folder1/folder2/testfile.txt", "text/plain", content)
            );
            List<ResourceResponseDto> expectedResources = List.of(
                    new ResourceResponseDto("Documents/", "testfile.txt", (long) content.length, ResourceType.FILE),
                    new ResourceResponseDto("Documents/folder1/", "testfile.txt", (long) content.length, ResourceType.FILE),
                    new ResourceResponseDto("Documents/folder2/", "testfile.txt", (long) content.length, ResourceType.FILE),
                    new ResourceResponseDto("Documents/folder1/folder2/", "testfile.txt", (long) content.length, ResourceType.FILE)
            );

            assertThat(service.upload(userId, "documents/", uploadObjects)).containsExactlyInAnyOrderElementsOf(expectedResources);
            for (String[] pathSegment : pathSegments) {
                assertThat(resourceRepository.findResource(userId, pathSegment)).hasValueSatisfying(resource -> {
                    assertThat(resource.getId()).isNotNull();
                    assertThat(resource.getName()).isEqualTo("testfile.txt");
                    assertThat(resource.getType()).isEqualTo(ResourceType.FILE);
                    assertThat(resource.getSize()).isEqualTo(content.length);
                    assertThat(resource.getParent()).isNotNull();
                    assertThat(resource.getUserId()).isEqualTo(userId);
                    assertThat(resource.getObjectKey()).isNotNull();

                    metadataObjects.add(resource);
                });
            }

            Iterable<Result<Item>> s3Objects = listObjects(s3Properties.buckets().userFiles(), userPrefix);
            List<String> metadataObjectKeys = metadataObjects.stream()
                    .map(Resource::getObjectKey)
                    .toList();
            List<String> s3ObjectKeys = StreamSupport.stream(s3Objects.spliterator(), false)
                    .map(itemResult -> {
                        try {
                            return itemResult.get().objectName();
                        } catch (MinioException e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .toList();

            assertThat(s3ObjectKeys).containsExactlyInAnyOrderElementsOf(metadataObjectKeys);
        }
    }

    @Nested
    class Delete {
        @Test
        void shouldThrowInvalidResourcePathExceptionWhenPathIsRoot() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.delete(userId, "/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenResourceDoesNotExist() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.delete(userId, "folder/")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenResourceBelongsToAnotherUser() {
            Long firstUserId = seedUser();
            seedResourcesMetadata(firstUserId);
            Long secondUserId = seedUser();
            seedFileMetadata("testfile.txt", 1L, null, secondUserId);

            assertThatThrownBy(() -> service.delete(firstUserId, "testfile.txt")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldDeleteFile() {
            Long userId = seedUser();
            String userPrefix = "user-%d-files/".formatted(userId);
            Resource resource = seedS3File("testfile.txt", 1L, null, userId);
            String objectKey = resource.getObjectKey();
            String[] pathSegments = {"testfile.txt"};

            service.delete(userId, "testfile.txt");

            assertThat(resourceRepository.findResource(userId, pathSegments)).isEmpty();

            Iterable<Result<Item>> s3Objects = listObjects(s3Properties.buckets().userFiles(), userPrefix);
            List<String> s3ObjectKeys = StreamSupport.stream(s3Objects.spliterator(), false)
                    .map(itemResult -> {
                        try {
                            return itemResult.get().objectName();
                        } catch (MinioException e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .toList();

            assertThat(s3ObjectKeys).doesNotContain(objectKey);
        }

        @Test
        void shouldDeleteDirectoryWithNestedResources() {
            Long userId = seedUser();
            String userPrefix = "user-%d-files/".formatted(userId);
            Resource folder1 = seedDirectoryMetadata("folder1", null, userId);
            Resource folder2 = seedDirectoryMetadata("folder2", folder1, userId);
            Resource file1 = seedS3File("testfile.txt", 1L, folder1, userId);
            Resource file2 = seedS3File("testfile.txt", 1L, folder2, userId);
            List<String> fileObjectKeys = List.of(file1.getObjectKey(), file2.getObjectKey());
            List<String[]> deletedPaths = List.of(
                    new String[]{"folder1"},
                    new String[]{"folder1", "folder2"},
                    new String[]{"folder1", "testfile.txt"},
                    new String[]{"folder1", "folder2", "testfile.txt"}
            );

            service.delete(userId, "folder1");

            for (String[] path : deletedPaths) {
                assertThat(resourceRepository.findResource(userId, path)).isEmpty();
            }

            Iterable<Result<Item>> s3Objects = listObjects(s3Properties.buckets().userFiles(), userPrefix);
            List<String> s3ObjectKeys = StreamSupport.stream(s3Objects.spliterator(), false)
                    .map(itemResult -> {
                        try {
                            return itemResult.get().objectName();
                        } catch (MinioException e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .toList();

            assertThat(s3ObjectKeys).doesNotContainAnyElementsOf(fileObjectKeys);
        }
    }

    @Nested
    class Download {
        @Test
        void shouldThrowInvalidResourcePathExceptionWhenPathIsRoot() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.download(userId, "/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenResourceDoesNotExist() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);

            assertThatThrownBy(() -> service.download(userId, "folder/")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenResourceBelongsToAnotherUser() {
            Long firstUserId = seedUser();
            seedResourcesMetadata(firstUserId);
            Long secondUserId = seedUser();
            seedFileMetadata("testfile.txt", 1L, null, secondUserId);

            assertThatThrownBy(() -> service.download(firstUserId, "testfile.txt")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldDownloadFile() {
            Long userId = seedUser();
            String filename = "testfile.txt";
            seedS3File(filename, 1L, null, userId);
            byte[] expectedContent = new byte[1];

            assertThat(service.download(userId, filename)).satisfies(actualDto -> {
                        assertThat(actualDto.filename()).isEqualTo(filename);

                        byte[] actualContent;
                        try (InputStream is = actualDto.resource().getInputStream()) {
                            actualContent = is.readAllBytes();
                        }
                        assertThat(actualContent).isEqualTo(expectedContent);
                    }
            );
        }

        @Test
        void shouldDownloadEmptyDirectory() {
            Long userId = seedUser();
            seedResourcesMetadata(userId);
            String filename = "Personal.zip";
            Map<String, byte[]> expectedEntries = Map.of("Personal/", new byte[0]);

            assertThat(service.download(userId, "documents/personal/")).satisfies(actualDto -> {
                assertThat(actualDto.filename()).isEqualTo(filename);

                Map<String, byte[]> actualEntries = new HashMap<>();
                try (ZipInputStream zis = new ZipInputStream(actualDto.resource().getInputStream())) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        actualEntries.put(entry.getName(), zis.readAllBytes());
                    }
                }

                assertThat(actualEntries).containsOnlyKeys(expectedEntries.keySet());
                for (Map.Entry<String, byte[]> entry : expectedEntries.entrySet()) {
                    assertThat(actualEntries.get(entry.getKey())).isEqualTo(entry.getValue());
                }
            });
        }

        @Test
        void shouldDownloadDirectory() {
            Long userId = seedUser();
            String filename = "folder.zip";
            Resource folder = seedDirectoryMetadata("folder", null, userId);
            seedS3File("1.txt", 1L, folder, userId);
            Resource folder2 = seedDirectoryMetadata("folder2", folder, userId);
            seedDirectoryMetadata("folder3", folder2, userId);
            seedS3File("2.txt", 1L, folder2, userId);
            Map<String, byte[]> expectedEntries = Map.of(
                    "folder/", new byte[0],
                    "folder/1.txt", new byte[1],
                    "folder/folder2/", new byte[0],
                    "folder/folder2/folder3/", new byte[0],
                    "folder/folder2/2.txt", new byte[1]
            );

            assertThat(service.download(userId, "folder/")).satisfies(actualDto -> {
                assertThat(actualDto.filename()).isEqualTo(filename);

                Map<String, byte[]> actualEntries = new HashMap<>();
                try (ZipInputStream zis = new ZipInputStream(actualDto.resource().getInputStream())) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        actualEntries.put(entry.getName(), zis.readAllBytes());
                    }
                }

                assertThat(actualEntries).containsOnlyKeys(expectedEntries.keySet());
                for (Map.Entry<String, byte[]> entry : expectedEntries.entrySet()) {
                    assertThat(actualEntries.get(entry.getKey())).isEqualTo(entry.getValue());
                }
            });
        }
    }

    private Long seedUser() {
        String username = faker.expression("#{Credentials.username}#{letterify '####'}");
        String password = faker.credentials().password();
        String sql = """
                INSERT INTO users (username, password)
                VALUES (:username, :password)
                RETURNING id
                """;
        return jdbcClient.sql(sql)
                .param("username", username)
                .param("password", password)
                .query(Long.class)
                .single();
    }

    private void seedResourcesMetadata(Long userId) {
        Resource documents = seedDirectoryMetadata("Documents", null, userId);
        seedFileMetadata("schema.sql", 15360L, null, userId);
        seedFileMetadata("readme.md", 2048L, documents, userId);
        seedDirectoryMetadata("Personal", documents, userId);
        Resource videos = seedDirectoryMetadata("videos", null, userId);
        seedFileMetadata("party.mp4", 4124L, videos, userId);
        Resource chats = seedDirectoryMetadata("chats", videos, userId);
        seedFileMetadata("daily.log", 53L, chats, userId);
    }

    private Resource seedFileMetadata(String name, Long size, Resource parent, Long userId) {
        String objectKey = "user-%d-files/%s".formatted(userId, UUID.randomUUID());
        Resource newResource = new Resource(name, ResourceType.FILE, size, parent, userId, objectKey);
        return resourceRepository.save(newResource);
    }

    private Resource seedDirectoryMetadata(String name, Resource parent, Long userId) {
        Resource newResource = new Resource(name, ResourceType.DIRECTORY, null, parent, userId, null);
        return resourceRepository.save(newResource);
    }

    private Resource seedS3File(String name, Long size, Resource parent, Long userId) {
        Resource resource = seedFileMetadata(name, size, parent, userId);
        byte[] content = new byte[Math.toIntExact(size)];
        InputStream inputStream = new ByteArrayInputStream(content);

        s3Repository.putObject(s3Properties.buckets().userFiles(), resource.getObjectKey(), inputStream, resource.getSize());

        return resource;
    }

    private void cleanBucket(String bucketName) {
        Iterable<Result<Item>> objects = listObjects(bucketName);

        try {
            List<DeleteRequest.Object> objectsToDelete = new ArrayList<>();
            for (Result<Item> object : objects) {
                objectsToDelete.add(new DeleteRequest.Object(object.get().objectName()));
            }

            Iterable<Result<DeleteResult.Error>> results = minioClient.removeObjects(
                    RemoveObjectsArgs
                            .builder()
                            .bucket(bucketName)
                            .objects(objectsToDelete)
                            .build()
            );
            for (Result<DeleteResult.Error> result : results) {
                DeleteResult.Error error = result.get();
                if (error != null) {
                    throw new RuntimeException(error.toString());
                }
            }
        } catch (MinioException e) {
            throw new RuntimeException(e);
        }
    }

    private Iterable<Result<Item>> listObjects(String bucketName, String prefix) {
        return minioClient.listObjects(
                ListObjectsArgs
                        .builder()
                        .bucket(bucketName)
                        .prefix(prefix)
                        .recursive(true)
                        .build()
        );
    }

    private Iterable<Result<Item>> listObjects(String bucketName) {
        return listObjects(bucketName, null);
    }
}
