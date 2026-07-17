package com.ventourkids.management.blog.service;

import com.ventourkids.common.exception.AppException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

@Component
public class BlogHtmlSanitizer {
    private static final Pattern BLOG_MEDIA_URL = Pattern.compile(
            "^/api/v1/public/blog-media/[0-9a-fA-F-]{36}$");
    private static final Pattern BLOG_MEDIA_URL_TOKEN = Pattern.compile(
            "/api/v1/public/blog-media/[0-9a-fA-F-]{36}");
    private static final String MEDIA_HOST = "https://ventourkids-media.internal";

    private final Safelist safelist = Safelist.relaxed()
            .addTags("figure", "figcaption", "video", "source")
            .addAttributes("img", "alt", "title", "width", "height", "loading")
            .addAttributes("video", "src", "controls", "preload", "poster", "width", "height")
            .addAttributes("source", "src", "type")
            .addAttributes("a", "target")
            .addProtocols("a", "href", "http", "https", "mailto")
            .addProtocols("img", "src", "http", "https")
            .addProtocols("video", "src", "http", "https")
            .addProtocols("video", "poster", "http", "https")
            .addProtocols("source", "src", "http", "https")
            .addEnforcedAttribute("a", "rel", "nofollow noopener noreferrer");

    public String sanitize(String html) {
        if (!StringUtils.hasText(html)) {
            throw new AppException("BLOG_CONTENT_REQUIRED", "Blog content is required", HttpStatus.BAD_REQUEST);
        }
        String tokenized = tokenizeManagedMediaUrls(html);
        String clean = Jsoup.clean(tokenized, "", safelist, new Document.OutputSettings().prettyPrint(false));
        clean = detokenizeManagedMediaUrls(clean);
        Document document = Jsoup.parseBodyFragment(clean);
        document.outputSettings().prettyPrint(false);

        enforceManagedMedia(document, "img", "src");
        enforceManagedMedia(document, "video", "src");
        enforceManagedMedia(document, "video", "poster");
        enforceManagedMedia(document, "source", "src");
        document.select("video").attr("controls", "").attr("preload", "metadata");
        document.select("img").attr("loading", "lazy");

        if (!StringUtils.hasText(document.body().text())
                && document.select("img, video, source").isEmpty()) {
            throw new AppException("BLOG_CONTENT_REQUIRED",
                    "Blog content must contain text or media", HttpStatus.BAD_REQUEST);
        }
        return document.body().html();
    }

    private String tokenizeManagedMediaUrls(String html) {
        var matcher = BLOG_MEDIA_URL_TOKEN.matcher(html);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(builder, MEDIA_HOST + matcher.group());
        }
        matcher.appendTail(builder);
        return builder.toString();
    }

    private String detokenizeManagedMediaUrls(String html) {
        return html.replace(MEDIA_HOST, "");
    }

    private void enforceManagedMedia(Document document, String selector, String attribute) {
        for (Element element : document.select(selector + "[" + attribute + "]")) {
            String url = element.attr(attribute);
            if (!BLOG_MEDIA_URL.matcher(url).matches()) {
                element.remove();
            }
        }
    }
}
