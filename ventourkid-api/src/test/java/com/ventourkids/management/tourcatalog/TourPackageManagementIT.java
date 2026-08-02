package com.ventourkids.management.tourcatalog;

import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import com.ventourkids.support.AbstractSpringBootIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test RBAC cho Tour Package Management. Mutation dùng {@code publish}
 * (DRAFT → PUBLISHED) để kiểm state machine + hiệu ứng DB. Giả lập role bằng JWT thật (base).
 * {@code created_by_staff_profile_id} chỉ NOT NULL (không FK) → set UUID bất kỳ khi seed.
 */
class TourPackageManagementIT extends AbstractSpringBootIT {

    @Autowired
    private TourPackageRepository tourPackageRepository;

    private TourPackage seedDraftPackage() {
        TourPackage pkg = new TourPackage();
        pkg.setName("IT Tour Package");
        pkg.setStatus(TourPackageStatus.DRAFT);
        pkg.setCreatedByStaffProfileId(UUID.randomUUID());
        return tourPackageRepository.saveAndFlush(pkg);
    }

    // ---------- TOURPACKAGE_VIEW: GET /tour-packages/{id} ----------

    @Test
    void viewWithPermissionAllowed() throws Exception {
        UUID id = seedDraftPackage().getId();
        mockMvc.perform(get("/api/v1/tour-packages/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("TOURPACKAGE_VIEW"))))
                .andExpect(status().isOk());
    }

    @Test
    void viewWithWrongPermissionForbidden() throws Exception {
        UUID id = seedDraftPackage().getId();
        mockMvc.perform(get("/api/v1/tour-packages/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("BOOKING_VIEW"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewWithoutAuthUnauthorized() throws Exception {
        UUID id = seedDraftPackage().getId();
        mockMvc.perform(get("/api/v1/tour-packages/{id}", id))
                .andExpect(status().isUnauthorized());
    }

    // ---------- TOURPACKAGE_MANAGE: PATCH /tour-packages/{id}/publish ----------

    @Test
    void manageAllowedPublishesAndPersists() throws Exception {
        UUID id = seedDraftPackage().getId();

        mockMvc.perform(patch("/api/v1/tour-packages/{id}/publish", id)
                        .with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("TOURPACKAGE_MANAGE"))))
                .andExpect(status().isOk());

        assertEquals(TourPackageStatus.PUBLISHED,
                tourPackageRepository.findById(id).orElseThrow().getStatus());
    }

    @Test
    void manageDeniedForViewOnlyToken() throws Exception {
        UUID id = seedDraftPackage().getId();

        mockMvc.perform(patch("/api/v1/tour-packages/{id}/publish", id)
                        .with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("TOURPACKAGE_VIEW"))))
                .andExpect(status().isForbidden());

        assertEquals(TourPackageStatus.DRAFT,
                tourPackageRepository.findById(id).orElseThrow().getStatus());
    }
}
