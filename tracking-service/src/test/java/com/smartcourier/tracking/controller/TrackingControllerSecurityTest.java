package com.smartcourier.tracking.controller;

import com.smartcourier.tracking.config.SecurityConfig;
import com.smartcourier.tracking.dto.TrackingEventResponse;
import com.smartcourier.tracking.dto.TrackingTimelineResponse;
import com.smartcourier.tracking.security.JwtAuthenticationFilter;
import com.smartcourier.tracking.security.JwtUserPrincipal;
import com.smartcourier.tracking.service.TrackingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TrackingController.class)
@Import(SecurityConfig.class)
class TrackingControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TrackingService trackingService;

    @MockBean
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @BeforeEach
    void setUp() throws Exception {
        doAnswer(invocation -> {
            var request = invocation.getArgument(0, jakarta.servlet.ServletRequest.class);
            var response = invocation.getArgument(1, jakarta.servlet.ServletResponse.class);
            var chain = invocation.getArgument(2, jakarta.servlet.FilterChain.class);
            chain.doFilter(request, response);
            return null;
        }).when(jwtAuthenticationFilter).doFilter(any(), any(), any());
    }

    @Test
    void trackShouldRejectAnonymousUser() throws Exception {
        mockMvc.perform(get("/api/tracking/TRK-123456"))
                .andExpect(status().isForbidden());
    }

    @Test
    void trackShouldAllowAuthenticatedUser() throws Exception {
        when(trackingService.getTimeline("TRK-123456")).thenReturn(
                new TrackingTimelineResponse(
                        "TRK-123456",
                        List.of(new TrackingEventResponse(
                                "TRK-123456",
                                "BOOKED",
                                "Bengaluru",
                                "Delivery created",
                                Instant.now()
                        ))
                )
        );

        mockMvc.perform(get("/api/tracking/TRK-123456")
                        .with(authentication(customerAuthentication())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trackingNumber").value("TRK-123456"))
                .andExpect(jsonPath("$.events[0].status").value("BOOKED"));
    }

    @Test
    void recentShouldAllowAuthenticatedUser() throws Exception {
        when(trackingService.getRecentEvents()).thenReturn(List.of(
                new TrackingEventResponse("TRK-123456", "IN_TRANSIT", "Hyderabad", "Scanned at hub", Instant.now())
        ));

        mockMvc.perform(get("/api/tracking/internal/recent")
                        .with(authentication(customerAuthentication())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].trackingNumber").value("TRK-123456"));
    }

    @Test
    void uploadDocumentShouldReturnBadRequestForInvalidPayload() throws Exception {
        var invalidRequest = """
                {
                  "deliveryId": null,
                  "trackingNumber": "",
                  "documentType": "",
                  "fileName": "",
                  "contentType": "",
                  "storageUrl": ""
                }
                """;

        mockMvc.perform(post("/api/tracking/documents/upload")
                        .with(authentication(customerAuthentication()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidRequest))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"));
    }

    @Test
    void proofShouldReturnBadRequestWhenServiceThrowsIllegalArgument() throws Exception {
        doThrow(new IllegalArgumentException("Proof not found"))
                .when(trackingService).getProof(999L);

        mockMvc.perform(get("/api/tracking/999/proof")
                        .with(authentication(customerAuthentication())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Proof not found"));
    }

    private UsernamePasswordAuthenticationToken customerAuthentication() {
        JwtUserPrincipal principal = new JwtUserPrincipal(10L, "customer@example.com", List.of("ROLE_CUSTOMER"));
        return new UsernamePasswordAuthenticationToken(principal, null, List.of(() -> "ROLE_CUSTOMER"));
    }
}
