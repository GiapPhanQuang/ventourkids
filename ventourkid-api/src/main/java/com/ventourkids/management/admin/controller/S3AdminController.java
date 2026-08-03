package com.ventourkids.management.admin.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.management.admin.dto.S3AdminListResponse;
import com.ventourkids.management.admin.dto.S3AdminObjectResponse;
import com.ventourkids.management.admin.dto.S3AdminPresignedUrlResponse;
import com.ventourkids.management.admin.dto.S3AdminUploadResponse;
import com.ventourkids.management.admin.dto.UpdateS3ObjectRequest;
import com.ventourkids.management.admin.service.S3AdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/media/s3")
public class S3AdminController {
    private final S3AdminService s3AdminService;

    public S3AdminController(S3AdminService s3AdminService) {
        this.s3AdminService = s3AdminService;
    }

    @GetMapping("/objects")
    @PreAuthorize("hasAuthority('MEDIA_MANAGE')")
    public ApiResponse<S3AdminListResponse> listObjects(
            @RequestParam(required = false) String prefix,
            @RequestParam(required = false) String continuationToken,
            @RequestParam(required = false) Integer maxKeys
    ) {
        return ApiResponse.success("S3 objects retrieved successfully",
                s3AdminService.listObjects(prefix, continuationToken, maxKeys));
    }

    @GetMapping("/download-url")
    @PreAuthorize("hasAuthority('MEDIA_MANAGE')")
    public ApiResponse<S3AdminPresignedUrlResponse> downloadUrl(@RequestParam String key) {
        return ApiResponse.success("S3 download URL created successfully", s3AdminService.generateDownloadUrl(key));
    }

    @PostMapping(value = "/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('MEDIA_MANAGE')")
    public ApiResponse<S3AdminUploadResponse> upload(
            Authentication authentication,
            @RequestParam(required = false) String prefix,
            @RequestPart("file") MultipartFile file
    ) {
        return ApiResponse.success("S3 object uploaded successfully",
                s3AdminService.uploadObject(actorId(authentication), file, prefix));
    }

    @PostMapping(value = "/uploads/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('MEDIA_MANAGE')")
    public ApiResponse<List<S3AdminUploadResponse>> uploadBatch(
            Authentication authentication,
            @RequestParam(required = false) String prefix,
            @RequestPart("files") List<MultipartFile> files
    ) {
        return ApiResponse.success("S3 objects uploaded successfully",
                s3AdminService.uploadObjects(actorId(authentication), files, prefix));
    }

    @PutMapping("/objects")
    @PreAuthorize("hasAuthority('MEDIA_MANAGE')")
    public ApiResponse<S3AdminObjectResponse> updateObject(
            Authentication authentication,
            @RequestParam String key,
            @Valid @RequestBody UpdateS3ObjectRequest request
    ) {
        return ApiResponse.success("S3 object updated successfully",
                s3AdminService.updateObject(actorId(authentication), key, request));
    }

    @DeleteMapping("/objects")
    @PreAuthorize("hasAuthority('MEDIA_MANAGE')")
    public ApiResponse<Void> deleteObject(Authentication authentication, @RequestParam String key) {
        s3AdminService.deleteObject(actorId(authentication), key);
        return ApiResponse.success("S3 object deleted successfully", null);
    }

    private UUID actorId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
