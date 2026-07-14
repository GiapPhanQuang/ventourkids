package com.ventourkids.integration.trackasia;

import com.ventourkids.security.AccountStatusFilter;
import com.ventourkids.security.jwt.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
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
        controllers = TrackAsiaController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = { AccountStatusFilter.class, JwtAuthenticationFilter.class }))
@AutoConfigureMockMvc
@Import(TrackAsiaControllerSecurityTest.MethodSecurityTestConfig.class)
class TrackAsiaControllerSecurityTest {

    private static final String ACTOR_ID = "00000000-0000-4000-8000-000000000001";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TrackAsiaClient trackAsiaClient;

    @Test
    void autocomplete_deniesUserWithoutDestinationManagePermission() throws Exception {
        mockMvc.perform(get("/api/v1/trackasia/place/autocomplete")
                .param("input", "Bao tang")
                .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("DESTINATION_VIEW"))))
                .andExpect(status().isForbidden());

        verify(trackAsiaClient, never()).autocomplete(any(), any());
    }

    @Test
    void autocomplete_allowsUserWithDestinationManagePermission() throws Exception {
        when(trackAsiaClient.autocomplete(eq("Bao tang"), eq(5)))
                .thenReturn(Map.of(
                        "status", "OK",
                        "predictions", List.of(Map.of(
                                "place_id", "pid-001",
                                "description", "Bao tang Dan toc hoc Viet Nam"))));

        mockMvc.perform(get("/api/v1/trackasia/place/autocomplete")
                .param("input", "Bao tang")
                .param("size", "5")
                .with(user(ACTOR_ID).authorities(new SimpleGrantedAuthority("DESTINATION_MANAGE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("OK"))
                .andExpect(jsonPath("$.data.predictions[0].place_id").value("pid-001"));
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }
}
