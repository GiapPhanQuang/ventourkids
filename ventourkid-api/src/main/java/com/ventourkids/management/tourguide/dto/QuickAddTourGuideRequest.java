package com.ventourkids.management.tourguide.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Đăng ký nhanh 1 HDV không thuộc biên chế công ty — chỉ cần tên + SĐT, KHÔNG cần mật khẩu/email.
 * Account tạo ra chưa có password_hash (không đăng nhập được) cho tới khi có luồng mời hoàn thiện
 * hồ sơ sau này (gửi mail/SMS để HDV tự đặt mật khẩu, cập nhật giấy tờ hành nghề — chưa làm ở đây).
 */
public class QuickAddTourGuideRequest {
    @NotBlank
    @Size(max = 150)
    private String fullName;

    @NotBlank
    @Size(max = 20)
    private String phone;

    /** Số thẻ HDV thật nếu đã biết ngay lúc thêm — để trống thì tự sinh TG-%04d (2026-07-24). */
    @Size(max = 20)
    private String guideCode;

    /** Thông tin tham khảo tự do (dateOfBirth, idNumber, languages, note...) — tuỳ chọn. */
    private Map<String, Object> attrs;

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getGuideCode() {
        return guideCode;
    }

    public void setGuideCode(String guideCode) {
        this.guideCode = guideCode;
    }

    public Map<String, Object> getAttrs() {
        return attrs;
    }

    public void setAttrs(Map<String, Object> attrs) {
        this.attrs = attrs;
    }
}
