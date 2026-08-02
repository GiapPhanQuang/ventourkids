package com.ventourkids.features.booking;

import com.ventourkids.support.AbstractSpringBootIT;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test RBAC cho Booking (full-context, Testcontainers).
 *
 * <p>Booking GET là scope-based (kiểm trong service theo role/profile), còn các mutation
 * {@code claim/decline/cancel} gate bằng {@code @PreAuthorize("hasAuthority('BOOKING_MANAGE')")}
 * và {@code create} bằng {@code BOOKING_MANAGE || TOUR_REQUEST_CREATE}. IT này kiểm đúng lớp
 * method-security đó bằng JWT thật (helper ở base).
 *
 * <p>Không seed booking đầy đủ (state machine + FK chain nặng — để dành cho booking-flow IT riêng):
 * chỉ cần chứng minh cổng quyền mở/đóng đúng. Khi có quyền, {@code claim} với id ngẫu nhiên đi qua
 * authorization rồi mới 404 {@code BKG_BOOKING_NOT_FOUND} → chứng tỏ quyền đã cho qua.
 */
class BookingSecurityIT extends AbstractSpringBootIT {

    // ---------- PATCH /{id}/claim — BOOKING_MANAGE ----------

    @Test
    void claimWithoutAuthUnauthorized() throws Exception {
        mockMvc.perform(patch("/api/v1/bookings/{id}/claim", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void claimWithWrongPermissionForbidden() throws Exception {
        mockMvc.perform(patch("/api/v1/bookings/{id}/claim", UUID.randomUUID())
                        .with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("DESTINATION_VIEW"))))
                .andExpect(status().isForbidden());
    }

    @Test
        // Có BOOKING_MANAGE → qua cổng quyền; id ngẫu nhiên → 404 (KHÔNG còn 403) = quyền đã mở
    void claimWithBookingManagePassesAuthThenNotFound() throws Exception {
        mockMvc.perform(patch("/api/v1/bookings/{id}/claim", UUID.randomUUID())
                        .with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenWithPermissions("BOOKING_MANAGE"))))
                .andExpect(status().isNotFound());
    }

    // ---------- POST / — BOOKING_MANAGE || TOUR_REQUEST_CREATE ----------

    @Test
        // Không token → 401 (security filter chạy TRƯỚC cả validation lẫn @PreAuthorize)
    void createWithoutAuthUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v1/bookings")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    // LƯU Ý (bài học): với endpoint có @Valid @RequestBody, gửi body rỗng + role sai sẽ ra 400
    // (validation) TRƯỚC khi tới @PreAuthorize (403) — vì binding/validation @RequestBody xảy ra
    // lúc resolve tham số, trước AOP method-security. Vì vậy KHÔNG kiểm 403 trên create bằng body
    // rỗng: RBAC "role sai → 403" đã được chứng minh sạch ở endpoint không body (claim) bên trên.
    // Muốn kiểm 403 trên create phải gửi body HỢP LỆ để qua validation.
}
