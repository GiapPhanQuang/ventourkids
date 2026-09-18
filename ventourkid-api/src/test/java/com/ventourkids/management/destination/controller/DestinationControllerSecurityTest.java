package com.ventourkids.management.destination.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.security.AccountStatusFilter;
import com.ventourkids.security.jwt.JwtAuthenticationFilter;
import com.ventourkids.management.destination.dto.CreateDestinationRequest;
import com.ventourkids.management.destination.dto.DestinationResponse;
import com.ventourkids.management.destination.entity.DestinationStatus;
import com.ventourkids.management.destination.service.DestinationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.context.annotation.FilterType;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = DestinationController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = { AccountStatusFilter.class, JwtAuthenticationFilter.class }))
@AutoConfigureMockMvc
@Import(DestinationControllerSecurityTest.MethodSecurityTestConfig.class)
class DestinationControllerSecurityTest {

    private static final String ACTOR_ID = "00000000-0000-4000-8000-000000000001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private DestinationService destinationService;

    @Test
    void createDestination_deniesUserWithoutManagePermission() throws Exception {
        mockMvc.perform(post("/api/v1/destinations")
                .with(csrf())
                .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("DESTINATION_VIEW")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isForbidden());

        verify(destinationService, never()).create(any(), any());
    }

    @Test
    void createDestination_allowsUserWithManagePermission() throws Exception {
        UUID destinationId = UUID.fromString("00000000-0000-4000-8000-000000000099");
        when(destinationService.create(any(CreateDestinationRequest.class), any(UUID.class)))
                .thenReturn(new DestinationResponse(
                        destinationId,
                        "Bao Tang Dan Toc Hoc Viet Nam",
                        null,
                        null,
                        null,
                        "Duong Nguyen Van Huyen, Cau Giay, Ha Noi",
                        null,
                        21.0405,
                        105.7983,
                        DestinationStatus.ACTIVE,
                        Instant.parse("2026-07-15T00:00:00Z"),
                        Instant.parse("2026-07-15T00:00:00Z")));

        mockMvc.perform(post("/api/v1/destinations")
                .with(csrf())
                .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("DESTINATION_MANAGE")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(destinationId.toString()));
    }

    @Test
    void createDestination_rejectsCoordinatesOutsideValidRange() throws Exception {
        CreateDestinationRequest request = validRequest();
        request.setLatitude(91.0);
        request.setLongitude(181.0);

        mockMvc.perform(post("/api/v1/destinations")
                .with(csrf())
                .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("DESTINATION_MANAGE")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verify(destinationService, never()).create(any(), any());
    }

    private CreateDestinationRequest validRequest() {
        CreateDestinationRequest request = new CreateDestinationRequest();
        request.setName("Bao Tang Dan Toc Hoc Viet Nam");
        request.setAddress("Duong Nguyen Van Huyen, Cau Giay, Ha Noi");
        request.setLatitude(21.0405);
        request.setLongitude(105.7983);
        return request;
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }
}
