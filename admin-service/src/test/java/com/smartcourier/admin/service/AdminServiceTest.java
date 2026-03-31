package com.smartcourier.admin.service;

import com.smartcourier.admin.dto.DashboardResponse;
import com.smartcourier.admin.dto.DeliveryAdminResponse;
import com.smartcourier.admin.dto.DeliveryStatusUpdateRequest;
import com.smartcourier.admin.dto.HubRequest;
import com.smartcourier.admin.dto.TrackingEventSummary;
import com.smartcourier.admin.dto.UserSummaryResponse;
import com.smartcourier.admin.entity.Hub;
import com.smartcourier.admin.integration.AuthClient;
import com.smartcourier.admin.integration.DeliveryClient;
import com.smartcourier.admin.integration.TrackingClient;
import com.smartcourier.admin.repository.HubRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private DeliveryClient deliveryClient;
    @Mock
    private TrackingClient trackingClient;
    @Mock
    private AuthClient authClient;
    @Mock
    private HubRepository hubRepository;

    @InjectMocks
    private AdminService adminService;

    @Test
    void getDashboardShouldAggregateExternalAndRepositoryData() {
        when(deliveryClient.getSummary()).thenReturn(Map.of(
                "totalDeliveries", 4,
                "byStatus", Map.of("BOOKED", 2, "DELIVERED", 2)
        ));
        when(hubRepository.count()).thenReturn(3L);
        when(authClient.getUsers()).thenReturn(List.of(
                new UserSummaryResponse(1L, "Asha", "asha@example.com", "9999999999", Set.of("ROLE_CUSTOMER"), Instant.now()),
                new UserSummaryResponse(2L, "Admin", "admin@example.com", "8888888888", Set.of("ROLE_ADMIN"), Instant.now())
        ));
        when(trackingClient.getRecentTrackingEvents()).thenReturn(List.of(
                new TrackingEventSummary("TRK1", "BOOKED", "Bengaluru", "Created", Instant.now())
        ));

        DashboardResponse dashboard = adminService.getDashboard();

        assertThat(dashboard.totalDeliveries()).isEqualTo(4);
        assertThat(dashboard.deliveryStatusCounts()).containsEntry("BOOKED", 2L).containsEntry("DELIVERED", 2L);
        assertThat(dashboard.totalHubs()).isEqualTo(3);
        assertThat(dashboard.totalUsers()).isEqualTo(2);
        assertThat(dashboard.recentTrackingEvents()).hasSize(1);
    }

    @Test
    void getDashboardShouldHandleMissingStatusMap() {
        when(deliveryClient.getSummary()).thenReturn(Map.of("totalDeliveries", 1));
        when(hubRepository.count()).thenReturn(0L);
        when(authClient.getUsers()).thenReturn(List.of());
        when(trackingClient.getRecentTrackingEvents()).thenReturn(List.of());

        DashboardResponse dashboard = adminService.getDashboard();

        assertThat(dashboard.totalDeliveries()).isEqualTo(1);
        assertThat(dashboard.deliveryStatusCounts()).isEmpty();
    }

    @Test
    void getDeliveriesShouldDelegateToDeliveryClient() {
        when(deliveryClient.getAllDeliveries()).thenReturn(List.of(
                new DeliveryAdminResponse(1L, "TRK1", 1L, "a@x.com", "EXPRESS", "BOOKED", BigDecimal.valueOf(100), "AUTH1")
        ));

        var deliveries = adminService.getDeliveries();

        assertThat(deliveries).hasSize(1);
        assertThat(deliveries.get(0).trackingNumber()).isEqualTo("TRK1");
    }

    @Test
    void resolveExceptionShouldDelegateToDeliveryClient() {
        DeliveryStatusUpdateRequest request = new DeliveryStatusUpdateRequest("DELIVERED", "Resolved");
        DeliveryAdminResponse response = new DeliveryAdminResponse(
                1L, "TRK1", 1L, "a@x.com", "EXPRESS", "DELIVERED", BigDecimal.valueOf(100), "AUTH1"
        );
        when(deliveryClient.resolve(1L, request)).thenReturn(response);

        var resolved = adminService.resolveException(1L, request);

        assertThat(resolved.status()).isEqualTo("DELIVERED");
    }

    @Test
    void getReportShouldAggregateRevenueAndStatuses() {
        when(deliveryClient.getAllDeliveries()).thenReturn(List.of(
                new DeliveryAdminResponse(1L, "TRK1", 1L, "a@x.com", "EXPRESS", "DELIVERED", BigDecimal.valueOf(100), "AUTH1"),
                new DeliveryAdminResponse(2L, "TRK2", 2L, "b@x.com", "DOMESTIC", "DELAYED", BigDecimal.valueOf(150), "AUTH2")
        ));

        var report = adminService.getReport();

        assertThat(report.totalDeliveries()).isEqualTo(2);
        assertThat(report.deliveredCount()).isEqualTo(1);
        assertThat(report.delayedCount()).isEqualTo(1);
        assertThat(report.totalRevenue()).isEqualByComparingTo("250");
    }

    @Test
    void getHubsShouldMapEntitiesToResponses() {
        Hub hub = new Hub();
        hub.setId(1L);
        hub.setHubCode("BLR-01");
        hub.setCity("Bengaluru");
        hub.setState("Karnataka");
        hub.setCountry("India");
        hub.setManagerName("Rohit");
        when(hubRepository.findAll()).thenReturn(List.of(hub));

        var hubs = adminService.getHubs();

        assertThat(hubs).hasSize(1);
        assertThat(hubs.get(0).hubCode()).isEqualTo("BLR-01");
    }

    @Test
    void createHubShouldPersistAndReturnResponse() {
        HubRequest request = new HubRequest("BLR-01", "Bengaluru", "Karnataka", "India", "Rohit");
        Hub saved = new Hub();
        saved.setId(1L);
        saved.setHubCode(request.hubCode());
        saved.setCity(request.city());
        saved.setState(request.state());
        saved.setCountry(request.country());
        saved.setManagerName(request.managerName());
        when(hubRepository.save(any(Hub.class))).thenReturn(saved);

        var response = adminService.createHub(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.managerName()).isEqualTo("Rohit");
    }

    @Test
    void getUsersShouldDelegateToAuthClient() {
        when(authClient.getUsers()).thenReturn(List.of(
                new UserSummaryResponse(1L, "Asha", "asha@example.com", "9999999999", Set.of("ROLE_CUSTOMER"), Instant.now())
        ));

        var users = adminService.getUsers();

        assertThat(users).hasSize(1);
        assertThat(users.get(0).email()).isEqualTo("asha@example.com");
    }
}
