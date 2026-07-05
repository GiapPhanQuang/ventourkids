package com.ventourkids.integration.email;

import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OtpEmailTemplateTest {
    private final OtpEmailTemplate template = new OtpEmailTemplate(templateEngine());

    @Test
    void renderIncludesPlainTextHtmlOtpAndImageSections() {
        OtpEmailTemplate.RenderedEmail email = template.render("123456", "Your code is %s.");

        assertTrue(email.plainText().contains("Your code is 123456."));
        assertTrue(email.html().contains("123456"));
        assertTrue(email.html().contains("VentourKids"));
        assertTrue(email.html().contains("An toàn trong từng chặng"));
        assertTrue(email.plainText().contains("An toàn trong từng chặng"));
        assertTrue(email.html().contains("<img src=\"https://images.unsplash.com/"));
        assertTrue(email.html().split("https://images.unsplash.com/", -1).length >= 7);
        assertFalse(email.html().contains("src=\"cid:"));
    }

    @Test
    void renderEscapesHtmlOtpValue() {
        OtpEmailTemplate.RenderedEmail email = template.render("<123456>", "Your code is %s.");

        assertTrue(email.html().contains("&lt;123456&gt;"));
        assertFalse(email.html().contains("<123456>"));
    }

    private SpringTemplateEngine templateEngine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");

        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }
}
