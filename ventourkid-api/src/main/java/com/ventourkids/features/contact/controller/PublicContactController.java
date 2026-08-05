package com.ventourkids.features.contact.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.contact.dto.ContactSitePublicResponse;
import com.ventourkids.features.contact.service.ContactSiteConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Public Contact", description = "Public contact site configuration")
@RestController
@RequestMapping("/api/v1/public/contact-site")
@RequiredArgsConstructor
public class PublicContactController {

    private final ContactSiteConfigService contactSiteConfigService;

    @Operation(summary = "Get public contact site configuration")
    @GetMapping
    public ApiResponse<ContactSitePublicResponse> getPublicConfig() {
        return ApiResponse.success(
                "Contact site configuration retrieved",
                contactSiteConfigService.getPublicConfig());
    }
}
