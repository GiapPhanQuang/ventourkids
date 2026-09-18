package com.ventourkids.integration.map4d;

import com.ventourkids.security.AccountStatusFilter;
import com.ventourkids.security.jwt.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = Map4dController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = { AccountStatusFilter.class, JwtAuthenticationFilter.class }))
@AutoConfigureMockMvc
@Import(Map4dControllerSecurityTest.MethodSecurityTestConfig.class)
class Map4dControllerSecurityTest {

    private static final String ACTOR_ID = "00000000-0000-4000-8000-000000000001";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private Map4dClient map4dClient;

    @Test
    void autocomplete_deniesUserWithoutDestinationOrOperationPlanManage() throws Exception {
        mockMvc.perform(get("/api/v1/map4d/place/autocomplete")
                .param("input", "Bao tang")
                .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("DESTINATION_VIEW"))))
                .andExpect(status().isForbidden());

        verify(map4dClient, never()).autocomplete(any(), any());
    }

    @Test
    void autocomplete_allowsUserWithDestinationManagePermission() throws Exception {
        when(map4dClient.autocomplete(eq("Bao tang"), eq(5)))
                .thenReturn(Map.of(
                        "status", "OK",
                        "predictions", List.of(Map.of(
                                "place_id", "pid-001",
                                "description", "Bao tang Dan toc hoc Viet Nam"))));

        mockMvc.perform(get("/api/v1/map4d/place/autocomplete")
                .param("input", "Bao tang")
                .param("size", "5")
                .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("DESTINATION_MANAGE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("OK"))
                .andExpect(jsonPath("$.data.predictions[0].place_id").value("pid-001"));
    }

    @Test
    void autocomplete_allowsUserWithOperationPlanManagePermission() throws Exception {
        when(map4dClient.autocomplete(eq("Truong"), any()))
                .thenReturn(Map.of("status", "OK", "predictions", List.of()));

        mockMvc.perform(get("/api/v1/map4d/place/autocomplete")
                .param("input", "Truong")
                .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("OPERATIONPLAN_MANAGE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void autocomplete_allowsUserWithBookingManagePermission() throws Exception {
        when(map4dClient.autocomplete(eq("THCS Nguyen Du"), any()))
                .thenReturn(Map.of("status", "OK", "predictions", List.of()));

        mockMvc.perform(get("/api/v1/map4d/place/autocomplete")
                .param("input", "THCS Nguyen Du")
                .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("BOOKING_MANAGE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }
}
