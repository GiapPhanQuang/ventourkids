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
    private RosterStudentQueryService rosterStudentQueryService;

    @MockBean
    private com.ventourkids.features.roster.service.RosterStudentCommandService rosterStudentCommandService;

    @MockBean
    private com.ventourkids.features.roster.service.RosterTemplateDownloadService rosterTemplateDownloadService;

    @MockBean
    private AccompanyingQueryService accompanyingQueryService;

    @MockBean
    private BookingRosterAccompanyingService accompanyingService;

    @MockBean
    private com.ventourkids.features.roster.service.RosterStudentMedicalService rosterStudentMedicalService;

    @MockBean
    private OperationPlanRepository operationPlanRepository;

    @MockBean
    private BookingRepository bookingRepository;

    @MockBean
    private AccountRepository accountRepository;

    @MockBean
    private JwtTokenProvider jwtTokenProvider;

    @MockBean
    private JwtBlacklistService jwtBlacklistService;

    @MockBean
    private com.ventourkids.features.identity.repository.AccountPermissionRepository accountPermissionRepository;

    @MockBean
    private com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository accountRoleAssignmentRepository;

    @MockBean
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
