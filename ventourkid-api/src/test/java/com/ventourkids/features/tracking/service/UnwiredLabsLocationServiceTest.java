package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.config.UnwiredLabsProperties;
import com.ventourkids.features.tracking.dto.TelemetryDto.TelemetryIngestRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Unit test cho {@link UnwiredLabsLocationService} — nhánh không gọi HTTP (disabled / thiếu cell fields).
 * (Nhánh gọi Unwired Labs thật thuộc integration test, không unit ở đây.)
 */
@ExtendWith(MockitoExtension.class)
class UnwiredLabsLocationServiceTest {

    @Mock
    private RestClient.Builder restClientBuilder;

    @Test
    void locate_disabled_returnsEmptyWithoutHttp() {
        UnwiredLabsProperties props = new UnwiredLabsProperties(false, "tok", "https://x", 10);
        UnwiredLabsLocationService service = new UnwiredLabsLocationService(props, restClientBuilder);

        assertThat(service.locate(TelemetryIngestRequest.builder().deviceCode("D1").build())).isEmpty();
        verifyNoInteractions(restClientBuilder);
    }

    @Test
    void locate_missingCellFields_returnsEmptyWithoutHttp() {
        UnwiredLabsProperties props = new UnwiredLabsProperties(true, "tok", "https://x", 10);
        UnwiredLabsLocationService service = new UnwiredLabsLocationService(props, restClientBuilder);

        // enabled + token có, nhưng thiếu mcc/mnc/tac/cid → không đủ để tra cứu
        assertThat(service.locate(TelemetryIngestRequest.builder().deviceCode("D1").build())).isEmpty();
        verifyNoInteractions(restClientBuilder);
    }

    @Test
    void locate_noToken_returnsEmpty() {
        UnwiredLabsProperties props = new UnwiredLabsProperties(true, "  ", "https://x", 10);
        UnwiredLabsLocationService service = new UnwiredLabsLocationService(props, restClientBuilder);

        assertThat(service.locate(TelemetryIngestRequest.builder()
                .deviceCode("D1").cellMcc(452).cellMnc(2).cellTac(1L).cellId(1L).build())).isEmpty();
        verifyNoInteractions(restClientBuilder);
    }
}
