package com.github.xoaltie.cloudstorage.service;

import com.github.xoaltie.cloudstorage.TestcontainersConfiguration;
import com.github.xoaltie.cloudstorage.dto.response.ResourceResponseDto;
import com.github.xoaltie.cloudstorage.entity.Resource;
import com.github.xoaltie.cloudstorage.entity.ResourceType;
import com.github.xoaltie.cloudstorage.exception.InvalidResourcePathException;
import com.github.xoaltie.cloudstorage.exception.ResourceAlreadyExistsException;
import com.github.xoaltie.cloudstorage.exception.ResourceNotFoundException;
import com.github.xoaltie.cloudstorage.repository.ResourceRepository;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ResourceServiceIntegrationTest {
    private final Faker faker = new Faker(Locale.of("en"));
    @Autowired
    private JdbcClient jdbcClient;
    @Autowired
    private ResourceService service;
    @Autowired
    private ResourceRepository resourceRepository;

    @BeforeEach
    void setUp() {
        jdbcClient.sql("TRUNCATE TABLE users, resources RESTART IDENTITY CASCADE")
                .update();
    }

    @Nested
    class FindDirectoryDirectContents {
        @Test
        void shouldReturnRootDirectContents() {
            Long userId = seedUser();
            seedResources(userId);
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
            seedResources(firstUserId);
            seedDirectory("temp", null, secondUserId);
            List<ResourceResponseDto> expectedResources = List.of(
                    new ResourceResponseDto("/", "Documents", null, ResourceType.DIRECTORY),
                    new ResourceResponseDto("/", "videos", null, ResourceType.DIRECTORY),
                    new ResourceResponseDto("/", "schema.sql", 15360L, ResourceType.FILE));

            assertThat(service.findDirectoryDirectContents(firstUserId, "/")).containsExactlyInAnyOrderElementsOf(expectedResources);
        }

        @Test
        void shouldReturnDirectContentsWhenDirectoryIsNested() {
            Long userId = seedUser();
            seedResources(userId);
            List<ResourceResponseDto> expectedResources = List.of(
                    new ResourceResponseDto("Documents/", "readme.md", 2048L, ResourceType.FILE),
                    new ResourceResponseDto("Documents/", "Personal", null, ResourceType.DIRECTORY)
            );

            assertThat(service.findDirectoryDirectContents(userId, "documents/")).containsExactlyInAnyOrderElementsOf(expectedResources);
        }

        @Test
        void shouldReturnEmptyListWhenDirectoryIsEmpty() {
            Long userId = seedUser();
            seedResources(userId);

            assertThat(service.findDirectoryDirectContents(userId, "documents/personal/")).isEmpty();
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenDirectoryDoesNotExist() {
            Long userId = seedUser();
            seedResources(userId);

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
            seedResources(userId);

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
            Resource parentDirectory = seedDirectory("folder", null, userId);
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
            seedResources(userId);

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
            seedResources(userId);

            assertThatThrownBy(() -> service.find(userId, "folder/")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldReturnFileInRoot() {
            Long userId = seedUser();
            seedResources(userId);
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("/", "schema.sql", 15360L, ResourceType.FILE);

            assertThat(service.find(userId, "schema.sql")).isEqualTo(expectedResourceDto);
        }

        @Test
        void shouldReturnDirectoryInRoot() {
            Long userId = seedUser();
            seedResources(userId);
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("/", "Documents", null, ResourceType.DIRECTORY);

            assertThat(service.find(userId, "documents/")).isEqualTo(expectedResourceDto);
        }

        @Test
        void shouldReturnFileInNestedDirectory() {
            Long userId = seedUser();
            seedResources(userId);
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("Documents/", "readme.md", 2048L, ResourceType.FILE);

            assertThat(service.find(userId, "documents/readme.md")).isEqualTo(expectedResourceDto);
        }

        @Test
        void shouldReturnDirectoryInNestedDirectory() {
            Long userId = seedUser();
            seedResources(userId);
            ResourceResponseDto expectedResourceDto = new ResourceResponseDto("Documents/", "Personal", null, ResourceType.DIRECTORY);

            assertThat(service.find(userId, "documents/personal/")).isEqualTo(expectedResourceDto);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenResourceBelongsToAnotherUser() {
            Long firstUserId = seedUser();
            seedResources(firstUserId);
            Long secondUserId = seedUser();
            seedFile("testfile.txt", 142L, null, secondUserId);

            assertThatThrownBy(() -> service.find(firstUserId, "testfile.txt")).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    class Search {
        @Test
        void shouldReturnResourcesWhenNameContainsQuery() {
            Long userId = seedUser();
            seedResources(userId);
            List<ResourceResponseDto> expectedResources = List.of(
                    new ResourceResponseDto("/", "Documents", null, ResourceType.DIRECTORY),
                    new ResourceResponseDto("Documents/", "readme.md", 2048L, ResourceType.FILE)
            );

            assertThat(service.search(userId, "me")).containsExactlyInAnyOrderElementsOf(expectedResources);
        }

        @Test
        void shouldReturnEmptyListWhenQueryDoesNotMatch() {
            Long userId = seedUser();
            seedResources(userId);

            assertThat(service.search(userId, "folder")).isEmpty();
        }

        @Test
        void shouldReturnEmptyListWhenResourceBelongsToAnotherUser() {
            Long firstUserId = seedUser();
            seedResources(firstUserId);
            Long secondUserId = seedUser();
            seedFile("testfile.txt", 142L, null, secondUserId);

            assertThat(service.search(firstUserId, "testfile")).isEmpty();
        }
    }

    @Nested
    class Move {
        @Test
        void shouldThrowInvalidResourcePathExceptionWhenSourcePathIsRoot() {
            Long userId = seedUser();
            seedResources(userId);

            assertThatThrownBy(() -> service.move(userId, "/", "documents/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowInvalidResourcePathExceptionWhenTargetPathIsRoot() {
            Long userId = seedUser();
            seedResources(userId);

            assertThatThrownBy(() -> service.move(userId, "documents/", "/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenSourceResourceDoesNotExist() {
            Long userId = seedUser();
            seedResources(userId);

            assertThatThrownBy(() -> service.move(userId, "folder/", "documents/folder/")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldThrowInvalidResourcePathExceptionWhenDirectoryIsMovedIntoItsSubdirectory() {
            Long userId = seedUser();
            seedResources(userId);

            assertThatThrownBy(() -> service.move(userId, "documents/", "documents/personal/documents/")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowInvalidResourcePathExceptionWhenParentDirectoryIsFile() {
            Long userId = seedUser();
            seedResources(userId);

            assertThatThrownBy(() -> service.move(userId, "schema.sql", "videos/pArty.mp4/schema.sql")).isInstanceOf(InvalidResourcePathException.class);
        }

        @Test
        void shouldThrowResourceAlreadyExistsExceptionWhenTargetResourceAlreadyExists() {
            Long userId = seedUser();
            seedResources(userId);

            assertThatThrownBy(() -> service.move(userId, "schema.sql", "documents/readme.md")).isInstanceOf(ResourceAlreadyExistsException.class);
        }

        @Test
        void shouldThrowResourceNotFoundExceptionWhenResourceBelongsToAnotherUser() {
            Long firstUserId = seedUser();
            seedResources(firstUserId);
            Long secondUserId = seedUser();
            seedFile("testfile.txt", 142L, null, secondUserId);

            assertThatThrownBy(() -> service.move(firstUserId, "testfile.txt", "file.txt")).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void shouldMoveFileToDirectory() {
            Long userId = seedUser();
            seedResources(userId);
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
            seedResources(userId);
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
            seedResources(userId);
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

    private void seedResources(Long userId) {
        Resource documents = seedDirectory("Documents", null, userId);
        seedFile("schema.sql", 15360L, null, userId);
        seedFile("readme.md", 2048L, documents, userId);
        seedDirectory("Personal", documents, userId);
        Resource videos = seedDirectory("videos", null, userId);
        seedFile("party.mp4", 4124L, videos, userId);
        Resource chats = seedDirectory("chats", videos, userId);
        seedFile("daily.log", 53L, chats, userId);
    }

    private Resource seedFile(String name, Long size, Resource parent, Long userId) {
        Resource newResource = new Resource(name, ResourceType.FILE, size, parent, userId, null);
        return resourceRepository.save(newResource);
    }

    private Resource seedDirectory(String name, Resource parent, Long userId) {
        Resource newResource = new Resource(name, ResourceType.DIRECTORY, null, parent, userId, null);
        return resourceRepository.save(newResource);
    }
}
