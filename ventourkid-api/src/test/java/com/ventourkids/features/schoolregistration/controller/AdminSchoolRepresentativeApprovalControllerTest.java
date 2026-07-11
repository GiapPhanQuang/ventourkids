package com.ventourkids.features.schoolregistration.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.CustomErrorResponseWriter;
import com.ventourkids.features.identity.entity.RegistrationRequestStatus;
import com.ventourkids.features.schoolregistration.dto.AdminFinalRejectRequest;
import com.ventourkids.features.schoolregistration.dto.AdminRequestRevisionRequest;
import com.ventourkids.features.schoolregistration.dto.SchoolRepRegistrationDto;
import com.ventourkids.features.schoolregistration.service.AdminSchoolRepresentativeApprovalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminSchoolRepresentativeApprovalController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminSchoolRepresentativeApprovalControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminSchoolRepresentativeApprovalService service;

    @MockitoBean
    private com.ventourkids.features.identity.repository.AccountRepository accountRepository;
    
    @MockitoBean
    private com.ventourkids.security.jwt.JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private com.ventourkids.security.jwt.JwtBlacklistService jwtBlacklistService;

    @MockitoBean
    private CustomErrorResponseWriter customErrorResponseWriter;

    @Autowired
    private ObjectMapper objectMapper;
    
    private Authentication authentication;
    private UUID adminId;

    @BeforeEach
    void setUp() {
        adminId = UUID.randomUUID();
        authentication = mock(Authentication.class);
        SecurityContext securityContext = mock(SecurityContext.class);
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getName()).thenReturn(adminId.toString());
        SecurityContextHolder.setContext(securityContext);
    }

    @Test
    @WithMockUser(authorities = "APPROVAL_VIEW")
    void getRegistrations_success() throws Exception {
        UUID requestId = UUID.randomUUID();
        SchoolRepRegistrationDto dto = new SchoolRepRegistrationDto(
                requestId, "John Doe", "Test School", "test@test.com", "123",
                RegistrationRequestStatus.PENDING_ADMIN_APPROVAL, Instant.now(),
                "Principal", "Admin", null, "123 Main St", "123456789", "school@test.com", "www.test.com",
                com.ventourkids.features.identity.entity.SchoolStatus.PENDING_VERIFICATION, false);
                
        when(service.getRegistrations(any(), any())).thenReturn(new PageImpl<>(List.of(dto)));

        mockMvc.perform(get("/api/v1/admin/school-registrations")
                        .param("status", "PENDING_ADMIN_APPROVAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(requestId.toString()));
    }

    @Test
    @WithMockUser(authorities = "APPROVAL_VIEW")
    void approveRegistration_success() throws Exception {
        UUID requestId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/admin/school-registrations/{id}/approve", requestId)
                        .with(csrf())
                        .principal(authentication))
                .andExpect(status().isOk());

        verify(service).approveRegistration(requestId, adminId);
    }

    @Test
    @WithMockUser(authorities = "APPROVAL_VIEW")
    void requestRevision_success() throws Exception {
        UUID requestId = UUID.randomUUID();
        
        AdminRequestRevisionRequest requestBody = new AdminRequestRevisionRequest("Need better document");

        mockMvc.perform(post("/api/v1/admin/school-registrations/{id}/request-revision", requestId)
                        .with(csrf())
                        .principal(authentication)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk());

        verify(service).requestRevision(requestId, adminId, "Need better document");
    }

    @Test
    @WithMockUser(authorities = "APPROVAL_VIEW")
    void rejectRegistration_success() throws Exception {
        UUID requestId = UUID.randomUUID();
        
        AdminFinalRejectRequest requestBody = new AdminFinalRejectRequest("Not a real school");

        mockMvc.perform(post("/api/v1/admin/school-registrations/{id}/reject", requestId)
                        .with(csrf())
                        .principal(authentication)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk());

        verify(service).rejectRegistration(requestId, adminId, "Not a real school");
    }
}
