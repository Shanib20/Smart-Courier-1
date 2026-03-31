package com.smartcourier.delivery.service;

import com.smartcourier.delivery.dto.AddressRequest;
import com.smartcourier.delivery.dto.CreateDeliveryRequest;
import com.smartcourier.delivery.dto.PackageRequest;
import com.smartcourier.delivery.dto.PaymentAuthorizationResponse;
import com.smartcourier.delivery.dto.StatusUpdateRequest;
import com.smartcourier.delivery.entity.AddressEmbeddable;
import com.smartcourier.delivery.entity.Delivery;
import com.smartcourier.delivery.entity.DeliveryStatus;
import com.smartcourier.delivery.entity.PackageEmbeddable;
import com.smartcourier.delivery.entity.ServiceType;
import com.smartcourier.delivery.integration.PaymentGatewayClient;
import com.smartcourier.delivery.repository.DeliveryRepository;
import com.smartcourier.delivery.security.JwtUserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryServiceTest {

    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private PaymentGatewayClient paymentGatewayClient;
    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private DeliveryService deliveryService;

    @Test
    void createDeliveryShouldAuthorizePaymentAndPersistBooking() {
        CreateDeliveryRequest request = new CreateDeliveryRequest(
                new AddressRequest("Sender", "9999999999", "Street 1", null, "Pune", "MH", "India", "411001"),
                new AddressRequest("Receiver", "8888888888", "Street 2", null, "Delhi", "DL", "India", "110001"),
                new PackageRequest("Documents", BigDecimal.valueOf(2), BigDecimal.valueOf(10), BigDecimal.valueOf(5), BigDecimal.valueOf(3), false),
                ServiceType.EXPRESS,
                LocalDate.now().plusDays(1),
                BigDecimal.valueOf(1000)
        );
        JwtUserPrincipal principal = new JwtUserPrincipal(1L, "customer@example.com", List.of("ROLE_CUSTOMER"));
        when(paymentGatewayClient.authorize(any())).thenReturn(new PaymentAuthorizationResponse(true, "AUTH-1", "OK"));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> {
            Delivery saved = invocation.getArgument(0);
            saved.setId(50L);
            return saved;
        });

        var response = deliveryService.createDelivery(request, principal);

        ArgumentCaptor<Delivery> captor = ArgumentCaptor.forClass(Delivery.class);
        verify(deliveryRepository).save(captor.capture());
        assertThat(captor.getValue().getCustomerEmail()).isEqualTo("customer@example.com");
        assertThat(response.status().name()).isEqualTo("BOOKED");
        assertThat(response.paymentReference()).isEqualTo("AUTH-1");
    }

    @Test
    void getMyDeliveriesShouldReturnMappedResponses() {
        when(deliveryRepository.findByCustomerIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(buildDelivery(10L, 1L, "customer@example.com")));

        var deliveries = deliveryService.getMyDeliveries(new JwtUserPrincipal(1L, "customer@example.com", List.of("ROLE_CUSTOMER")));

        assertThat(deliveries).hasSize(1);
        assertThat(deliveries.get(0).id()).isEqualTo(10L);
    }

    @Test
    void getDeliveryShouldAllowOwner() {
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(buildDelivery(10L, 1L, "customer@example.com")));

        var delivery = deliveryService.getDelivery(10L, new JwtUserPrincipal(1L, "customer@example.com", List.of("ROLE_CUSTOMER")));

        assertThat(delivery.id()).isEqualTo(10L);
        assertThat(delivery.customerEmail()).isEqualTo("customer@example.com");
    }

    @Test
    void getDeliveryShouldAllowAdmin() {
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(buildDelivery(10L, 1L, "customer@example.com")));

        var delivery = deliveryService.getDelivery(10L, new JwtUserPrincipal(99L, "admin@example.com", List.of("ROLE_ADMIN")));

        assertThat(delivery.id()).isEqualTo(10L);
    }

    @Test
    void getDeliveryShouldRejectUnauthorizedUser() {
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(buildDelivery(10L, 1L, "customer@example.com")));

        assertThatThrownBy(() -> deliveryService.getDelivery(10L, new JwtUserPrincipal(2L, "other@example.com", List.of("ROLE_CUSTOMER"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("You are not allowed to access this delivery");
    }

    @Test
    void updateStatusShouldPersistUpdatedStatus() {
        Delivery delivery = buildDelivery(10L, 1L, "customer@example.com");
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(delivery));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = deliveryService.updateStatus(10L, new StatusUpdateRequest(DeliveryStatus.DELIVERED, "Done"));

        assertThat(response.status()).isEqualTo(DeliveryStatus.DELIVERED);
        verify(deliveryRepository).save(any(Delivery.class));
    }

    @Test
    void getSummaryShouldAggregateStatusCounts() {
        Delivery booked = buildDelivery(10L, 1L, "customer@example.com");
        Delivery delivered = buildDelivery(11L, 1L, "customer@example.com");
        delivered.setStatus(DeliveryStatus.DELIVERED);
        when(deliveryRepository.findAll()).thenReturn(List.of(booked, delivered));
        when(deliveryRepository.count()).thenReturn(2L);

        var summary = deliveryService.getSummary();

        assertThat(summary.totalDeliveries()).isEqualTo(2L);
        assertThat(summary.byStatus()).isEqualTo(Map.of("BOOKED", 1L, "DELIVERED", 1L));
    }

    private Delivery buildDelivery(Long id, Long customerId, String customerEmail) {
        Delivery delivery = new Delivery();
        delivery.setId(id);
        delivery.setTrackingNumber("TRK-" + id);
        delivery.setCustomerId(customerId);
        delivery.setCustomerEmail(customerEmail);
        delivery.setServiceType(ServiceType.EXPRESS);
        delivery.setStatus(DeliveryStatus.BOOKED);
        delivery.setChargeAmount(BigDecimal.valueOf(100));
        delivery.setPaymentReference("AUTH-" + id);
        delivery.setScheduledPickupDate(LocalDate.now().plusDays(1));
        delivery.setCreatedAt(Instant.now());

        AddressEmbeddable sender = new AddressEmbeddable();
        sender.setContactName("Sender");
        sender.setPhoneNumber("9999999999");
        sender.setLine1("Street 1");
        sender.setCity("Pune");
        sender.setState("MH");
        sender.setCountry("India");
        sender.setPostalCode("411001");
        delivery.setSenderAddress(sender);

        AddressEmbeddable receiver = new AddressEmbeddable();
        receiver.setContactName("Receiver");
        receiver.setPhoneNumber("8888888888");
        receiver.setLine1("Street 2");
        receiver.setCity("Delhi");
        receiver.setState("DL");
        receiver.setCountry("India");
        receiver.setPostalCode("110001");
        delivery.setReceiverAddress(receiver);

        PackageEmbeddable pkg = new PackageEmbeddable();
        pkg.setDescription("Documents");
        pkg.setWeightKg(BigDecimal.valueOf(2));
        pkg.setLengthCm(BigDecimal.TEN);
        pkg.setWidthCm(BigDecimal.valueOf(5));
        pkg.setHeightCm(BigDecimal.valueOf(3));
        pkg.setFragile(false);
        delivery.setPackageDetails(pkg);

        return delivery;
    }
}
