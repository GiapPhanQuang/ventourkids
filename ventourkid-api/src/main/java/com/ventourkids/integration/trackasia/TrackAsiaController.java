package com.ventourkids.integration.trackasia;

import com.ventourkids.common.api.ApiResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Validated
@RestController
@RequestMapping("/api/v1/trackasia/place")
public class TrackAsiaController {

    private final TrackAsiaClient trackAsiaClient;

    public TrackAsiaController(TrackAsiaClient trackAsiaClient) {
        this.trackAsiaClient = trackAsiaClient;
    }

    @GetMapping("/autocomplete")
    @PreAuthorize("hasAuthority('DESTINATION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> autocomplete(
            @RequestParam @NotBlank @Size(max = 200) String input,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(ApiResponse.success(
                "TrackAsia autocomplete retrieved successfully",
                trackAsiaClient.autocomplete(input, size)));
    }

    @GetMapping("/details")
    @PreAuthorize("hasAuthority('DESTINATION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> details(
            @RequestParam("place_id") @NotBlank @Size(max = 200) String placeId) {
        return ResponseEntity.ok(ApiResponse.success(
                "TrackAsia place detail retrieved successfully",
                trackAsiaClient.details(placeId)));
    }
}
