package com.ventourkids.features.media.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HttpInsightFaceClientTest {

    @Test
    void resolveBaseUrlsKeepsConfiguredDockerAndLocalFallbacks() {
        List<String> urls = HttpInsightFaceClient.resolveBaseUrls(
                " http://localhost:8088/ ",
                "http://insightface:8088",
                "http://host.docker.internal:8088, http://localhost:8088/");

        assertThat(urls)
                .containsExactly(
                        "http://localhost:8088",
                        "http://insightface:8088",
                        "http://host.docker.internal:8088");
    }

    @Test
    void resolveBaseUrlsCanUseDockerDefaultsWhenLocalBaseUrlIsEmpty() {
        List<String> urls = HttpInsightFaceClient.resolveBaseUrls(
                "",
                "http://insightface:8088",
                "http://host.docker.internal:8088,http://localhost:8088");

        assertThat(urls)
                .containsExactly(
                        "http://insightface:8088",
                        "http://host.docker.internal:8088",
                        "http://localhost:8088");
    }
}
