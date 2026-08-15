package com.ventourkids.features.livestream.service;

import com.ventourkids.common.exception.AppException;
import io.livekit.server.EgressServiceClient;
import io.livekit.server.RoomServiceClient;
import livekit.LivekitEgress;
import livekit.LivekitModels;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import retrofit2.Response;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Thin wrapper around the official LiveKit Server SDK (OkHttp + protobuf).
 * Works with both LiveKit Cloud and self-hosted LiveKit.
 */
@Component
public class LiveKitAdminClient {

    private static final Logger log = LoggerFactory.getLogger(LiveKitAdminClient.class);
    private static final int EGRESS_MAX_ATTEMPTS = 4;
    private static final long EGRESS_RETRY_BASE_MS = 2_000L;

    private final RoomServiceClient roomServiceClient;
    private final EgressServiceClient egressServiceClient;
    private final String serverUrl;

    public LiveKitAdminClient(
            RoomServiceClient roomServiceClient,
            EgressServiceClient egressServiceClient,
            @Value("${livekit.server-url}") String serverUrl) {
        this.roomServiceClient = roomServiceClient;
        this.egressServiceClient = egressServiceClient;
        this.serverUrl = serverUrl;
        log.info("[LiveKit] Admin API target: {}", serverUrl);
    }

    public String getServerUrl() {
        return serverUrl;
    }

    public void createRoom(String roomName) {
        try {
            Response<LivekitModels.Room> response = roomServiceClient
                    .createRoom(roomName, 300, 1001, null, null, null, null, null, null)
                    .execute();
            if (!response.isSuccessful()) {
                throw new AppException("LIV-005",
                        "Failed to create LiveKit room: HTTP " + response.code(),
                        HttpStatus.INTERNAL_SERVER_ERROR);
            }
            log.info("[LiveKit] Created room: {}", roomName);
        } catch (IOException exception) {
            throw new AppException("LIV-005",
                    "Failed to create LiveKit room: " + exception.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    public void deleteRoom(String roomName) {
        try {
            Response<Void> response = roomServiceClient.deleteRoom(roomName).execute();
            if (!response.isSuccessful()) {
                throw new IOException("HTTP " + response.code());
            }
            log.info("[LiveKit] Deleted room: {}", roomName);
        } catch (IOException exception) {
            throw new AppException("LIV-005",
                    "Failed to delete LiveKit room: " + exception.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    public boolean isRoomActive(String roomName) {
        try {
            Response<List<LivekitModels.Room>> response = roomServiceClient
                    .listRooms(List.of(roomName))
                    .execute();
            if (!response.isSuccessful() || response.body() == null) {
                return false;
            }
            return !response.body().isEmpty();
        } catch (IOException exception) {
            log.warn("[LiveKit] Failed to list room '{}': {}", roomName, exception.getMessage());
            return false;
        }
    }

    /**
     * @return LiveKit egress id (EG_...) or a placeholder when recording cannot start.
     */
    public String startRoomCompositeEgress(
            String roomName,
            String s3Key,
            String awsAccessKey,
            String awsSecretKey,
            String awsRegion,
            String awsBucketName) {
        if (!isAwsConfigured(awsAccessKey, awsSecretKey, awsRegion, awsBucketName)) {
            log.error("[LiveKit] AWS S3 credentials are not configured — set AWS_ACCESS_KEY, AWS_SECRET_KEY, "
                    + "AWS_REGION and AWS_BUCKET_NAME in .env. Recording will not be saved to S3.");
            return placeholderEgressId();
        }
        try {
            LivekitEgress.S3Upload s3Upload = LivekitEgress.S3Upload.newBuilder()
                    .setAccessKey(awsAccessKey)
                    .setSecret(awsSecretKey)
                    .setRegion(awsRegion)
                    .setBucket(awsBucketName)
                    .build();

            LivekitEgress.EncodedFileOutput fileOutput = LivekitEgress.EncodedFileOutput.newBuilder()
                    .setFileType(LivekitEgress.EncodedFileType.MP4)
                    .setFilepath(s3Key)
                    .setDisableManifest(true)
                    .setS3(s3Upload)
                    .build();

            for (int attempt = 1; attempt <= EGRESS_MAX_ATTEMPTS; attempt++) {
                Response<LivekitEgress.EgressInfo> response = egressServiceClient
                        .startRoomCompositeEgress(roomName, fileOutput)
                        .execute();

                if (response.isSuccessful() && response.body() != null) {
                    String egressId = response.body().getEgressId();
                    log.info("[LiveKit] Started egress {} for room {}", egressId, roomName);
                    return egressId;
                }

                int statusCode = response.code();
                String errorBody = readErrorBody(response);
                if (statusCode == 429 && attempt < EGRESS_MAX_ATTEMPTS) {
                    long delayMs = retryDelayMs(response, attempt);
                    log.warn("[LiveKit] Egress rate limited (HTTP 429) for room {} — retry {}/{} in {}ms. {}",
                            roomName, attempt, EGRESS_MAX_ATTEMPTS, delayMs, errorBody);
                    Thread.sleep(delayMs);
                    continue;
                }

                log.error("[LiveKit] Egress start failed for room {} — HTTP {}. {}. Recording will not be saved to S3.",
                        roomName, statusCode, errorBody);
                return placeholderEgressId();
            }

            return placeholderEgressId();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            log.error("[LiveKit] Egress start interrupted for room {}", roomName);
            return placeholderEgressId();
        } catch (IOException exception) {
            log.error("[LiveKit] Egress start failed for room {} — {}. Recording will not be saved to S3.",
                    roomName, exception.getMessage());
            return placeholderEgressId();
        } catch (RuntimeException exception) {
            log.error("[LiveKit] Egress start failed for room {} — {}. Recording will not be saved to S3.",
                    roomName, exception.getMessage());
            return placeholderEgressId();
        }
    }

    private static String readErrorBody(Response<?> response) {
        if (response.errorBody() == null) {
            return "no error body";
        }
        try {
            return response.errorBody().string();
        } catch (IOException exception) {
            return "failed to read error body: " + exception.getMessage();
        }
    }

    private static long retryDelayMs(Response<?> response, int attempt) {
        String retryAfter = response.headers().get("Retry-After");
        if (retryAfter != null) {
            try {
                return Long.parseLong(retryAfter.trim()) * 1_000L;
            } catch (NumberFormatException ignored) {
                // fall through to exponential backoff
            }
        }
        return EGRESS_RETRY_BASE_MS * (1L << (attempt - 1));
    }

    private static boolean isAwsConfigured(
            String awsAccessKey,
            String awsSecretKey,
            String awsRegion,
            String awsBucketName) {
        return isPresent(awsAccessKey)
                && isPresent(awsSecretKey)
                && isPresent(awsRegion)
                && isPresent(awsBucketName);
    }

    private static boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }

    public void stopEgress(String egressId) {
        if (isPlaceholderEgressId(egressId)) {
            log.warn("[LiveKit] Skipping egress stop — recording was never started ({})", egressId);
            return;
        }
        try {
            Response<LivekitEgress.EgressInfo> response = egressServiceClient.stopEgress(egressId).execute();
            if (!response.isSuccessful()) {
                log.warn("[LiveKit] Stop egress {} returned HTTP {}", egressId, response.code());
                return;
            }
            log.info("[LiveKit] Stopped egress {}", egressId);
        } catch (IOException exception) {
            log.warn("[LiveKit] Failed to stop egress {}: {}", egressId, exception.getMessage());
        }
    }

    public Optional<String> fetchCompletedEgressS3Key(String egressId) {
        return fetchCompletedEgressS3Key(egressId, null);
    }

    public Optional<String> fetchCompletedEgressS3Key(String egressId, String roomName) {
        EgressRecordingLookup lookup = lookupEgressRecording(egressId, roomName);
        return Optional.ofNullable(lookup.s3Key());
    }

    /**
     * Inspect LiveKit egress state for VOD finalization / status mapping.
     */
    public EgressRecordingLookup lookupEgressRecording(String egressId) {
        return lookupEgressRecording(egressId, null);
    }

    /**
     * Prefer lookup by egress id; if that is empty/pending, fall back to listing by room name.
     */
    public EgressRecordingLookup lookupEgressRecording(String egressId, String roomName) {
        if (isPlaceholderEgressId(egressId)) {
            return EgressRecordingLookup.placeholder();
        }
        EgressRecordingLookup byId = lookupByEgressId(egressId);
        if (byId.state() == EgressRecordingState.READY
                || byId.state() == EgressRecordingState.UNAVAILABLE
                || byId.state() == EgressRecordingState.PLACEHOLDER) {
            return byId;
        }
        if (roomName != null && !roomName.isBlank()) {
            EgressRecordingLookup byRoom = lookupLatestByRoom(roomName);
            if (byRoom.state() == EgressRecordingState.READY
                    || byRoom.state() == EgressRecordingState.UNAVAILABLE) {
                return byRoom;
            }
        }
        return byId;
    }

    private EgressRecordingLookup lookupByEgressId(String egressId) {
        if (egressId == null || egressId.isBlank()) {
            return EgressRecordingLookup.unavailable("missing egress id");
        }
        try {
            Response<List<LivekitEgress.EgressInfo>> response = egressServiceClient
                    .listEgress(null, egressId, null)
                    .execute();
            if (!response.isSuccessful() || response.body() == null || response.body().isEmpty()) {
                log.debug("[LiveKit] Egress {} list empty/unsuccessful (HTTP {})",
                        egressId, response.code());
                return EgressRecordingLookup.pending();
            }
            return fromEgressInfo(response.body().get(0));
        } catch (IOException exception) {
            log.warn("[LiveKit] Failed to fetch egress {}: {}", egressId, exception.getMessage());
            return EgressRecordingLookup.pending();
        }
    }

    private EgressRecordingLookup lookupLatestByRoom(String roomName) {
        try {
            Response<List<LivekitEgress.EgressInfo>> response = egressServiceClient
                    .listEgress(roomName, null, null)
                    .execute();
            if (!response.isSuccessful() || response.body() == null || response.body().isEmpty()) {
                log.debug("[LiveKit] Room {} egress list empty/unsuccessful (HTTP {})",
                        roomName, response.code());
                return EgressRecordingLookup.pending();
            }
            LivekitEgress.EgressInfo bestComplete = null;
            LivekitEgress.EgressInfo latest = null;
            for (LivekitEgress.EgressInfo info : response.body()) {
                latest = info;
                if (info.getStatus() == LivekitEgress.EgressStatus.EGRESS_COMPLETE) {
                    bestComplete = info;
                }
            }
            LivekitEgress.EgressInfo best = bestComplete != null ? bestComplete : latest;
            if (best == null) {
                return EgressRecordingLookup.pending();
            }
            log.info("[LiveKit] Fallback room {} → egress {}", roomName, best.getEgressId());
            return fromEgressInfo(best);
        } catch (IOException exception) {
            log.warn("[LiveKit] Failed to list egress for room {}: {}", roomName, exception.getMessage());
            return EgressRecordingLookup.pending();
        }
    }

    private EgressRecordingLookup fromEgressInfo(LivekitEgress.EgressInfo info) {
        LivekitEgress.EgressStatus status = info.getStatus();
        if (status == LivekitEgress.EgressStatus.EGRESS_FAILED
                || status == LivekitEgress.EgressStatus.EGRESS_ABORTED) {
            log.error("[LiveKit] Egress {} ended as {} — error={}",
                    info.getEgressId(), status, info.getError());
            return EgressRecordingLookup.unavailable(status.name() + ": " + info.getError());
        }
        if (status != LivekitEgress.EgressStatus.EGRESS_COMPLETE) {
            log.debug("[LiveKit] Egress {} still {} (fileResults={} hasDeprecatedFile={})",
                    info.getEgressId(), status, info.getFileResultsCount(), info.hasFile());
            return EgressRecordingLookup.pending();
        }
        Optional<String> recordingKey = extractRecordingObjectKey(info);
        if (recordingKey.isEmpty()) {
            log.warn("[LiveKit] Egress {} COMPLETE but no fileResults/file.location/filename "
                            + "(fileResults={} hasDeprecatedFile={})",
                    info.getEgressId(), info.getFileResultsCount(), info.hasFile());
            return EgressRecordingLookup.unavailable("COMPLETE without recording file info");
        }
        log.info("[LiveKit] Egress {} COMPLETE → {}", info.getEgressId(), recordingKey.get());
        return EgressRecordingLookup.ready(recordingKey.get(), info.getEgressId());
    }

    /**
     * LiveKit Cloud often leaves {@code fileResults} empty and only fills the deprecated
     * {@code result.file} oneof. Prefer {@code location} (S3 URI) then {@code filename}.
     */
    public static Optional<String> extractRecordingObjectKey(LivekitEgress.EgressInfo info) {
        if (info == null) {
            return Optional.empty();
        }
        List<LivekitEgress.FileInfo> files = new ArrayList<>(info.getFileResultsList());
        if (info.hasFile()) {
            files.add(info.getFile());
        }
        for (LivekitEgress.FileInfo file : files) {
            String location = file.getLocation();
            if (location != null && !location.isBlank()) {
                return Optional.of(location.trim());
            }
            String filename = file.getFilename();
            if (filename != null && !filename.isBlank()) {
                return Optional.of(filename.trim());
            }
        }
        return Optional.empty();
    }

    public static boolean isPlaceholderEgressId(String egressId) {
        return egressId != null && egressId.startsWith("egress-");
    }

    public enum EgressRecordingState {
        READY,
        PENDING,
        UNAVAILABLE,
        PLACEHOLDER
    }

    public record EgressRecordingLookup(EgressRecordingState state, String s3Key, String detail, String egressId) {
        public static EgressRecordingLookup ready(String s3Key) {
            return ready(s3Key, null);
        }

        public static EgressRecordingLookup ready(String s3Key, String egressId) {
            return new EgressRecordingLookup(EgressRecordingState.READY, s3Key, null, egressId);
        }

        public static EgressRecordingLookup pending() {
            return new EgressRecordingLookup(EgressRecordingState.PENDING, null, null, null);
        }

        public static EgressRecordingLookup unavailable(String detail) {
            return new EgressRecordingLookup(EgressRecordingState.UNAVAILABLE, null, detail, null);
        }

        public static EgressRecordingLookup placeholder() {
            return new EgressRecordingLookup(EgressRecordingState.PLACEHOLDER, null, "recording never started", null);
        }
    }

    private static String placeholderEgressId() {
        return "egress-" + java.util.UUID.randomUUID();
    }
}
