package com.ventourkids.management.transportsupplier.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.transportsupplier.dto.CreateTransportProviderRequest;
import com.ventourkids.management.transportsupplier.dto.TransportProviderResponse;
import com.ventourkids.management.transportsupplier.dto.UpdateTransportProviderRequest;
import com.ventourkids.management.transportsupplier.entity.TransportProviderStatus;
import com.ventourkids.management.transportsupplier.service.TransportProviderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transport-providers")
public class TransportProviderController {

    private final TransportProviderService service;

    public TransportProviderController(TransportProviderService service) {
        this.service = service;
    }

    private static UUID actor(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ApiResponse<TransportProviderResponse>> create(
            @Valid @RequestBody CreateTransportProviderRequest req, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Transport provider created", service.create(req, actor(authentication))));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('TRANSPORT_PROVIDER_VIEW')")
    public ResponseEntity<ApiResponse<List<TransportProviderResponse>>> findAll(
            @RequestParam(required = false) TransportProviderStatus status,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(ApiResponse.success("Transport providers", service.findAll(status, keyword)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('TRANSPORT_PROVIDER_VIEW')")
    public ResponseEntity<ApiResponse<TransportProviderResponse>> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Transport provider detail", service.findById(id)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ApiResponse<TransportProviderResponse>> update(
            @PathVariable UUID id, @Valid @RequestBody UpdateTransportProviderRequest req,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Transport provider updated",
                service.update(id, req, actor(authentication))));
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ApiResponse<TransportProviderResponse>> activate(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Transport provider activated",
                service.activate(id, actor(authentication))));
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ApiResponse<TransportProviderResponse>> deactivate(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Transport provider deactivated",
                service.deactivate(id, actor(authentication))));
    }
}
