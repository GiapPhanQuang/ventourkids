package com.ventourkids.features.booking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.integration.openai.OpenAiChatClient;
import com.ventourkids.integration.openai.OpenAiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class ContractAmountOcrServiceTest {

    @Mock OpenAiChatClient openAiChatClient;

    private ContractAmountOcrService service;

    @BeforeEach
    void setUp() {
        OpenAiProperties properties = new OpenAiProperties("sk-test", "https://api.openai.com",
                "text-embedding-3-small", "gpt-4o-mini", 60);
        service = new ContractAmountOcrService(openAiChatClient, properties, new ObjectMapper());
    }

    @Test
    void parseResult_readsJsonAmounts() {
        ContractAmountOcrService.ExtractionResult result = service.parseResult(
                "{\"totalAmount\":15000000,\"depositAmount\":4500000,\"currency\":\"VND\",\"confidence\":0.91}",
                "TEXT");

        assertThat(result.totalAmount()).isEqualByComparingTo("15000000");
        assertThat(result.depositAmount()).isEqualByComparingTo("4500000");
        assertThat(result.currency()).isEqualTo("VND");
        assertThat(result.confidence()).isEqualByComparingTo("0.91");
    }

    @Test
    void parseResult_unwrapsMarkdownFence() {
        ContractAmountOcrService.ExtractionResult result = service.parseResult(
                "```json\n{\"totalAmount\":1000,\"depositAmount\":null,\"currency\":\"VND\",\"confidence\":0.4}\n```",
                "VISION");

        assertThat(result.totalAmount()).isEqualByComparingTo(BigDecimal.valueOf(1000));
        assertThat(result.depositAmount()).isNull();
    }
}
