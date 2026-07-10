package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.identity.entity.AccountRole;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class AiChatRoleService {
    private static final Pattern ROLE_CAPABILITY_PATTERN = Pattern.compile(
            "(toi|minh|em|ban)\\s*(co the|lam duoc)\\s*(lam|lam gi|gi|nhung gi)|"
                    + "(toi|minh)\\s*(lam|lam duoc)\\s*duoc\\s*gi|"
                    + "lam\\s*gi\\s*(tren|o)?\\s*ventourkids|"
                    + "co\\s*the\\s*lam\\s*gi",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Set<String> STAFF_ROLES = Set.of(
            AccountRole.ADMIN.name(),
            AccountRole.SALES_STAFF.name(),
            AccountRole.TOUR_MANAGER.name(),
            AccountRole.TOUR_OPERATOR_STAFF.name(),
            AccountRole.TEACHER.name(),
            AccountRole.TOUR_GUIDE.name()
    );

    public String resolvePrimaryRoleCode() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        return resolvePrimaryRoleCode(authentication.getAuthorities());
    }

    public String resolvePrimaryRoleCode(Collection<? extends GrantedAuthority> authorities) {
        if (authorities == null || authorities.isEmpty()) {
            return null;
        }
        List<String> roles = authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority != null && authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .filter(StringUtils::hasText)
                .toList();

        for (String role : roles) {
            if (AccountRole.PARENT.name().equals(role)) {
                return role;
            }
        }
        for (String role : roles) {
            if (AccountRole.SCHOOL_REPRESENTATIVE.name().equals(role)) {
                return role;
            }
        }
        for (String role : roles) {
            if (STAFF_ROLES.contains(role)) {
                return role;
            }
        }
        return roles.isEmpty() ? null : roles.get(0);
    }

    public AiChatAudience resolveAudience(String roleCode, boolean authenticated) {
        if (!StringUtils.hasText(roleCode) || !authenticated) {
            return AiChatAudience.GUEST;
        }
        return switch (roleCode.toUpperCase(Locale.ROOT)) {
            case "PARENT" -> AiChatAudience.PARENT;
            case "SCHOOL_REPRESENTATIVE" -> AiChatAudience.SCHOOL_REPRESENTATIVE;
            default -> STAFF_ROLES.contains(roleCode.toUpperCase(Locale.ROOT))
                    ? AiChatAudience.STAFF
                    : AiChatAudience.GUEST;
        };
    }

    public String audienceLabel(AiChatAudience audience) {
        return switch (audience) {
            case PARENT -> "Phụ huynh";
            case SCHOOL_REPRESENTATIVE -> "Đại diện nhà trường";
            case STAFF -> "Nhân viên vận hành";
            case GUEST -> "Khách";
        };
    }

    public String resolveWelcomeMessage(String baseWelcome, AiChatAudience audience, boolean roleBasedEnabled) {
        if (!roleBasedEnabled || !StringUtils.hasText(baseWelcome)) {
            return baseWelcome;
        }
        return switch (audience) {
            case PARENT -> "Xin chào quý phụ huynh! " + baseWelcome.trim();
            case SCHOOL_REPRESENTATIVE -> "Xin chào quý thầy/cô! " + baseWelcome.trim();
            case STAFF -> "Xin chào anh/chị! " + baseWelcome.trim();
            case GUEST -> baseWelcome.trim();
        };
    }

    public List<String> suggestedQuestions(AiChatAudience audience, List<String> adminDefaults, boolean roleBasedEnabled) {
        if (!roleBasedEnabled) {
            return adminDefaults;
        }
        return switch (audience) {
            case PARENT -> List.of(
                    "Tôi liên kết tài khoản con như thế nào?",
                    "Khi con đi tour tôi xem được những gì?",
                    "Quyền riêng tư của con được bảo vệ ra sao?"
            );
            case SCHOOL_REPRESENTATIVE -> List.of(
                    "Tôi tạo yêu cầu tour cho trường như thế nào?",
                    "Quy trình phê duyệt tour của nhà trường ra sao?",
                    "Tôi theo dõi điểm danh học sinh thế nào?"
            );
            case STAFF -> List.of(
                    "VentourKids là gì?",
                    "Quy trình vận hành tour trên nền tảng?",
                    "Chính sách an toàn và quyền riêng tư?"
            );
            case GUEST -> List.of(
                    "VentourKids là gì?",
                    "Ai có thể sử dụng VentourKids?",
                    "Phụ huynh có mua tour trực tiếp không?"
            );
        };
    }

    public String buildRolePrompt(AiChatAudience audience) {
        return switch (audience) {
            case PARENT -> """
                    Người dùng hiện tại: phụ huynh đã đăng nhập.
                    - Xưng hô: quý phụ huynh / anh chị.
                    - Khi họ nói "tôi", "mình", "con tôi", hiểu là phụ huynh và con của họ.
                    - Trả lời theo góc nhìn phụ huynh: liên kết con, theo dõi tour, media, quyền riêng tư.
                    - Khi họ hỏi "tôi có thể làm gì", liệt kê quyền/luồng dành cho phụ huynh, không mô tả như đại diện nhà trường.
                    """;
            case SCHOOL_REPRESENTATIVE -> """
                    Người dùng hiện tại: đại diện nhà trường đã đăng nhập.
                    - Xưng hô: quý thầy/cô / đại diện nhà trường.
                    - Khi họ nói "tôi", "trường tôi", hiểu là đại diện nhà trường.
                    - Trả lời theo quy trình đăng ký tour, phê duyệt, điểm danh, phối hợp vận hành phía trường.
                    - Không trả lời như phụ huynh; không liệt kê quyền lợi liên kết con hay livestream phụ huynh trừ khi họ hỏi về phụ huynh.
                    """;
            case STAFF -> """
                    Người dùng hiện tại: nhân viên/vận hành đã đăng nhập.
                    - Xưng hô: anh/chị.
                    - Chỉ dùng thông tin công khai trong knowledge base; không tiết lộ quy trình nội bộ chưa được phê duyệt.
                    """;
            case GUEST -> """
                    Người dùng hiện tại: khách chưa đăng nhập.
                    - Xưng hô: bạn.
                    - Không giả định họ là phụ huynh hay đại diện nhà trường.
                    - Khi họ nói "tôi" trong câu hỏi chung, trả lời trung tính; gợi ý đăng nhập nếu cần thao tác riêng theo vai trò.
                    - Không mô tả quyền lợi phụ huynh hay nhà trường như thể người hỏi đang ở vai trò đó.
                    """;
        };
    }

    public boolean isChunkAccessible(List<String> chunkAudience, AiChatAudience audience, boolean roleBasedEnabled) {
        if (!roleBasedEnabled || chunkAudience == null || chunkAudience.isEmpty()) {
            return true;
        }
        return switch (audience) {
            case GUEST -> chunkAudience.contains("guest");
            case PARENT -> chunkAudience.contains("parent") || chunkAudience.contains("guest");
            case SCHOOL_REPRESENTATIVE -> chunkAudience.contains("school_representative")
                    || chunkAudience.contains("guest");
            case STAFF -> chunkAudience.contains("guest");
        };
    }

    public boolean isRoleCapabilityQuestion(String question) {
        if (!StringUtils.hasText(question)) {
            return false;
        }
        return ROLE_CAPABILITY_PATTERN.matcher(normalize(question)).find();
    }

    /**
     * Maps vague "what can I do?" questions to the canonical KB question for the active role.
     */
    public Optional<String> rewriteForRoleRetrieval(
            String question,
            AiChatAudience audience,
            boolean roleBasedEnabled) {
        if (!roleBasedEnabled || !isRoleCapabilityQuestion(question)) {
            return Optional.empty();
        }
        return Optional.of(switch (audience) {
            case PARENT -> "Phụ huynh dùng VentourKids để làm gì?";
            case SCHOOL_REPRESENTATIVE -> "Đại diện nhà trường làm gì trên VentourKids?";
            case STAFF -> "Quy trình vận hành tour trên VentourKids?";
            case GUEST -> "Ai có thể sử dụng VentourKids?";
        });
    }

    public Optional<String> directCapabilityAnswer(AiChatAudience audience) {
        return switch (audience) {
            case PARENT -> Optional.of("""
                    Quý phụ huynh có thể tạo tài khoản, liên kết với con, xem thông tin chuyến đi được gán, \
                    xem trạng thái giấy tờ và ủy quyền do nhà trường quản lý, nhận thông báo, theo dõi tiến độ tour, \
                    xem tóm tắt điểm danh, xem media hoặc livestream đã được phép, và xem lịch sử sau tour trong thời gian lưu trữ.""");
            case SCHOOL_REPRESENTATIVE -> Optional.of("""
                    Quý thầy/cô có thể tạo và theo dõi yêu cầu tour theo nhóm, xem trạng thái báo giá hoặc đề xuất, \
                    tải danh sách học sinh tham gia, yêu cầu tài khoản giáo viên giám sát, xem kế hoạch vận hành được phép, \
                    xác nhận số học sinh cuối trước khi khóa kế hoạch và gửi phản hồi sau tour.""");
            case STAFF -> Optional.of("""
                    Anh/chị có thể tra cứu thông tin công khai về quy trình vận hành tour, chính sách an toàn, \
                    quyền riêng tư và hướng dẫn sử dụng nền tảng trong phạm vi knowledge base đã phê duyệt.""");
            case GUEST -> Optional.empty();
        };
    }

    public double audienceScoreBoost(List<String> chunkAudience, AiChatAudience audience) {
        if (chunkAudience == null || chunkAudience.isEmpty()) {
            return 0d;
        }
        return switch (audience) {
            case PARENT -> chunkAudience.contains("parent") ? 0.20d : 0d;
            case SCHOOL_REPRESENTATIVE -> chunkAudience.contains("school_representative") ? 0.20d : 0d;
            case STAFF -> chunkAudience.contains("guest") ? 0.05d : 0d;
            case GUEST -> chunkAudience.contains("guest") ? 0.05d : 0d;
        };
    }

    private String normalize(String value) {
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replaceAll("[!?.…]+", "")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
