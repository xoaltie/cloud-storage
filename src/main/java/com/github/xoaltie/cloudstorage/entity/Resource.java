package com.github.xoaltie.cloudstorage.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "resources")
@Getter
@Setter
@BatchSize(size = 50)
public class Resource {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ResourceType type;

    private Long size;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Resource parent;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "object_key", unique = true)
    private String objectKey;

    protected Resource() {
    }

    public Resource(String name, ResourceType type, Long size, Resource parent, Long userId, String objectKey) {
        this.name = name;
        this.type = type;
        this.size = size;
        this.parent = parent;
        this.userId = userId;
        this.objectKey = objectKey;
    }
}
