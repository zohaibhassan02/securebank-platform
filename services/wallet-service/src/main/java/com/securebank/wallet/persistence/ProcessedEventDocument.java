package com.securebank.wallet.persistence;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Records the id of an inbound event that has already been processed, giving the Kafka consumer an
 * idempotency guard against redelivery. The unique index on {@code eventId} is the source of truth.
 */
@Document("processed_events")
public class ProcessedEventDocument {

    @Id
    private String id;
    @Indexed(unique = true)
    private String eventId;
    private String eventType;
    private Instant processedAt;

    public ProcessedEventDocument() {
    }

    public ProcessedEventDocument(String eventId, String eventType, Instant processedAt) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.processedAt = processedAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    public void setProcessedAt(Instant processedAt) {
        this.processedAt = processedAt;
    }
}
