package com.ventourkids.management.blog.repository;

import com.ventourkids.management.blog.entity.BlogMediaAsset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BlogMediaAssetRepository extends JpaRepository<BlogMediaAsset, UUID> {
}
