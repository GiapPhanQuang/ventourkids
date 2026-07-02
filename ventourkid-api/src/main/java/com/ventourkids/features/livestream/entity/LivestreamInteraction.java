package com.ventourkids.features.livestream.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Thực thể JPA đại diện cho một lượt tương tác (chat hoặc reaction) trong phiên livestream.
 *
 * <p>Mỗi bản ghi gắn với một {@link LivestreamSession} và một tài khoản người dùng.
 * Payload là chuỗi văn bản — với {@link InteractionType#CHAT} đây là nội dung tin nhắn,
 * với {@link InteractionType#REACTION} đây là tên emoji hoặc mã phản ứng.</p>
 *
 * <p>Tham chiếu thiết kế: {@code KTBMS-MEDIA-IMP-001} §5.2</p>
 */
@Entity
@Table(name = "livestream_interactions")
public class LivestreamInteraction {

    /** Khóa chính UUID, sinh bởi database. */
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    /**
     * Phiên livestream mà tương tác này thuộc về.
     * Quan hệ Many-to-One — tải eager vì thường dùng cùng session.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private LivestreamSession session;

    /**
     * ID của người dùng thực hiện tương tác (Viewer).
     * Tham chiếu tới {@link com.ventourkids.features.identity.entity.Account#getId()}.
     */
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "sender_name")
    private String senderName;

    @Column(name = "sender_role", length = 50)
    private String senderRole;

    /**
     * Loại tương tác: {@link InteractionType#CHAT} hoặc {@link InteractionType#REACTION}.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private InteractionType type;

    /**
     * Nội dung của tương tác.
     * <ul>
     *   <li>CHAT: nội dung tin nhắn văn bản.</li>
     *   <li>REACTION: tên emoji (vd: "❤️", "😂", "👏").</li>
     * </ul>
     */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    /** Thời điểm gửi tương tác. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
        createdAt = Instant.now();
    }

    // ── Getters & Setters ──────────────────────────────────────────────────────

    /** @return UUID của tương tác. */
    public UUID getId() { return id; }

    /** @return Phiên livestream cha. */
    public LivestreamSession getSession() { return session; }

    /** @param session Phiên livestream cần gán. */
    public void setSession(LivestreamSession session) { this.session = session; }

    /** @return UUID của Viewer gửi tương tác. */
    public UUID getUserId() { return userId; }

    /** @param userId UUID của Viewer. */
    public void setUserId(UUID userId) { this.userId = userId; }

    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }

    public String getSenderRole() { return senderRole; }
    public void setSenderRole(String senderRole) { this.senderRole = senderRole; }

    /** @return Loại tương tác (CHAT hoặc REACTION). */
    public InteractionType getType() { return type; }

    /** @param type Loại tương tác cần gán. */
    public void setType(InteractionType type) { this.type = type; }

    /** @return Nội dung tương tác. */
    public String getPayload() { return payload; }

    /** @param payload Nội dung cần gán. */
    public void setPayload(String payload) { this.payload = payload; }

    /** @return Thời điểm tạo bản ghi. */
    public Instant getCreatedAt() { return createdAt; }
}
