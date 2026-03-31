package com.smartcourier.admin.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcourier.admin.config.SecurityConfig;
import com.smartcourier.admin.dto.DashboardResponse;
import com.smartcourier.admin.dto.HubRequest;
import com.smartcourier.admin.dto.HubResponse;
import com.smartcourier.admin.security.JwtAuthenticationFilter;
import com.smartcourier.admin.service.AdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminController.class)
@Import(SecurityConfig.class)
class AdminControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AdminService adminService;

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
    void dashboardShouldRejectAnonymousUser() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void dashboardShouldRejectCustomerUser() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void dashboardShouldAllowAdminUser() throws Exception {
        when(adminService.getDashboard()).thenReturn(
                new DashboardResponse(5L, Map.of("BOOKED", 2L), 1L, 3L, List.of())
        );

        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDeliveries").value(5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createHubShouldAllowAdminUser() throws Exception {
        HubRequest request = new HubRequest("BLR-01", "Bengaluru", "Karnataka", "India", "Rohit Manager");
        when(adminService.createHub(any())).thenReturn(
                new HubResponse(1L, "BLR-01", "Bengaluru", "Karnataka", "India", "Rohit Manager")
        );

        mockMvc.perform(post("/api/admin/hubs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hubCode").value("BLR-01"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createHubShouldReturnBadRequestForInvalidPayload() throws Exception {
        var invalidRequest = """
                {
                  "hubCode": "",
                  "city": "",
                  "state": "",
                  "country": "",
                  "managerName": ""
                }
                """;

        mockMvc.perform(post("/api/admin/hubs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidRequest))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void dashboardShouldReturnBadRequestWhenServiceThrowsIllegalArgument() throws Exception {
        doThrow(new IllegalArgumentException("Dashboard data unavailable"))
                .when(adminService).getDashboard();

        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Dashboard data unavailable"));
    }
}
