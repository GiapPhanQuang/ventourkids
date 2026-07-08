package com.ventourkids.features.aiassistant.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.service.AiQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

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

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AiQueryService aiQueryService;

    @MockitoBean
    private com.ventourkids.features.identity.repository.AccountRepository accountRepository;

    @MockitoBean
    private com.ventourkids.security.jwt.JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private com.ventourkids.security.jwt.JwtBlacklistService jwtBlacklistService;

    @MockitoBean
    private com.ventourkids.common.exception.CustomErrorResponseWriter customErrorResponseWriter;

    @Test
    void query_returnsAnswer() throws Exception {
        when(aiQueryService.answerQuestion("What is VentourKids?"))
                .thenReturn(new com.ventourkids.features.aiassistant.dto.AiQueryResponse(
                        "An experiential learning platform.",
                        true,
                        "This answer is based on approved VentourKids knowledge base content only.",
                        List.of(new com.ventourkids.features.aiassistant.dto.AiSourceItem(
                                "About VentourKids",
                                "What is VentourKids?"
                        ))
                ));

        mockMvc.perform(post("/api/v1/ai/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is VentourKids?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("An experiential learning platform."))
                .andExpect(jsonPath("$.grounded").value(true))
                .andExpect(jsonPath("$.sources[0].section").value("About VentourKids"));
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
