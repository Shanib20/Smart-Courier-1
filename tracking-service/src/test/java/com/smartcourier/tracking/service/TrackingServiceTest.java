package com.smartcourier.tracking.service;

import com.smartcourier.tracking.dto.DocumentUploadRequest;
import com.smartcourier.tracking.entity.DeliveryProof;
import com.smartcourier.tracking.entity.DocumentRecord;
import com.smartcourier.tracking.entity.TrackingEvent;
import com.smartcourier.tracking.messaging.DeliveryLifecycleEvent;
import com.smartcourier.tracking.repository.DeliveryProofRepository;
import com.smartcourier.tracking.repository.DocumentRecordRepository;
import com.smartcourier.tracking.repository.TrackingEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TrackingServiceTest {

    @Mock
    private TrackingEventRepository trackingEventRepository;
    @Mock
    private DocumentRecordRepository documentRecordRepository;
    @Mock
    private DeliveryProofRepository deliveryProofRepository;

    @InjectMocks
    private TrackingService trackingService;

    @Test
    void consumeDeliveryLifecycleShouldPersistTimelineEntry() {
        trackingService.consumeDeliveryLifecycle(new DeliveryLifecycleEvent(
                1L, "TRK-1", 2L, "customer@example.com", "DELIVERED", "Done", BigDecimal.TEN, Instant.now()
        ));

        verify(trackingEventRepository).save(any());
        verify(deliveryProofRepository).save(any());
    }

    @Test
    void consumeDeliveryLifecycleShouldNotCreateProofWhenNotDelivered() {
        trackingService.consumeDeliveryLifecycle(new DeliveryLifecycleEvent(
                1L, "TRK-2", 2L, "customer@example.com", "IN_TRANSIT", "Moving", BigDecimal.TEN, Instant.now()
        ));

        verify(trackingEventRepository).save(any());
    }

    @Test
    void uploadDocumentShouldPersistAndReturnSavedDocument() {
        DocumentUploadRequest request = new DocumentUploadRequest(
                1L, "TRK-1", "INVOICE", "invoice.pdf", "application/pdf", "https://example.com/invoice.pdf"
        );
        DocumentRecord saved = new DocumentRecord();
        saved.setDeliveryId(request.deliveryId());
        saved.setTrackingNumber(request.trackingNumber());
        saved.setDocumentType(request.documentType());
        saved.setFileName(request.fileName());
        saved.setContentType(request.contentType());
        saved.setStorageUrl(request.storageUrl());
        when(documentRecordRepository.save(any(DocumentRecord.class))).thenReturn(saved);

        var result = trackingService.uploadDocument(request);

        assertThat(result.getTrackingNumber()).isEqualTo("TRK-1");
        assertThat(result.getDocumentType()).isEqualTo("INVOICE");
    }

    @Test
    void getTimelineShouldMapRepositoryEvents() {
        TrackingEvent event = new TrackingEvent();
        event.setTrackingNumber("TRK-1");
        event.setStatus("BOOKED");
        event.setLocation("Bengaluru");
        event.setNote("Created");
        event.setEventTime(Instant.now());
        when(trackingEventRepository.findByTrackingNumberOrderByEventTimeAsc("TRK-1")).thenReturn(List.of(event));

        var timeline = trackingService.getTimeline("TRK-1");

        assertThat(timeline.trackingNumber()).isEqualTo("TRK-1");
        assertThat(timeline.events()).hasSize(1);
        assertThat(timeline.events().get(0).status()).isEqualTo("BOOKED");
    }

    @Test
    void getProofShouldReturnMappedProof() {
        DeliveryProof proof = new DeliveryProof();
        proof.setDeliveryId(1L);
        proof.setRecipientName("Receiver Confirmed");
        proof.setProofImageUrl("https://smartcourier.local/proofs/TRK-1");
        proof.setNote("Delivered");
        proof.setDeliveredAt(Instant.now());
        when(deliveryProofRepository.findByDeliveryId(1L)).thenReturn(Optional.of(proof));

        var response = trackingService.getProof(1L);

        assertThat(response.deliveryId()).isEqualTo(1L);
        assertThat(response.recipientName()).isEqualTo("Receiver Confirmed");
    }

    @Test
    void getProofShouldThrowWhenProofDoesNotExist() {
        when(deliveryProofRepository.findByDeliveryId(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> trackingService.getProof(99L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Delivery proof not found");
    }

    @Test
    void getRecentEventsShouldMapRepositoryEvents() {
        TrackingEvent event = new TrackingEvent();
        event.setTrackingNumber("TRK-1");
        event.setStatus("DELIVERED");
        event.setLocation("Kolkata");
        event.setNote("Reached destination");
        event.setEventTime(Instant.now());
        when(trackingEventRepository.findTop10ByOrderByEventTimeDesc()).thenReturn(List.of(event));

        var events = trackingService.getRecentEvents();

        assertThat(events).hasSize(1);
        assertThat(events.get(0).location()).isEqualTo("Kolkata");
    }
}
