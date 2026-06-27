package com.ventourkids.features.identity.schoolregistration.service;

import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolDedupeKey;
import com.ventourkids.features.identity.repository.SchoolDedupeKeyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class SchoolDeduplicationService {

    private final SchoolDedupeKeyRepository dedupeKeyRepository;

    public SchoolDeduplicationService(SchoolDedupeKeyRepository dedupeKeyRepository) {
        this.dedupeKeyRepository = dedupeKeyRepository;
    }

    @Transactional
    public void generateAndSaveKeys(School school) {
        dedupeKeyRepository.deleteBySchoolId(school.getId());
        
        List<SchoolDedupeKey> keys = new ArrayList<>();
        
        // 1. NORMALIZED_NAME
        if (school.getName() != null) {
            keys.add(createKey(school, "NORMALIZED_NAME", normalizeName(school.getName())));
        }
        
        // 2. EMAIL_DOMAIN
        if (school.getEmail() != null && school.getEmail().contains("@")) {
            String domain = school.getEmail().substring(school.getEmail().indexOf("@") + 1).toLowerCase().trim();
            if (!domain.isEmpty()) {
                keys.add(createKey(school, "EMAIL_DOMAIN", domain));
            }
        }
        
        // 3. PHONE_CLEANED
        if (school.getPhone() != null) {
            String cleanedPhone = school.getPhone().replaceAll("\\D", "");
            if (cleanedPhone.length() >= 9) {
                cleanedPhone = cleanedPhone.substring(cleanedPhone.length() - 9);
                keys.add(createKey(school, "PHONE_CLEANED", cleanedPhone));
            }
        }
        
        // 4. WEBSITE_DOMAIN
        if (school.getWebsiteUrl() != null && !school.getWebsiteUrl().isBlank()) {
            String domain = extractDomain(school.getWebsiteUrl());
            if (domain != null && !domain.isEmpty()) {
                keys.add(createKey(school, "WEBSITE_DOMAIN", domain));
            }
        }
        
        dedupeKeyRepository.saveAll(keys);
    }

    public Optional<School> findPotentialDuplicate(School candidateSchool) {
        // Implement logic to find duplicates. For example, if multiple keys match.
        // A simple approach is finding if any key matches another active school.
        List<SchoolDedupeKey> keysToTest = new ArrayList<>();
        if (candidateSchool.getName() != null) {
            keysToTest.add(createKey(candidateSchool, "NORMALIZED_NAME", normalizeName(candidateSchool.getName())));
        }
        if (candidateSchool.getPhone() != null) {
            String cleanedPhone = candidateSchool.getPhone().replaceAll("\\D", "");
            if (cleanedPhone.length() >= 9) {
                keysToTest.add(createKey(candidateSchool, "PHONE_CLEANED", cleanedPhone.substring(cleanedPhone.length() - 9)));
            }
        }
        
        for (SchoolDedupeKey testKey : keysToTest) {
            List<SchoolDedupeKey> existing = dedupeKeyRepository.findByKeyTypeAndKeyValue(testKey.getKeyType(), testKey.getKeyValue());
            if (!existing.isEmpty()) {
                // Return the first match's school
                return existing.stream()
                        .map(SchoolDedupeKey::getSchool)
                        .filter(s -> !s.getId().equals(candidateSchool.getId()))
                        .findFirst();
            }
        }
        
        return Optional.empty();
    }

    private SchoolDedupeKey createKey(School school, String type, String value) {
        SchoolDedupeKey key = new SchoolDedupeKey();
        key.setSchool(school);
        key.setKeyType(type);
        key.setKeyValue(value);
        return key;
    }

    private String normalizeName(String name) {
        if (name == null) return "";
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFD);
        normalized = normalized.replaceAll("\\p{M}", "");
        normalized = normalized.toLowerCase();
        normalized = normalized.replaceAll("[^a-z0-9\\s]", "");
        
        // Remove common stop words for Vietnamese schools
        String[] stopWords = {"truong", "thcs", "thpt", "tieu hoc", "trung hoc co so", "trung hoc pho thong", "mam non"};
        for (String word : stopWords) {
            normalized = normalized.replace(word, "");
        }
        
        return normalized.trim().replaceAll("\\s+", " ");
    }

    private String extractDomain(String url) {
        try {
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "http://" + url;
            }
            URI uri = new URI(url);
            String domain = uri.getHost();
            if (domain == null) return null;
            return domain.startsWith("www.") ? domain.substring(4) : domain;
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
