package com.ventourkids.integration.email;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class OtpEmailTemplate {
    private static final Logger log = LoggerFactory.getLogger(OtpEmailTemplate.class);
    private static final String BRAND_NAME = "VentourKids";
    private static final String SUPPORT_EMAIL = "privacy@ventourkids.vn";
    private static final String HTML_TEMPLATE = "email/ventourkids-transactional";

    private final TemplateEngine templateEngine;

    public OtpEmailTemplate(TemplateEngine templateEngine) {
        this.templateEngine = templateEngine;
    }

    public RenderedEmail render(String otpCode, EmailProperties.Otp otp) {
        String code = normalizeOtp(otpCode);
        EmailProperties.Otp safeOtp = otp == null ? new EmailProperties.Otp("", "", "", "", "", "", "", "", "", "", "") : otp;
        TemplateData data = verificationOtpData(code, safeOtp);
        Context context = new Context(Locale.forLanguageTag("vi"));
        context.setVariables(data.asVariables());
        String html = templateEngine.process(HTML_TEMPLATE, context);
        log.info("Rendered VentourKids email template '{}' for OTP with {} image slots",
                HTML_TEMPLATE,
                renderedImageCount(data));
        return new RenderedEmail(
                buildPlainText(data),
                html);
    }

    public RenderedEmail render(String otpCode, String textTemplate) {
        return render(otpCode, new EmailProperties.Otp("", "", "", textTemplate, "", "", "", "", "", "", ""));
    }

    private TemplateData verificationOtpData(String otpCode, EmailProperties.Otp otp) {
        String configuredText = StringUtils.hasText(otp.resolvedTextTemplate())
                ? otp.resolvedTextTemplate().trim()
                : "Mã xác thực VentourKids của bạn là %s.";
        String plainOpening = configuredText.contains("%s")
                ? configuredText.formatted(otpCode)
                : configuredText + " " + otpCode;

        return new TemplateData(
                BRAND_NAME,
                SUPPORT_EMAIL,
                plainOpening,
                "Mã xác thực của bạn để tiếp tục sử dụng VentourKids.",
                "Tour an toàn",
                "Xác thực hành trình của bạn",
                "Dùng mã bên dưới để tiếp tục đăng ký hoặc đăng nhập VentourKids, nền tảng hỗ trợ phụ huynh và nhà trường quản lý tour trẻ em an toàn hơn.",
                "Mã xác thực",
                "OTP",
                otpCode,
                "Mã này sẽ hết hạn sớm. Không chia sẻ mã cho bất kỳ ai; VentourKids không bao giờ hỏi mã OTP qua điện thoại, chat hoặc mạng xã hội.",
                "VentourKids hỗ trợ",
                "Tour học đường rõ ràng, an toàn và dễ theo dõi",
                "Bảo mật tài khoản",
                "Nếu không phải bạn yêu cầu mã này",
                "Bạn có thể bỏ qua email này. Nếu nghi ngờ tài khoản bị truy cập trái phép, hãy liên hệ " + SUPPORT_EMAIL + " để được hỗ trợ.",
                "Bạn nhận email này vì có yêu cầu xác thực tài khoản VentourKids. Email này chỉ phục vụ mục đích bảo mật và vận hành tài khoản.",
                "An toàn trong từng chặng",
                "VentourKids kết nối điểm danh, thông báo và theo dõi trạng thái tour để phụ huynh, nhà trường và đội vận hành luôn nắm được thông tin cần thiết.",
                safeImageSource(otp.resolvedLogoUrl()),
                safeImageSource(otp.resolvedHeroImageUrl()),
                List.of(
                        new TemplateCard(
                                "01",
                                "Phụ huynh",
                                "Theo dõi thông báo, đồng ý tham gia và cập nhật hồ sơ trẻ.",
                                safeImageSource(otp.resolvedParentImageUrl()),
                                "Phụ huynh theo dõi thông báo tour"),
                        new TemplateCard(
                                "02",
                                "Nhà trường",
                                "Quản lý danh sách, lịch trình, phân quyền và điểm danh theo tour.",
                                safeImageSource(otp.resolvedSchoolImageUrl()),
                                "Nhà trường điều phối tour học đường"),
                        new TemplateCard(
                                "03",
                                "Vận hành",
                                "Theo dõi trạng thái chuyến đi, sự cố và báo cáo sau tour.",
                                safeImageSource(otp.resolvedOperationsImageUrl()),
                                "Đội ngũ vận hành lập kế hoạch tour")),
                List.of(
                        new TemplateImage(
                                safeImageSource(otp.resolvedSafetyImageUrl()),
                                "Điểm danh và quản lý an toàn cho học sinh"),
                        new TemplateImage(
                                safeImageSource(otp.resolvedTrackingImageUrl()),
                                "Phụ huynh nhận thông báo và theo dõi trạng thái tour")));
    }

    private String normalizeOtp(String otpCode) {
        return otpCode == null ? "" : otpCode.trim();
    }

    private String buildPlainText(TemplateData data) {
        return String.join("\n",
                data.plainOpening(),
                "",
                data.securityReminder(),
                "",
                data.sectionTitle(),
                data.cards().get(0).title() + ": " + data.cards().get(0).description(),
                data.cards().get(1).title() + ": " + data.cards().get(1).description(),
                data.cards().get(2).title() + ": " + data.cards().get(2).description(),
                "",
                data.featureTitle(),
                data.featureBody(),
                "",
                data.securityBody(),
                "",
                "Trân trọng,",
                "Đội ngũ " + data.brandName());
    }

    private String safeImageSource(String value) {
        String trimmed = value == null ? "" : value.trim();
        return trimmed.startsWith("https://") ? trimmed : "";
    }

    private long renderedImageCount(TemplateData data) {
        long cardImages = data.cards().stream()
                .filter(card -> StringUtils.hasText(card.imageUrl()))
                .count();
        long featureImages = data.featureImages().stream()
                .filter(image -> StringUtils.hasText(image.url()))
                .count();
        long heroImage = StringUtils.hasText(data.heroImageUrl()) ? 1 : 0;
        long logoImage = StringUtils.hasText(data.logoUrl()) ? 1 : 0;
        return heroImage + logoImage + cardImages + featureImages;
    }

    public record RenderedEmail(String plainText, String html) {
    }

    private record TemplateData(
            String brandName,
            String supportEmail,
            String plainOpening,
            String preheader,
            String heroEyebrow,
            String heroTitle,
            String heroSubtitle,
            String codeLabel,
            String codeKicker,
            String codeValue,
            String securityReminder,
            String sectionKicker,
            String sectionTitle,
            String securityKicker,
            String securityTitle,
            String securityBody,
            String footerNote,
            String featureTitle,
            String featureBody,
            String logoUrl,
            String heroImageUrl,
            List<TemplateCard> cards,
            List<TemplateImage> featureImages
    ) {
        Map<String, Object> asVariables() {
            return Map.ofEntries(
                    Map.entry("brandName", brandName),
                    Map.entry("supportEmail", supportEmail),
                    Map.entry("plainOpening", plainOpening),
                    Map.entry("preheader", preheader),
                    Map.entry("heroEyebrow", heroEyebrow),
                    Map.entry("heroTitle", heroTitle),
                    Map.entry("heroSubtitle", heroSubtitle),
                    Map.entry("codeLabel", codeLabel),
                    Map.entry("codeKicker", codeKicker),
                    Map.entry("codeValue", codeValue),
                    Map.entry("securityReminder", securityReminder),
                    Map.entry("sectionKicker", sectionKicker),
                    Map.entry("sectionTitle", sectionTitle),
                    Map.entry("securityKicker", securityKicker),
                    Map.entry("securityTitle", securityTitle),
                    Map.entry("securityBody", securityBody),
                    Map.entry("footerNote", footerNote),
                    Map.entry("featureTitle", featureTitle),
                    Map.entry("featureBody", featureBody),
                    Map.entry("logoUrl", logoUrl),
                    Map.entry("heroImageUrl", heroImageUrl),
                    Map.entry("cards", cards),
                    Map.entry("featureImages", featureImages));
        }
    }

    private record TemplateCard(
            String number,
            String title,
            String description,
            String imageUrl,
            String imageAlt
    ) {
    }

    private record TemplateImage(
            String url,
            String alt
    ) {
    }
}
