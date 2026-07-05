package com.ventourkids.features.livestream.entity;

/**
 * Loại tương tác trong một phiên livestream.
 *
 * <ul>
 *   <li>{@link #CHAT}     — Tin nhắn văn bản do Viewer gửi vào phòng.</li>
 *   <li>{@link #REACTION} — Reaction (thả tim, emoji) của Viewer.</li>
 * </ul>
 */
public enum InteractionType {
    CHAT,
    REACTION
}
