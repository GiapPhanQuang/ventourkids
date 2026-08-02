package com.ventourkids.management.destination;

import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.repository.DestinationRepository;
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
 * Integration test RBAC cho Destination Management. Giả lập role bằng JWT thật mang claim
 * {@code permissions} (helper {@link #tokenWithPermissions} ở base) — xem giải thích ở
 * {@link AbstractSpringBootIT} vì sao không dùng {@code user()} được ở full-context.
 */
class DestinationManagementIT extends AbstractSpringBootIT {

    @Autowired
    private DestinationRepository destinationRepository;

    private Destination seedActiveDestination() {
        Destination d = new Destination();
        d.setName("IT Destination");
        d.setStatus(DestinationStatus.ACTIVE);
        return destinationRepository.saveAndFlush(d);
    }

    // ---------- DESTINATION_VIEW: GET /{id} ----------

    @Test
    void viewWithPermissionAllowed() throws Exception {
        UUID id = seedActiveDestination().getId();
        mockMvc.perform(get("/api/v1/destinations/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("DESTINATION_VIEW"))))
                .andExpect(status().isOk());
    }

    @Test
    void viewWithWrongPermissionForbidden() throws Exception {
        UUID id = seedActiveDestination().getId();
        mockMvc.perform(get("/api/v1/destinations/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("BOOKING_VIEW"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewWithoutAuthUnauthorized() throws Exception {
        UUID id = seedActiveDestination().getId();
        mockMvc.perform(get("/api/v1/destinations/{id}", id))
                .andExpect(status().isUnauthorized());
    }

    // ---------- DESTINATION_MANAGE: PATCH /{id}/deactivate ----------

    @Test
    void manageAllowedDeactivatesAndPersists() throws Exception {
        UUID id = seedActiveDestination().getId();

        mockMvc.perform(patch("/api/v1/destinations/{id}/deactivate", id)
                        .with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("DESTINATION_MANAGE"))))
                .andExpect(status().isOk());

        assertEquals(DestinationStatus.INACTIVE,
                destinationRepository.findById(id).orElseThrow().getStatus());
    }

    @Test
    void manageDeniedForViewOnlyToken() throws Exception {
        UUID id = seedActiveDestination().getId();

        mockMvc.perform(patch("/api/v1/destinations/{id}/deactivate", id)
                        .with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("DESTINATION_VIEW"))))
                .andExpect(status().isForbidden());

        assertEquals(DestinationStatus.ACTIVE,
                destinationRepository.findById(id).orElseThrow().getStatus());
    }
}
