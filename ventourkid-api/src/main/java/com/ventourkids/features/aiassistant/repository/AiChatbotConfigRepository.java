package com.ventourkids.features.aiassistant.repository;

import com.ventourkids.features.aiassistant.entity.AiChatbotConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AiChatbotConfigRepository extends JpaRepository<AiChatbotConfig, UUID> {
}
