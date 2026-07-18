package com.ventourkids.management.activity.entity;

/**
 * Phân loại itinerary slot.
 * <ul>
 *   <li>{@link #NORMAL} — hoạt động tham quan bình thường trong danh mục (mặc định).</li>
 *   <li>{@link #PICKUP} / {@link #DROPOFF} — slot hệ thống "đón/trả học sinh tại trường",
 *       không trỏ tới destination/activity trong danh mục.</li>
 * </ul>
 */
public enum ActivityKind {
    NORMAL,
    PICKUP,
    DROPOFF
}
