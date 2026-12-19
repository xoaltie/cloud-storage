package com.github.xoaltie.cloudstorage.service;

import com.github.xoaltie.cloudstorage.dto.response.ResourceResponseDto;
import com.github.xoaltie.cloudstorage.entity.Resource;
import com.github.xoaltie.cloudstorage.entity.ResourceType;
import com.github.xoaltie.cloudstorage.exception.InvalidResourcePathException;
import com.github.xoaltie.cloudstorage.exception.ResourceAlreadyExistsException;
import com.github.xoaltie.cloudstorage.exception.ResourceNotFoundException;
import com.github.xoaltie.cloudstorage.mapper.ResourceMapper;
import com.github.xoaltie.cloudstorage.repository.ResourceRepository;
import com.github.xoaltie.cloudstorage.util.DatabaseExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class ResourceService {
    private final ResourceRepository resourceRepository;
    private final ResourceMapper mapper;

    public ResourceService(ResourceRepository resourceRepository, ResourceMapper mapper) {
        this.resourceRepository = resourceRepository;
        this.mapper = mapper;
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
                    userId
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
    public ResourceResponseDto move(Long userId, String from, String to) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(from, "From path must not be null");
        Objects.requireNonNull(to, "To path must not be null");

        String[] fromPathSegments = from.split("/");
        if (fromPathSegments.length == 0) {
            throw new InvalidResourcePathException("Path '%s' has an invalid format".formatted(from));
        }
        String[] toPathSegments = to.split("/");
        if (toPathSegments.length == 0) {
            throw new InvalidResourcePathException("Path '%s' has an invalid format".formatted(to));
        }

        Resource fromResource = resourceRepository.findResource(userId, fromPathSegments)
                .orElseThrow(() -> new ResourceNotFoundException("Resource '%s' not found".formatted(from)));

        if (fromResource.getType() == ResourceType.DIRECTORY
                && isSubpathIgnoreCase(fromPathSegments, toPathSegments)) {
            throw new InvalidResourcePathException("Directory '%s' cannot be moved into its own subdirectory '%s'".formatted(from, to));
        }

        String[] parentToPathSegments = Arrays.copyOf(toPathSegments, toPathSegments.length - 1);
        String newName = toPathSegments[toPathSegments.length - 1];

        Resource parentResource = resolveOrCreateParentDirectory(userId, null, parentToPathSegments);

        try {
            fromResource.setName(newName);
            fromResource.setParent(parentResource);
            resourceRepository.flush();
        } catch (DataIntegrityViolationException e) {
            if (DatabaseExceptionUtils.isUniqueViolation(e)) {
                throw new ResourceAlreadyExistsException("Resource '%s' already exists".formatted(to));
            }
            throw e;
        }

        return mapper.toDto(fromResource, resolvePathsByParentId(List.of(fromResource)));
    }

    @Transactional
    public List<ResourceResponseDto> upload(Long userId, String path, List<MultipartFile> objects) {
        Objects.requireNonNull(userId, "User id must not be null");
        Objects.requireNonNull(path, "Path must not be null");
        Objects.requireNonNull(objects, "Objects must not be null");

        // ограничения в первую очередь выставлены на уровне бд, соответственно считаю правильным сначала вставить метаданные в postgres
        // если вываливается ошибка - сразу прекращаем дальнейшие операции
        // если все ок -

        return null;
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

    private Resource resolveOrCreateParentDirectory(Long userId, Resource sourceResource, String[] parentToPathSegments) {
        List<String> parentPathSegments = new ArrayList<>();
        Resource parentResource = sourceResource;
        for (String pathSegment : parentToPathSegments) {
            parentPathSegments.add(pathSegment);

            Resource existingResource = resourceRepository.findResourceByUserIdAndParentIdAndNameIgnoreCase(
                            userId,
                            parentResource == null ? null : parentResource.getId(),
                            pathSegment)
                    .orElse(null);
            if (existingResource == null) {
                parentResource = resourceRepository.save(new Resource(pathSegment, ResourceType.DIRECTORY, null, parentResource, userId));
            } else if (existingResource.getType() != ResourceType.DIRECTORY) {
                throw new InvalidResourcePathException("Resource '%s' is not a directory".formatted(String.join("/", parentPathSegments)));
            } else {
                parentResource = existingResource;
            }
        }

        return parentResource;
    }
}
