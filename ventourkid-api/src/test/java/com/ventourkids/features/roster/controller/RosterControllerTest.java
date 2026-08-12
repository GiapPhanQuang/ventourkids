package com.ventourkids.features.roster.controller;

import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.repository.AccountRepository;
import com.ventourkids.common.exception.CustomErrorResponseWriter;
import com.ventourkids.features.roster.service.AccompanyingQueryService;
import com.ventourkids.features.roster.service.BookingRosterAccompanyingService;
import com.ventourkids.features.roster.service.RosterImportService;
import com.ventourkids.features.roster.service.RosterAuthorizationService;
import com.ventourkids.features.roster.service.RosterStudentQueryService;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.security.jwt.JwtBlacklistService;
import com.ventourkids.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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

    @MockitoBean
    private RosterImportService rosterImportService;

    @MockitoBean
    private RosterAuthorizationService rosterAuthorizationService;

    @MockitoBean
    private RosterStudentQueryService rosterStudentQueryService;

    @MockitoBean
    private com.ventourkids.features.roster.service.RosterStudentCommandService rosterStudentCommandService;

    @MockitoBean
    private com.ventourkids.features.roster.service.RosterTemplateDownloadService rosterTemplateDownloadService;

    @MockitoBean
    private AccompanyingQueryService accompanyingQueryService;

    @MockitoBean
    private BookingRosterAccompanyingService accompanyingService;

    @MockitoBean
    private com.ventourkids.features.roster.service.RosterStudentMedicalService rosterStudentMedicalService;

    @MockitoBean
    private OperationPlanRepository operationPlanRepository;

    @MockitoBean
    private BookingRepository bookingRepository;

    @MockitoBean
    private AccountRepository accountRepository;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private JwtBlacklistService jwtBlacklistService;

    @MockitoBean
    private com.ventourkids.features.identity.repository.AccountPermissionRepository accountPermissionRepository;

    @MockitoBean
    private com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository accountRoleAssignmentRepository;

    @MockitoBean
    private CustomErrorResponseWriter customErrorResponseWriter;

    @BeforeEach
    void setUp() {
        when(rosterAuthorizationService.canImportRoster(any())).thenReturn(true);
    }

    @Test
    @WithMockUser(roles = "SCHOOL_REPRESENTATIVE")
    void returnsAcceptedWhenImportStarts() throws Exception {
        UUID batchId = UUID.randomUUID();
        when(rosterImportService.startAsyncImport(any())).thenReturn(new RosterImportResponse(
                batchId, RosterImportStatus.STARTED, 0, 0, 0, List.of(), List.of()));

        mockMvc.perform(multipart("/api/v1/bookings/{bookingId}/rosters/import", UUID.randomUUID())
                        .file(file())
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .with(csrf()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("STARTED"))
                .andExpect(jsonPath("$.data.importBatchId").value(batchId.toString()));
    }

    @Test
    @WithMockUser(roles = "SCHOOL_REPRESENTATIVE")
    void returnsAcceptedForAsyncImport() throws Exception {
        when(rosterImportService.startAsyncImport(any())).thenReturn(new RosterImportResponse(
                UUID.randomUUID(), RosterImportStatus.STARTED, 0, 0, 0, List.of(), List.of()));

        mockMvc.perform(multipart("/api/v1/bookings/{bookingId}/rosters/import", UUID.randomUUID())
                        .file(file())
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .with(csrf()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("STARTED"));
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
                """
                        fullName,parentPhone,dateOfBirth,className,identityNumber,studentCode,gender
                        Student,0901234567,2015-01-01,6A1,,S001,Nam
                        """.getBytes());
    }
}
