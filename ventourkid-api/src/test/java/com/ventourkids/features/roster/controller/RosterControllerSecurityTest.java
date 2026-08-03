package com.ventourkids.features.roster.controller;

import com.ventourkids.features.roster.dto.RosterImportResponse;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.service.AccompanyingQueryService;
import com.ventourkids.features.roster.service.BookingRosterAccompanyingService;
import com.ventourkids.features.roster.service.RosterAuthorizationService;
import com.ventourkids.features.roster.service.RosterImportService;
import com.ventourkids.features.roster.service.RosterStudentQueryService;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.common.exception.CustomErrorResponseWriter;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.identity.repository.AccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.oauth2.resource.servlet.OAuth2ResourceServerAutoConfiguration;

@WebMvcTest(controllers = RosterController.class, excludeAutoConfiguration = {SecurityAutoConfiguration.class, OAuth2ResourceServerAutoConfiguration.class})
@AutoConfigureMockMvc(addFilters = false) // Disable actual Spring Security filters, we test authorization logic in controller
class RosterControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RosterImportService rosterImportService;

    @MockitoBean
    private RosterAuthorizationService authorizationService;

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
    private com.ventourkids.security.jwt.JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private com.ventourkids.security.jwt.JwtBlacklistService jwtBlacklistService;

    @MockitoBean
    private com.ventourkids.features.identity.repository.AccountPermissionRepository accountPermissionRepository;

    @MockitoBean
    private com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository accountRoleAssignmentRepository;

    @MockitoBean
    private CustomErrorResponseWriter customErrorResponseWriter;

    @Test
    @WithMockUser(username = "a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11", roles = "SCHOOL_REP")
    void importRoster_Authorized_Returns201() throws Exception {
        UUID bookingId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "test.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "data".getBytes());

        when(authorizationService.canImportRoster(any())).thenReturn(true);
        when(rosterImportService.startAsyncImport(any())).thenReturn(new RosterImportResponse(UUID.randomUUID(),
                RosterImportStatus.STARTED, 0, 0, 0, Collections.emptyList(), Collections.emptyList()));

        mockMvc.perform(multipart("/api/v1/bookings/{bookingId}/rosters/import", bookingId)
                        .file(file))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void importRoster_Guest_Returns401() throws Exception {
        UUID bookingId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "test.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "data".getBytes());

        // Without @WithMockUser, authentication is null in context
        mockMvc.perform(multipart("/api/v1/bookings/{bookingId}/rosters/import", bookingId)
                        .file(file))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11", roles = "PARENT")
    void importRoster_Parent_Returns403() throws Exception {
        UUID bookingId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "test.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "data".getBytes());

        when(authorizationService.canImportRoster(any())).thenReturn(false);

        mockMvc.perform(multipart("/api/v1/bookings/{bookingId}/rosters/import", bookingId)
                        .file(file))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11", roles = "SALES_STAFF")
    void importRoster_SalesStaffNoScope_Returns403() throws Exception {
        UUID bookingId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "test.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "data".getBytes());

        when(authorizationService.canImportRoster(any())).thenReturn(false);

        mockMvc.perform(multipart("/api/v1/bookings/{bookingId}/rosters/import", bookingId)
                        .file(file))
                .andExpect(status().isForbidden());
    }
}
