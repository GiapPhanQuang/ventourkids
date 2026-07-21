package com.ventourkids.features.aiassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeChunkAudienceCodecTest {

    private KnowledgeChunkAudienceCodec codec;

    @BeforeEach
    void setUp() {
        codec = new KnowledgeChunkAudienceCodec(new ObjectMapper());
    }

    @Test
    void decode_allToken_expandsToDefaultAudiences() {
        assertThat(codec.decode("ALL"))
                .containsExactly("guest", "parent", "school_representative");
        assertThat(codec.decode(" all "))
                .containsExactly("guest", "parent", "school_representative");
    }

    @Test
    void decode_jsonArray_parsesAudienceList() {
        assertThat(codec.decode("[\"guest\",\"parent\"]"))
                .containsExactly("guest", "parent");
    }

    @Test
    void decode_jsonArrayWithAll_expandsToDefaultAudiences() {
        assertThat(codec.decode("[\"ALL\"]"))
                .containsExactly("guest", "parent", "school_representative");
    }

    @Test
    void decode_singleAudience_normalizesCase() {
        assertThat(codec.decode("Parent"))
                .containsExactly("parent");
    }

    @Test
    void decode_blank_defaultsToGuest() {
        assertThat(codec.decode("")).containsExactly("guest");
        assertThat(codec.decode(null)).containsExactly("guest");
    }

    @Test
    void encode_writesNormalizedJsonArray() {
        assertThat(codec.encode(List.of("PARENT", "guest")))
                .isEqualTo("[\"parent\",\"guest\"]");
    }

    @Test
    void encode_allAudience_writesExpandedList() {
        assertThat(codec.encode(List.of("ALL")))
                .isEqualTo("[\"guest\",\"parent\",\"school_representative\"]");
    }
}
