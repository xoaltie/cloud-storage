package com.github.xoaltie.cloudstorage.repository;

import com.github.xoaltie.cloudstorage.entity.Resource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ResourceRepository extends JpaRepository<Resource, Long> {
    String FIND_RESOURCE_QUERY = """
            WITH RECURSIVE
                path_segments AS
                        (SELECT CAST(:pathSegments AS text[]) AS segments),
                path_nodes AS
                    (SELECT r.id, r.type, 1 AS depth
                     FROM resources r
                     WHERE r.user_id = :userId
                       AND r.parent_id IS NULL
                       AND LOWER(r.name) = (SELECT LOWER(ps.segments[1]) FROM path_segments ps)
                     UNION ALL
                     SELECT r.id, r.type, pn.depth + 1
                     FROM resources r
                              JOIN path_nodes pn ON r.parent_id = pn.id
                     WHERE r.user_id = :userId
                       AND LOWER(r.name) = (SELECT LOWER(ps.segments[pn.depth + 1]) FROM path_segments ps))
            SELECT r.id, r.name, r.type, r.size, r.parent_id, r.user_id, r.object_key
            FROM resources r
                     JOIN path_nodes pn ON r.id = pn.id
                     CROSS JOIN path_segments ps
            WHERE r.user_id = :userId
              AND pn.depth = cardinality(ps.segments)
            """;
    String FIND_SUBTREE_OBJECT_KEYS_QUERY = """
            WITH RECURSIVE subtree_nodes AS
                               (SELECT r.id
                                FROM resources r
                                WHERE r.user_id = :userId
                                  AND r.id = :rootId
                                UNION ALL
                                SELECT r.id
                                FROM resources r
                                         JOIN subtree_nodes sn ON r.parent_id = sn.id
                                WHERE r.user_id = :userId)
            SELECT r.object_key
            FROM resources r
                     JOIN subtree_nodes sn
                          ON r.id = sn.id
            WHERE r.user_id = :userId
              AND r.object_key IS NOT NULL
            """;
    String FIND_SUBTREE_QUERY = """
            WITH RECURSIVE subtree_nodes AS
                               (SELECT r.id, 1 AS depth
                                FROM resources r
                                WHERE r.user_id = :userId
                                  AND r.parent_id = :rootId
                                UNION ALL
                                SELECT r.id, sn.depth + 1
                                FROM resources r
                                         JOIN subtree_nodes sn ON r.parent_id = sn.id
                                WHERE r.user_id = :userId)
            SELECT r.id, r.name, r.type, r.size, r.parent_id, r.user_id, r.object_key
            FROM resources r
                     JOIN subtree_nodes sn
                          ON r.id = sn.id
            WHERE r.user_id = :userId
            ORDER BY sn.depth
            """;

    @NativeQuery(value = FIND_RESOURCE_QUERY)
    Optional<Resource> findResource(@Param("userId") Long userId, @Param("pathSegments") String[] pathSegments);

    @NativeQuery(value = FIND_SUBTREE_OBJECT_KEYS_QUERY)
    List<String> findSubtreeObjectKeys(@Param("userId") Long userId, @Param("rootId") Long rootId);

    @NativeQuery(value = FIND_SUBTREE_QUERY)
    List<Resource> findSubtreeResources(@Param("userId") Long userId, @Param("rootId") Long rootId);

    Optional<Resource> findResourceByUserIdAndParentIdAndNameIgnoreCase(Long userId, Long parentId, String name);

    List<Resource> findDirectChildrenByUserIdAndParentIsNull(Long userId);

    List<Resource> findDirectChildrenByUserIdAndParentId(Long userId, Long parentId);

    List<Resource> findResourcesByUserIdAndNameContainingIgnoreCase(Long userId, String name);
}
