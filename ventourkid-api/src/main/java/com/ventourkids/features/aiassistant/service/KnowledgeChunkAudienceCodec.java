package com.ventourkids.features.aiassistant.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class KnowledgeChunkAudienceCodec {
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    public KnowledgeChunkAudienceCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String encode(List<String> audience) {
        try {
            return objectMapper.writeValueAsString(audience);
        } catch (JsonProcessingException exception) {
            throw new AppException("AI_KB_AUDIENCE_INVALID", "Invalid audience list", HttpStatus.BAD_REQUEST);
        }
    }

    public List<String> decode(String audienceJson) {
        if (audienceJson == null || audienceJson.isBlank()) {
            return List.of("guest");
        }
        try {
            return objectMapper.readValue(audienceJson, STRING_LIST);
        } catch (JsonProcessingException exception) {
            throw new AppException("AI_KB_AUDIENCE_INVALID", "Invalid audience JSON", HttpStatus.BAD_REQUEST);
        }
    }
}
