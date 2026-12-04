package com.github.xoaltie.cloudstorage.service;

import com.github.xoaltie.cloudstorage.TestcontainersConfiguration;
import com.github.xoaltie.cloudstorage.dto.response.ResourceResponseDto;
import com.github.xoaltie.cloudstorage.entity.ResourceType;
import com.github.xoaltie.cloudstorage.exception.ResourceNotFoundException;
import net.datafaker.Faker;
import org.junit.jupiter.api.BeforeEach;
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

    @BeforeEach
    void setUp() {
        jdbcClient.sql("TRUNCATE TABLE users, resources RESTART IDENTITY CASCADE")
                .update();
    }

    @Test
    void shouldReturnRootDirectContents() {
        Long userId = seedUser();
        seedResources(userId);
        List<ResourceResponseDto> expectedResources = List.of(
                new ResourceResponseDto("/", "Documents", null, ResourceType.DIRECTORY),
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
        Long documentsId = seedDirectory("Documents", null, userId);
        seedFile("schema.sql", 15360L, null, userId);
        seedFile("readme.md", 2048L, documentsId, userId);
        seedDirectory("Personal", documentsId, userId);
    }

    private void seedFile(String name, Long size, Long parentId, Long userId) {
        ResourceType type = ResourceType.FILE;
        String sql = """
                        INSERT INTO resources (name, type, size, parent_id, user_id)
                        VALUES (:name, :type, :size, :parent_id, :user_id)
                """;
        jdbcClient.sql(sql)
                .param("name", name)
                .param("type", type.name())
                .param("size", size)
                .param("parent_id", parentId)
                .param("user_id", userId)
                .update();
    }

    private Long seedDirectory(String name, Long parentId, Long userId) {
        ResourceType type = ResourceType.DIRECTORY;
        Long size = null;
        String sql = """
                        INSERT INTO resources (name, type, size, parent_id, user_id)
                        VALUES (:name, :type, :size, :parent_id, :user_id)
                        RETURNING id
                """;
        return jdbcClient.sql(sql)
                .param("name", name)
                .param("type", type.name())
                .param("size", size)
                .param("parent_id", parentId)
                .param("user_id", userId)
                .query(Long.class)
                .single();
    }
}
