package com.ventourkids.features.search.dto;

public record TourPackageSearchReindexResponse(
        String indexName,
        long indexed,
        long failed) {
}
