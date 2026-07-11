package com.ventourkids.management.admin.dto;

import java.util.List;

public record S3AdminListResponse(
        String bucketName,
        String prefix,
        Integer maxKeys,
        Boolean truncated,
        String nextContinuationToken,
        List<S3AdminObjectResponse> objects
) {
}
