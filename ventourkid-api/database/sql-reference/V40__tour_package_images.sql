CREATE TABLE IF NOT EXISTS tour_package_images (
    id UUID PRIMARY KEY,
    tour_package_id UUID NOT NULL,
    document_metadata_id UUID NOT NULL,
    caption VARCHAR(500),
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_cover BOOLEAN NOT NULL DEFAULT FALSE,
    created_by_account_id UUID NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_tour_package_images_package
        FOREIGN KEY (tour_package_id) REFERENCES tour_packages(id) ON DELETE CASCADE,
    CONSTRAINT fk_tour_package_images_document
        FOREIGN KEY (document_metadata_id) REFERENCES document_metadata(id),
    CONSTRAINT fk_tour_package_images_created_by
        FOREIGN KEY (created_by_account_id) REFERENCES accounts(id)
);

CREATE INDEX IF NOT EXISTS idx_tour_package_images_package_sort
    ON tour_package_images(tour_package_id, sort_order);

CREATE UNIQUE INDEX IF NOT EXISTS ux_tour_package_images_one_cover
    ON tour_package_images(tour_package_id)
    WHERE is_cover = TRUE;
