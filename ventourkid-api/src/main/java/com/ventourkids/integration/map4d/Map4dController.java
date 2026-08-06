package com.ventourkids.integration.map4d;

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
@RequestMapping("/api/v1/map4d/place")
public class Map4dController {

    private final Map4dClient map4dClient;

    public Map4dController(Map4dClient map4dClient) {
        this.map4dClient = map4dClient;
    }

    @GetMapping("/autocomplete")
    @PreAuthorize("hasAnyAuthority('DESTINATION_MANAGE', 'OPERATIONPLAN_MANAGE', 'BOOKING_MANAGE', 'SCHOOL_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> autocomplete(
            @RequestParam @NotBlank @Size(max = 200) String input,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(ApiResponse.success(
                "Map4D autocomplete retrieved successfully",
                map4dClient.autocomplete(input, size)));
    }

    @GetMapping("/details")
    @PreAuthorize("hasAnyAuthority('DESTINATION_MANAGE', 'OPERATIONPLAN_MANAGE', 'BOOKING_MANAGE', 'SCHOOL_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> details(
            @RequestParam("place_id") @NotBlank @Size(max = 200) String placeId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Map4D place detail retrieved successfully",
                map4dClient.details(placeId)));
    }
}
