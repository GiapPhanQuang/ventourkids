package com.ventourkids.features.roster.controller;

import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.common.exception.CustomErrorResponseWriter;
import com.ventourkids.features.roster.service.RosterImportService;
import com.ventourkids.features.roster.service.RosterAuthorizationService;
import com.ventourkids.security.jwt.JwtBlacklistService;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RosterController.class)
@AutoConfigureMockMvc(addFilters = false)
class RosterControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RosterImportService rosterImportService;

    @MockBean
    private RosterAuthorizationService rosterAuthorizationService;

    @MockBean
    private AccountRepository accountRepository;

    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    @MockBean
    private JwtBlacklistService jwtBlacklistService;

    @MockBean
    private CustomErrorResponseWriter customErrorResponseWriter;

    @BeforeEach
    void setUp() {
        when(rosterAuthorizationService.canImportRoster(any())).thenReturn(true);
    }

    @Test
    @WithMockUser(roles = "SCHOOL_REPRESENTATIVE")
    void returnsCreatedForSuccessfulImport() throws Exception {
        UUID batchId = UUID.randomUUID();
        when(rosterImportService.importRoster(any())).thenReturn(new RosterImportResponse(
                batchId, RosterImportStatus.SUCCESS, 1, 1, 0, 1, List.of(), List.of()));

        mockMvc.perform(multipart("/api/v1/bookings/{bookingId}/rosters/import", UUID.randomUUID())
                        .file(file())
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.importBatchId").value(batchId.toString()));
    }

    @Test
    @WithMockUser(roles = "SCHOOL_REPRESENTATIVE")
    void returnsOkForPartialSuccess() throws Exception {
        when(rosterImportService.importRoster(any())).thenReturn(new RosterImportResponse(
                UUID.randomUUID(), RosterImportStatus.PARTIAL_SUCCESS, 2, 1, 1, 0, List.of(), List.of()));

        mockMvc.perform(multipart("/api/v1/bookings/{bookingId}/rosters/import", UUID.randomUUID())
                        .file(file())
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIAL_SUCCESS"));
    }

    @Test
    @WithMockUser(roles = "SALES_STAFF")
    void rejectsSalesStaffByDefault() throws Exception {
        when(rosterAuthorizationService.canImportRoster(any())).thenReturn(false);
        mockMvc.perform(multipart("/api/v1/bookings/{bookingId}/rosters/import", UUID.randomUUID())
                        .file(file())
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    private MockMultipartFile file() {
        return new MockMultipartFile("file", "roster.csv", "text/csv",
                "fullName,parentPhone,dateOfBirth,className\nStudent,0901234567,2015-01-01,6A1\n".getBytes());
    }
}
