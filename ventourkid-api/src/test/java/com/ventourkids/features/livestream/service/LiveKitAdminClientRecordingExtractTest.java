package com.ventourkids.features.livestream.service;

import livekit.LivekitEgress;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("LiveKitAdminClient.extractRecordingObjectKey")
class LiveKitAdminClientRecordingExtractTest {

    @Test
    @DisplayName("LiveKit Cloud: fileResults rỗng → lấy location từ result.file deprecated")
    void extractsDeprecatedFileLocationWhenFileResultsEmpty() {
        LivekitEgress.FileInfo file = LivekitEgress.FileInfo.newBuilder()
                .setFilename("recordings/tour/v/c/1.mp4")
                .setLocation("s3://test-bucket/recordings/tour/v/c/1.mp4")
                .build();
        LivekitEgress.EgressInfo info = LivekitEgress.EgressInfo.newBuilder()
                .setEgressId("EG_1")
                .setStatus(LivekitEgress.EgressStatus.EGRESS_COMPLETE)
                .setFile(file)
                .build();

        assertThat(info.getFileResultsCount()).isZero();
        assertThat(LiveKitAdminClient.extractRecordingObjectKey(info))
                .contains("s3://test-bucket/recordings/tour/v/c/1.mp4");
    }

    @Test
    @DisplayName("fileResults.filename được dùng khi không có location")
    void extractsFileResultsFilename() {
        LivekitEgress.FileInfo file = LivekitEgress.FileInfo.newBuilder()
                .setFilename("recordings/tour/v/c/2.mp4")
                .build();
        LivekitEgress.EgressInfo info = LivekitEgress.EgressInfo.newBuilder()
                .setEgressId("EG_2")
                .setStatus(LivekitEgress.EgressStatus.EGRESS_COMPLETE)
                .addFileResults(file)
                .build();

        assertThat(LiveKitAdminClient.extractRecordingObjectKey(info))
                .contains("recordings/tour/v/c/2.mp4");
    }

    @Test
    @DisplayName("Không có file nào → empty")
    void emptyWhenNoFileInfo() {
        LivekitEgress.EgressInfo info = LivekitEgress.EgressInfo.newBuilder()
                .setEgressId("EG_3")
                .setStatus(LivekitEgress.EgressStatus.EGRESS_COMPLETE)
                .build();

        assertThat(LiveKitAdminClient.extractRecordingObjectKey(info)).isEmpty();
    }
}
