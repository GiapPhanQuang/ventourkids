package com.ventourkids.features.aiassistant.repository;

import com.ventourkids.features.aiassistant.entity.AiChatQueryLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AiChatQueryLogRepository extends JpaRepository<AiChatQueryLog, UUID> {
}
