package com.ventourkids.features.search.dto;

public record StudentSearchReindexResponse(
        String index,
        long indexed,
        long failed
) {
}
