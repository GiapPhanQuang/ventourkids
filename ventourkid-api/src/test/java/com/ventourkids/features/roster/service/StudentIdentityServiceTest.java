package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit test cho {@link StudentIdentityService} — sinh khoá định danh ổn định, KHÔNG lộ PII.
 * Service thuần (không dependency).
 */
class StudentIdentityServiceTest {

    private final StudentIdentityService service = new StudentIdentityService();
    private final UUID schoolId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();

    private RosterRow row(String fullName, String code, String identity, LocalDate dob, String phone) {
        return new RosterRow(1, fullName, code, identity, dob, "M", "PH", phone, "6A", null);
    }

    private static final String HEX64 = "[0-9a-f]{64}";

    @Test
    void duplicateKey_prefersStudentCode() {
        assertThat(service.duplicateKey(schoolId, row("An", "hs001", "079", null, "09")))
                .isEqualTo("CODE:HS001");
    }

    @Test
    void duplicateKey_thenIdentityNumber_thenFallbackHash() {
        assertThat(service.duplicateKey(schoolId, row("An", null, "079300123", null, "09")))
                .startsWith("IDENTITY:").matches("IDENTITY:" + HEX64);
        assertThat(service.duplicateKey(schoolId, row("An", null, null, LocalDate.of(2015, 1, 1), "09")))
                .startsWith("HASH:").matches("HASH:" + HEX64);
    }

    @Test
    void studentCodeHash_nullWhenBlank_elseDeterministicAndSchoolScoped() {
        assertThat(service.studentCodeHash(schoolId, row("An", "  ", null, null, null))).isNull();
        String a = service.studentCodeHash(schoolId, row("An", "hs1", null, null, null));
        assertThat(a).matches(HEX64);
        assertThat(a).isEqualTo(service.studentCodeHash(schoolId, row("An", "HS1", null, null, null)));
        assertThat(a).isNotEqualTo(service.studentCodeHash(UUID.randomUUID(), row("An", "hs1", null, null, null)));
    }

    @Test
    void normalizePhoneForLookup_stripsPrefixesAndNonDigits() {
        assertThat(service.normalizePhoneForLookup("0084912345678")).isEqualTo("0912345678");
        assertThat(service.normalizePhoneForLookup("84912345678")).isEqualTo("0912345678");
        assertThat(service.normalizePhoneForLookup("+84 912 345 678")).isEqualTo("0912345678");
        assertThat(service.normalizePhoneForLookup("0912-345-678")).isEqualTo("0912345678");
        assertThat(service.normalizePhoneForLookup("   ")).isEmpty();
    }

    @Test
    void parentPhoneHash_normalizesSoDifferentFormatsCollide() {
        assertThat(service.parentPhoneHash(schoolId, "  ")).isNull();
        String a = service.parentPhoneHash(schoolId, "+84912345678");
        String b = service.parentPhoneHash(schoolId, "0912 345 678");
        assertThat(a).matches(HEX64).isEqualTo(b);
    }

    @Test
    void identityNumberHash_nullWhenBlank_elseDeterministic() {
        assertThat(service.identityNumberHash(schoolId, "")).isNull();
        assertThat(service.identityNumberHash(schoolId, "079300123456"))
                .matches(HEX64)
                .isEqualTo(service.identityNumberHash(schoolId, "  079300123456  "));
    }

    @Test
    void fallbackKeyHash_nullWhenAnyKeyFieldMissing() {
        assertThat(service.fallbackKeyHash(planId, null, LocalDate.now(), "0912345678")).isNull();
        assertThat(service.fallbackKeyHash(planId, "An", null, "0912345678")).isNull();
        assertThat(service.fallbackKeyHash(planId, "An", LocalDate.now(), "  ")).isNull();
        assertThat(service.fallbackKeyHash(planId, "An", LocalDate.of(2015, 1, 1), "0912345678")).matches(HEX64);
    }

    @Test
    void rosterIdentityHash_prefersCodeOverIdentityOverComposite() {
        String byCode = service.rosterIdentityHash(planId, schoolId, row("An", "hs1", "079", LocalDate.now(), "09"));
        String byIdentity = service.rosterIdentityHash(planId, schoolId, row("An", null, "079", LocalDate.now(), "09"));
        assertThat(byCode).matches(HEX64);
        assertThat(byCode).isNotEqualTo(byIdentity);
    }

    @Test
    void accompanyingIdentityHash_phoneBranchDiffersFromNameBranch() {
        String withPhone = service.accompanyingIdentityHash(
                planId, AccompanyingParticipantRole.HOMEROOM_TEACHER, "Cô A", "0912345678");
        String noPhone = service.accompanyingIdentityHash(
                planId, AccompanyingParticipantRole.HOMEROOM_TEACHER, "Cô A", null);
        assertThat(withPhone).matches(HEX64).isNotEqualTo(noPhone);
    }

    @Test
    void fileHash_isSha256Hex_knownVector() {
        // SHA-256("abc")
        assertThat(service.fileHash("abc".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
