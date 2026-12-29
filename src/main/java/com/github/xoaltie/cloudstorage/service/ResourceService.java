package com.github.xoaltie.cloudstorage.service;

import com.github.xoaltie.cloudstorage.config.S3Properties;
import com.github.xoaltie.cloudstorage.dto.response.ResourceDownloadResponseDto;
import com.github.xoaltie.cloudstorage.dto.response.ResourceResponseDto;
import com.github.xoaltie.cloudstorage.entity.Resource;
import com.github.xoaltie.cloudstorage.entity.ResourceType;
import com.github.xoaltie.cloudstorage.exception.InvalidResourcePathException;
import com.github.xoaltie.cloudstorage.exception.ResourceAlreadyExistsException;
import com.github.xoaltie.cloudstorage.exception.ResourceNotFoundException;
import com.github.xoaltie.cloudstorage.mapper.ResourceMapper;
import com.github.xoaltie.cloudstorage.repository.ResourceRepository;
import com.github.xoaltie.cloudstorage.repository.S3Repository;
import com.github.xoaltie.cloudstorage.util.DatabaseExceptionUtils;
import org.springframework.core.io.InputStreamResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class ResourceService {
    private final String bucketName;
    private final ResourceRepository resourceRepository;
    private final S3Repository s3Repository;
    private final ResourceMapper mapper;

    public ResourceService(ResourceRepository resourceRepository, S3Repository s3Repository, ResourceMapper mapper, S3Properties s3Properties) {
        this.resourceRepository = resourceRepository;
        this.s3Repository = s3Repository;
        this.mapper = mapper;
        this.bucketName = s3Properties.buckets().userFiles();
    }

    @Transactional(readOnly = true)
    public List<ResourceResponseDto> findDirectoryDirectContents(Long userId, String path) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(path, "Path must not be null");

        String normalizedPath = normalizeDirectoryPath(path);

        List<Resource> resources;
        String[] pathSegments = normalizedPath.split("/");
        if (pathSegments.length == 0) {
            resources = resourceRepository.findDirectChildrenByUserIdAndParentIsNull(userId);
        } else {
            Resource directory = resourceRepository.findResource(userId, pathSegments)
                    .filter(resource -> resource.getType() == ResourceType.DIRECTORY)
                    .orElseThrow(() -> new ResourceNotFoundException("Resource '%s' not found".formatted(normalizedPath)));

            resources = resourceRepository.findDirectChildrenByUserIdAndParentId(userId, directory.getId());
        }

        return mapper.toDtoList(resources, resolvePathsByParentId(resources));
    }

    @Transactional
    public ResourceResponseDto createDirectory(Long userId, String path) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(path, "Path must not be null");

        String normalizedPath = normalizeDirectoryPath(path);

        String[] pathSegments = normalizedPath.split("/");
        if (pathSegments.length == 0) {
            throw new InvalidResourcePathException("Path '%s' has an invalid format".formatted(normalizedPath));
        }

        String[] parentPathSegments = Arrays.copyOf(pathSegments, pathSegments.length - 1);
        Resource parentDirectory;
        if (parentPathSegments.length == 0) {
            parentDirectory = null;
        } else {
            parentDirectory = resourceRepository.findResource(userId, parentPathSegments)
                    .filter(resource -> resource.getType() == ResourceType.DIRECTORY)
                    .orElseThrow(() -> new ResourceNotFoundException("Resource '%s' not found".formatted(String.join("/", parentPathSegments) + "/")));
        }

        Resource newDirectory;
        try {
            newDirectory = resourceRepository.save(new Resource(
                    pathSegments[pathSegments.length - 1],
                    ResourceType.DIRECTORY,
                    null,
                    parentDirectory,
                    userId,
                    null
            ));
        } catch (DataIntegrityViolationException e) {
            if (DatabaseExceptionUtils.isUniqueViolation(e)) {
                throw new ResourceAlreadyExistsException("Resource '%s' already exists".formatted(normalizedPath));
            }
            throw e;
        }


        return mapper.toDto(newDirectory, resolvePathsByParentId(List.of(newDirectory)));
    }

    @Transactional(readOnly = true)
    public ResourceResponseDto find(Long userId, String path) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(path, "Path must not be null");

        String[] pathSegments = path.split("/");
        if (pathSegments.length == 0) {
            throw new InvalidResourcePathException("Path '%s' has an invalid format".formatted(path));
        }

        Resource resource = resourceRepository.findResource(userId, pathSegments)
                .orElseThrow(() -> new ResourceNotFoundException("Resource '%s' not found".formatted(path)));

        return mapper.toDto(resource, resolvePathsByParentId(List.of(resource)));
    }

    @Transactional(readOnly = true)
    public List<ResourceResponseDto> search(Long userId, String query) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(query, "Query must not be null");

        List<Resource> resources = resourceRepository.findResourcesByUserIdAndNameContainingIgnoreCase(userId, query);

        return mapper.toDtoList(resources, resolvePathsByParentId(resources));
    }

    @Transactional
    public ResourceResponseDto move(Long userId, String sourcePath, String targetPath) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(sourcePath, "Source path must not be null");
        Objects.requireNonNull(targetPath, "Target path must not be null");

        String[] sourcePathSegments = sourcePath.split("/");
        if (sourcePathSegments.length == 0) {
            throw new InvalidResourcePathException("Path '%s' has an invalid format".formatted(sourcePath));
        }
        String[] targetPathSegments = targetPath.split("/");
        if (targetPathSegments.length == 0) {
            throw new InvalidResourcePathException("Path '%s' has an invalid format".formatted(targetPath));
        }

        Resource resource = resourceRepository.findResource(userId, sourcePathSegments)
                .orElseThrow(() -> new ResourceNotFoundException("Resource '%s' not found".formatted(sourcePath)));

        if (resource.getType() == ResourceType.DIRECTORY
                && isSubpathIgnoreCase(sourcePathSegments, targetPathSegments)) {
            throw new InvalidResourcePathException("Directory '%s' cannot be moved into its own subdirectory '%s'".formatted(sourcePath, targetPath));
        }

        String[] targetParentPathSegments = Arrays.copyOf(targetPathSegments, targetPathSegments.length - 1);
        String targetResourceName = targetPathSegments[targetPathSegments.length - 1];

        Resource targetParentDirectory = resolveOrCreateParentDirectory(userId, null, targetParentPathSegments);

        try {
            resource.setName(targetResourceName);
            resource.setParent(targetParentDirectory);
            resourceRepository.flush();
        } catch (DataIntegrityViolationException e) {
            if (DatabaseExceptionUtils.isUniqueViolation(e)) {
                throw new ResourceAlreadyExistsException("Resource '%s' already exists".formatted(targetPath));
            }
            throw e;
        }

        return mapper.toDto(resource, resolvePathsByParentId(List.of(resource)));
    }

    @Transactional
    public List<ResourceResponseDto> upload(Long userId, String path, List<MultipartFile> objects) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(path, "Path must not be null");
        Objects.requireNonNull(objects, "Objects must not be null");

        String normalizedPath = normalizeDirectoryPath(path);

        Resource uploadDirectory;
        String[] pathSegments = normalizedPath.split("/");
        if (pathSegments.length == 0) {
            uploadDirectory = null;
        } else {
            uploadDirectory = resourceRepository.findResource(userId, pathSegments)
                    .filter(resource -> resource.getType() == ResourceType.DIRECTORY)
                    .orElseThrow(() -> new ResourceNotFoundException("Resource '%s' not found".formatted(normalizedPath)));
        }

        String userPrefix = "user-%d-files/".formatted(userId);
        List<Resource> resources = new ArrayList<>();
        List<String> objectKeys = new ArrayList<>();
        for (MultipartFile object : objects) {
            String objectKey = userPrefix + UUID.randomUUID();
            String relativePath = object.getOriginalFilename();
            Long size = object.getSize();

            String[] relativePathSegments = relativePath.split("/");
            String[] parentPathSegments = Arrays.copyOf(relativePathSegments, relativePathSegments.length - 1);
            String resourceName = relativePathSegments[relativePathSegments.length - 1];
            Resource parentDirectory = resolveOrCreateParentDirectory(userId, uploadDirectory, parentPathSegments);

            try {
                Resource currentResource = resourceRepository.save(new Resource(
                        resourceName,
                        ResourceType.FILE,
                        size,
                        parentDirectory,
                        userId,
                        objectKey
                ));
                resources.add(currentResource);
            } catch (DataIntegrityViolationException e) {
                s3Repository.removeObjects(bucketName, objectKeys);
                if (DatabaseExceptionUtils.isUniqueViolation(e)) {
                    // TODO: для корня кривовато выводит - есть слеш в начале
                    throw new ResourceAlreadyExistsException("Resource '%s' already exists".formatted(normalizedPath + relativePath));
                }
                throw e;
            }

            try (InputStream inputStream = object.getInputStream()) {
                objectKeys.add(objectKey);
                s3Repository.putObject(bucketName, objectKey, inputStream, size);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        return mapper.toDtoList(resources, resolvePathsByParentId(resources));
    }

    @Transactional
    public void delete(Long userId, String path) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(path, "Path must not be null");

        String[] pathSegments = path.split("/");
        if (pathSegments.length == 0) {
            throw new InvalidResourcePathException("Path '%s' has an invalid format".formatted(path));
        }

        Resource resource = resourceRepository.findResource(userId, pathSegments)
                .orElseThrow(() -> new ResourceNotFoundException("Resource '%s' not found".formatted(path)));

        if (resource.getType() == ResourceType.FILE) {
            String objectKey = resource.getObjectKey();
            resourceRepository.delete(resource);
            s3Repository.removeObject(bucketName, objectKey);
            return;
        }

        List<String> objectKeys = resourceRepository.findSubtreeObjectKeys(userId, resource.getId());
        resourceRepository.delete(resource);
        s3Repository.removeObjects(bucketName, objectKeys);
    }

    @Transactional(readOnly = true)
    public ResourceDownloadResponseDto download(Long userId, String path) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(path, "Path must not be null");

        String[] pathSegments = path.split("/");
        if (pathSegments.length == 0) {
            throw new InvalidResourcePathException("Path '%s' has an invalid format".formatted(path));
        }

        Resource resource = resourceRepository.findResource(userId, pathSegments)
                .orElseThrow(() -> new ResourceNotFoundException("Resource '%s' not found".formatted(path)));

        if (resource.getType() == ResourceType.FILE) {
            InputStream stream = s3Repository.getObject(bucketName, resource.getObjectKey());
            return new ResourceDownloadResponseDto(
                    resource.getName(),
                    new InputStreamResource(stream)
            );
        }

        Path tempZip;
        List<Resource> subtreeResources = resourceRepository.findSubtreeResources(userId, resource.getId());
        Map<Long, String> prefixes = new HashMap<>();
        try {
            tempZip = Files.createTempFile("archive-", ".zip");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tempZip))) {
            prefixes.put(resource.getId(), resource.getName() + "/");
            ZipEntry entry = new ZipEntry(resource.getName() + "/");
            zos.putNextEntry(entry);
            zos.closeEntry();

            for (Resource subtreeResource : subtreeResources) {
                if (subtreeResource.getType() == ResourceType.FILE) {
                    try (InputStream stream = s3Repository.getObject(bucketName, subtreeResource.getObjectKey())) {
                        entry = new ZipEntry(prefixes.get(subtreeResource.getParent().getId()) + subtreeResource.getName());
                        zos.putNextEntry(entry);
                        stream.transferTo(zos);
                        zos.closeEntry();
                    }
                } else {
                    prefixes.put(subtreeResource.getId(), prefixes.get(subtreeResource.getParent().getId()) + subtreeResource.getName() + "/");
                    entry = new ZipEntry(prefixes.get(subtreeResource.getParent().getId()) + subtreeResource.getName() + "/");
                    zos.putNextEntry(entry);
                    zos.closeEntry();
                }
            }
        } catch (IOException e) {
            try {
                Files.delete(tempZip);
            } catch (IOException ex) {
                throw new RuntimeException(ex);
            }
            throw new RuntimeException(e);
        }

        InputStream stream;
        try {
            stream = Files.newInputStream(tempZip, StandardOpenOption.DELETE_ON_CLOSE);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        return new ResourceDownloadResponseDto(
                resource.getName() + ".zip",
                new InputStreamResource(stream)
        );
    }

    private String normalizeDirectoryPath(String path) {
        if (!path.endsWith("/")) {
            path += "/";
        }
        return path;
    }

    private Map<Long, String> resolvePathsByParentId(List<Resource> resources) {
        Map<Long, String> pathsByParentId = new HashMap<>();

        for (Resource resource : resources) {
            if (resource.getParent() == null || pathsByParentId.containsKey(resource.getParent().getId())) {
                continue;
            }

            List<String> segments = new ArrayList<>();
            Resource parent = resource.getParent();
            while (parent != null) {
                segments.add(parent.getName());
                parent = parent.getParent();
            }

            String path = String.join("/", segments.reversed()) + "/";
            pathsByParentId.put(resource.getParent().getId(), path);
        }

        return pathsByParentId;
    }

    private boolean isSubpathIgnoreCase(String[] parentPathSegments, String[] targetPathSegments) {
        if (parentPathSegments.length >= targetPathSegments.length) {
            return false;
        }

        for (int i = 0; i < parentPathSegments.length; i++) {
            if (!parentPathSegments[i].equalsIgnoreCase(targetPathSegments[i])) {
                return false;
            }
        }

        return true;
    }

    private Resource resolveOrCreateParentDirectory(Long userId, Resource baseDirectory, String[] targetPathSegments) {
        List<String> currentPathSegments = new ArrayList<>();
        Resource parentDirectory = baseDirectory;
        for (String pathSegment : targetPathSegments) {
            currentPathSegments.add(pathSegment);

            Resource existingResource = resourceRepository.findResourceByUserIdAndParentIdAndNameIgnoreCase(
                            userId,
                            parentDirectory == null ? null : parentDirectory.getId(),
                            pathSegment)
                    .orElse(null);
            if (existingResource == null) {
                parentDirectory = resourceRepository.save(new Resource(pathSegment, ResourceType.DIRECTORY, null, parentDirectory, userId, null));
            } else if (existingResource.getType() != ResourceType.DIRECTORY) {
                // TODO: после добавления baseDirectory ошибка выводит некорректную директорию, нужно склеить с директориями из baseDirectory
                throw new InvalidResourcePathException("Resource '%s' is not a directory".formatted(String.join("/", currentPathSegments)));
            } else {
                parentDirectory = existingResource;
            }
        }

        return parentDirectory;
    }
}
