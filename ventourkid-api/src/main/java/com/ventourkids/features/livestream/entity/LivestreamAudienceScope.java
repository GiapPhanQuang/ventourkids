package com.ventourkids.features.livestream.entity;

/**
 * Phạm vi đối tượng được xem / nhận thông báo cho một phiên livestream.
 *
 * @see com.ventourkids.features.livestream.service.LivestreamAccessService
 */
public enum LivestreamAudienceScope {
    /** Chỉ phụ huynh có con trên xe đang phát. */
    VEHICLE,
    /** Phụ huynh có con trên các xe được chọn (bảng livestream_session_audiences). */
    SELECTED_VEHICLES,
    /** Mọi phụ huynh đã liên kết tour. */
    TOUR
}
