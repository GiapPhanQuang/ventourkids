package com.ventourkids.features.aiassistant.controller;


import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.service.AiClientContextResolver;
import com.ventourkids.features.aiassistant.service.AiQueryRateLimitService;
import com.ventourkids.features.aiassistant.service.AiQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AiQueryController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(com.ventourkids.common.exception.GlobalExceptionHandler.class)
class AiQueryControllerTest {

    @Autowired
    private MockMvc mockMvc;


    @MockitoBean
    private AiQueryService aiQueryService;

    @MockitoBean
    private AiQueryRateLimitService rateLimitService;

    @MockitoBean
    private AiClientContextResolver clientContextResolver;

    @MockitoBean
    private com.ventourkids.features.identity.repository.AccountRepository accountRepository;

    @MockitoBean
    private com.ventourkids.security.jwt.JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private com.ventourkids.security.jwt.JwtBlacklistService jwtBlacklistService;

    @MockitoBean
    private com.ventourkids.features.identity.repository.AccountPermissionRepository accountPermissionRepository;

    @MockitoBean
    private com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository accountRoleAssignmentRepository;

    @MockitoBean
    private com.ventourkids.common.exception.CustomErrorResponseWriter customErrorResponseWriter;

    @Test
    void query_returnsAnswer() throws Exception {
        when(clientContextResolver.resolve(any())).thenReturn(AiQueryClientContext.anonymous("127.0.0.1"));
        when(aiQueryService.answerQuestion(eq("What is VentourKids?"), any(AiQueryClientContext.class)))
                .thenReturn(new com.ventourkids.features.aiassistant.dto.AiQueryResponse(
                        "An experiential learning platform.",
                        true,
                        null,
                        java.util.List.of()
                ));

        mockMvc.perform(post("/api/v1/ai/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is VentourKids?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("An experiential learning platform."))
                .andExpect(jsonPath("$.grounded").value(true));
    }

    @Test
    void query_rejectsBlankQuestion() throws Exception {
        mockMvc.perform(post("/api/v1/ai/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
