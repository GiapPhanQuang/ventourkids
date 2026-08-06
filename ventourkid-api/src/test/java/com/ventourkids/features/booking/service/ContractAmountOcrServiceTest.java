package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.config.ContractOcrProperties;
import com.ventourkids.integration.vietocr.VietOcrClient;
import com.ventourkids.integration.vietocr.VietOcrExtractAmountsResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ContractAmountOcrServiceTest {

    @Mock VietOcrClient vietOcrClient;

    private ContractAmountOcrService service;

    @BeforeEach
    void setUp() {
        ContractOcrProperties properties = new ContractOcrProperties(
                "vietocr",
                "http://localhost:8089",
                "http://vietocr:8089",
                "",
                "",
                120,
                2,
                80,
                144f);
        service = new ContractAmountOcrService(properties, vietOcrClient);
    }

    @Test
    void mapResponse_readsVietOcrPayload() {
        VietOcrExtractAmountsResponse response = new VietOcrExtractAmountsResponse(
                "vietocr",
                "TEXT",
                new BigDecimal("15000000"),
                new BigDecimal("4500000"),
                "VND",
                new BigDecimal("0.91"),
                "tổng giá trị 15.000.000",
                0,
                Map.of("proposalTotal", 15000000),
                List.of("total_keyword:tổng giá trị"));

        ContractAmountOcrService.ExtractionResult result = service.mapResponse(
                response,
                new BigDecimal("15000000"),
                new BigDecimal("4500000"));

        assertThat(result.totalAmount()).isEqualByComparingTo("15000000");
        assertThat(result.depositAmount()).isEqualByComparingTo("4500000");
        assertThat(result.currency()).isEqualTo("VND");
        assertThat(result.confidence()).isEqualByComparingTo("0.91");
        assertThat(result.rawJson()).containsEntry("engine", "vietocr");
    }

    @Test
    void extract_whenEngineOff_returnsProposalWithoutCallingClient() {
        ContractOcrProperties offProperties = new ContractOcrProperties(
                "off", "", "", "", "", 120, 2, 80, 144f);
        ContractAmountOcrService offService = new ContractAmountOcrService(offProperties, vietOcrClient);

        ContractAmountOcrService.ExtractionResult result = offService.extract(
                new byte[] {1, 2, 3},
                new BigDecimal("10000000"),
                new BigDecimal("2000000"));

        assertThat(result.totalAmount()).isEqualByComparingTo("10000000");
        assertThat(result.depositAmount()).isEqualByComparingTo("2000000");
        assertThat(result.rawJson()).containsEntry("engine", "off");
        verify(vietOcrClient, never()).extractAmounts(any(), any(), any(), any());
    }
}
