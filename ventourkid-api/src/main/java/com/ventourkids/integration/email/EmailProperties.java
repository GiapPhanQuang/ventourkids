package com.ventourkids.integration.email;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "email")
public record EmailProperties(
        Otp otp,
        Smtp smtp,
        Async async
) {
    public Otp otp() {
        return otp == null ? new Otp("", "", "", "", "", "", "", "", "", "", "") : otp;
    }

    public Smtp smtp() {
        return smtp == null ? new Smtp(2_000, 3, 30_000) : smtp;
    }

    public Async async() {
        return async == null ? new Async(1, 2, 1_000) : async;
    }

    public record Async(int corePoolSize, int maxPoolSize, int queueCapacity) {
        public int resolvedCorePoolSize() {
            return corePoolSize > 0 ? corePoolSize : 1;
        }

        public int resolvedMaxPoolSize() {
            int max = maxPoolSize > 0 ? maxPoolSize : 2;
            return Math.max(max, resolvedCorePoolSize());
        }

        public int resolvedQueueCapacity() {
            return queueCapacity > 0 ? queueCapacity : 1_000;
        }
    }

    public record Smtp(
            long minSendIntervalMs,
            int consentMaxRetries,
            long consentRetryBackoffMs) {

        public long resolvedMinSendIntervalMs() {
            return Math.max(0, minSendIntervalMs);
        }

        public int resolvedConsentMaxRetries() {
            return consentMaxRetries > 0 ? consentMaxRetries : 3;
        }

        public long resolvedConsentRetryBackoffMs() {
            return consentRetryBackoffMs > 0 ? consentRetryBackoffMs : 30_000L;
        }
    }

    public record Otp(
            String from,
            String fromName,
            String subject,
            String textTemplate,
            String logoUrl,
            String heroImageUrl,
            String parentImageUrl,
            String schoolImageUrl,
            String operationsImageUrl,
            String safetyImageUrl,
            String trackingImageUrl
    ) {
        private static final String DEFAULT_FROM = "no-reply@ventourkids.com";
        private static final String DEFAULT_FROM_NAME = "VentourKids";
        private static final String DEFAULT_SUBJECT = "Mã xác thực VentourKids";
        private static final String DEFAULT_TEXT_TEMPLATE = "Mã xác thực VentourKids của bạn là %s.";
        private static final String DEFAULT_LOGO_URL = "https://dummyimage.com/296x72/0c5757/ffffff.png?text=VentourKids";
        private static final String DEFAULT_HERO_IMAGE_URL = "https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?auto=format&fit=crop&w=1200&q=80";
        private static final String DEFAULT_PARENT_IMAGE_URL = "https://images.unsplash.com/photo-1529156069898-49953e39b3ac?auto=format&fit=crop&w=480&q=80";
        private static final String DEFAULT_SCHOOL_IMAGE_URL = "https://images.unsplash.com/photo-1544620347-c4fd4a3d5957?auto=format&fit=crop&w=480&q=80";
        private static final String DEFAULT_OPERATIONS_IMAGE_URL = "https://images.unsplash.com/photo-1454165804606-c3d57bc86b40?auto=format&fit=crop&w=480&q=80";
        private static final String DEFAULT_SAFETY_IMAGE_URL = "https://images.unsplash.com/photo-1577896851231-70ef18881754?auto=format&fit=crop&w=760&q=80";
        private static final String DEFAULT_TRACKING_IMAGE_URL = "https://images.unsplash.com/photo-1516321497487-e288fb19713f?auto=format&fit=crop&w=760&q=80";

        public String resolvedFrom() {
            return from == null || from.isBlank() ? DEFAULT_FROM : from;
        }

        public String resolvedFromName() {
            return fromName == null || fromName.isBlank() ? DEFAULT_FROM_NAME : fromName;
        }

        public String resolvedSubject() {
            return subject == null || subject.isBlank() ? DEFAULT_SUBJECT : subject;
        }

        public String resolvedTextTemplate() {
            return textTemplate == null || textTemplate.isBlank() ? DEFAULT_TEXT_TEMPLATE : textTemplate;
        }

        public String resolvedLogoUrl() {
            return logoUrl == null || logoUrl.isBlank() ? DEFAULT_LOGO_URL : logoUrl.trim();
        }

        public String resolvedHeroImageUrl() {
            return heroImageUrl == null || heroImageUrl.isBlank() ? DEFAULT_HERO_IMAGE_URL : heroImageUrl.trim();
        }

        public String resolvedParentImageUrl() {
            return parentImageUrl == null || parentImageUrl.isBlank() ? DEFAULT_PARENT_IMAGE_URL : parentImageUrl.trim();
        }

        public String resolvedSchoolImageUrl() {
            return schoolImageUrl == null || schoolImageUrl.isBlank() ? DEFAULT_SCHOOL_IMAGE_URL : schoolImageUrl.trim();
        }

        public String resolvedOperationsImageUrl() {
            return operationsImageUrl == null || operationsImageUrl.isBlank()
                    ? DEFAULT_OPERATIONS_IMAGE_URL
                    : operationsImageUrl.trim();
        }

        public String resolvedSafetyImageUrl() {
            return safetyImageUrl == null || safetyImageUrl.isBlank() ? DEFAULT_SAFETY_IMAGE_URL : safetyImageUrl.trim();
        }

        public String resolvedTrackingImageUrl() {
            return trackingImageUrl == null || trackingImageUrl.isBlank()
                    ? DEFAULT_TRACKING_IMAGE_URL
                    : trackingImageUrl.trim();
        }
    }

}
