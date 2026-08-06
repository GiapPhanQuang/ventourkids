package com.ventourkids.features.contact.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.contact.dto.ContactSiteConfigJson;
import com.ventourkids.features.contact.dto.ContactSitePublicResponse;
import com.ventourkids.features.contact.dto.UpdateContactSiteRequest;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.service.SystemPolicyJsonService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContactSiteConfigServiceTest {

    @Mock
    private SystemPolicyJsonService systemPolicyJsonService;

    private ContactSiteConfigService service;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        service = new ContactSiteConfigService(systemPolicyJsonService, objectMapper);
    }

    @Test
    void getPublicConfig_returnsDefaultsWhenMissing() {
        when(systemPolicyJsonService.readAs(eq("CONTACT_SITE"), eq(ContactSiteConfigJson.class)))
                .thenReturn(Optional.empty());

        ContactSitePublicResponse response = service.getPublicConfig();

        assertThat(response.email()).isEqualTo("hello@ventourkids.vn");
        assertThat(response.address()).contains("Hà Nội");
        assertThat(response.formEnabled()).isTrue();
    }

    @Test
    void updateConfig_writesContactSitePolicy() {
        UUID actorId = UUID.randomUUID();
        UpdateContactSiteRequest request = new UpdateContactSiteRequest(
                "sales@ventourkids.vn",
                "+84 24 1234 5678",
                "Hà Nội, Việt Nam",
                "T2–T6",
                "support@ventourkids.vn",
                "privacy@ventourkids.vn",
                "Intro",
                true
        );

        SystemPolicy saved = new SystemPolicy();
        saved.setId(UUID.randomUUID());
        saved.setCode("CONTACT_SITE");
        saved.setValueJsonb(ContactSiteConfigJson.defaults().toJsonNode(objectMapper));

        when(systemPolicyJsonService.writeJson(any(), any(), any(), any(), any(), any()))
                .thenReturn(saved);

        service.updateConfig(actorId, request);

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(systemPolicyJsonService).writeJson(
                eq("PUBLIC_SITE"),
                codeCaptor.capture(),
                eq("Public Contact Site Config"),
                eq("sales@ventourkids.vn"),
                any(),
                eq(actorId)
        );
        assertThat(codeCaptor.getValue()).isEqualTo("CONTACT_SITE");
    }
}
