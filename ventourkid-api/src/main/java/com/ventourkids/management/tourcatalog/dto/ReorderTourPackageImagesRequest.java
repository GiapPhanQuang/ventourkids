package com.ventourkids.management.tourcatalog.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.List;
import java.util.UUID;

public class ReorderTourPackageImagesRequest {
    @NotEmpty
    @Valid
    private List<ImageOrder> images;

    public List<ImageOrder> getImages() {
        return images;
    }

    public void setImages(List<ImageOrder> images) {
        this.images = images;
    }

    public static class ImageOrder {
        @NotNull
        private UUID id;

        @PositiveOrZero
        private int sortOrder;

        public UUID getId() {
            return id;
        }

        public void setId(UUID id) {
            this.id = id;
        }

        public int getSortOrder() {
            return sortOrder;
        }

        public void setSortOrder(int sortOrder) {
            this.sortOrder = sortOrder;
        }
    }
}
