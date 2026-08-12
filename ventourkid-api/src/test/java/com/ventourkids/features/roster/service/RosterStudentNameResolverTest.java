package com.ventourkids.features.roster.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

/**
 * Tên hiển thị phải là tên thật đã giải mã; bản che trong DB chỉ là phương án dự phòng.
 */
class RosterStudentNameResolverTest {

    private static final String TEST_KEY = "0123456789abcdef0123456789abcdef";

    private RosterStudentNameResolver resolver;
    private String previousKey;

    @BeforeEach
    void setUp() {
        previousKey = System.getProperty("roster.encryption.key");
        System.setProperty("roster.encryption.key", TEST_KEY);
        resolver = new RosterStudentNameResolver(mock(JdbcTemplate.class));
    }

    @AfterEach
    void tearDown() {
        if (previousKey == null) {
            System.clearProperty("roster.encryption.key");
        } else {
            System.setProperty("roster.encryption.key", previousKey);
        }
    }

    @Test
    void tenThatDuocUuTienHonBanChe() {
        String encrypted = new AesStringConverter().convertToDatabaseColumn("Phan Quang Giáp");

        assertEquals("Phan Quang Giáp", resolver.resolve(encrypted, "P***p", 4));
    }

    @Test
    void luiVeBanCheKhiKhongCoTenMaHoa() {
        assertEquals("P***p", resolver.resolve(null, "P***p", 4));
        assertEquals("P***p", resolver.resolve("   ", "P***p", 4));
    }

    @Test
    void giuNguyenGiaTriChuaMaHoaTheoDungHanhViCuaConverter() {
        // AesStringConverter cố ý cho giá trị không phải ciphertext đi qua nguyên vẹn
        // (looksLikeEncryptedPayload = false → trả lại chính nó) để đọc được dữ liệu cũ
        // chưa mã hoá. Resolver phải theo đúng ngữ nghĩa đó, không tự ý lùi về bản che.
        assertEquals("Phan Quang Giáp", resolver.resolve("Phan Quang Giáp", "P***p", 4));
    }

    @Test
    void dungSoThuTuKhiKhongCoTenNao() {
        assertEquals("Học sinh 4", resolver.resolve(null, null, 4));
        assertNull(resolver.resolve(null, null, null));
    }
}
