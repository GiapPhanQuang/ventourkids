package com.ventourkids.management.activity;

import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.repository.ActivityRepository;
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
 * Integration test RBAC cho Activity Management. Activity ({@code activity_templates}) có FK
 * {@code destination_id} NOT NULL → seed 1 Destination trước. Giả lập role bằng JWT thật (base).
 */
class ActivityManagementIT extends AbstractSpringBootIT {

    @Autowired
    private ActivityRepository activityRepository;
    @Autowired
    private DestinationRepository destinationRepository;

    private Activity seedActiveActivity() {
        Destination destination = new Destination();
        destination.setName("IT Dest for Activity");
        destination.setStatus(DestinationStatus.ACTIVE);
        destination = destinationRepository.saveAndFlush(destination);

        Activity activity = new Activity();
        activity.setName("IT Activity");
        activity.setDestination(destination);
        activity.setStatus(ActivityStatus.ACTIVE);
        return activityRepository.saveAndFlush(activity);
    }

    // ---------- ACTIVITY_VIEW: GET /activities/{id} ----------

    @Test
    void viewWithPermissionAllowed() throws Exception {
        UUID id = seedActiveActivity().getId();
        mockMvc.perform(get("/api/v1/activities/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("ACTIVITY_VIEW"))))
                .andExpect(status().isOk());
    }

    @Test
    void viewWithWrongPermissionForbidden() throws Exception {
        UUID id = seedActiveActivity().getId();
        mockMvc.perform(get("/api/v1/activities/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("BOOKING_VIEW"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void viewWithoutAuthUnauthorized() throws Exception {
        UUID id = seedActiveActivity().getId();
        mockMvc.perform(get("/api/v1/activities/{id}", id))
                .andExpect(status().isUnauthorized());
    }

    // ---------- ACTIVITY_MANAGE: PATCH /activities/{id}/deactivate ----------

    @Test
    void manageAllowedDeactivatesAndPersists() throws Exception {
        UUID id = seedActiveActivity().getId();

        mockMvc.perform(patch("/api/v1/activities/{id}/deactivate", id)
                        .with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("ACTIVITY_MANAGE"))))
                .andExpect(status().isOk());

        assertEquals(ActivityStatus.INACTIVE,
                activityRepository.findById(id).orElseThrow().getStatus());
    }

    @Test
    void manageDeniedForViewOnlyToken() throws Exception {
        UUID id = seedActiveActivity().getId();

        mockMvc.perform(patch("/api/v1/activities/{id}/deactivate", id)
                        .with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("ACTIVITY_VIEW"))))
                .andExpect(status().isForbidden());

        assertEquals(ActivityStatus.ACTIVE,
                activityRepository.findById(id).orElseThrow().getStatus());
    }
}
