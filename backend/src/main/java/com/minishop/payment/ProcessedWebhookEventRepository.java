package com.minishop.payment;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ProcessedWebhookEventRepository extends JpaRepository<ProcessedWebhookEvent, Long> {

	@Modifying
	@Query(value = """
			INSERT INTO processed_webhook_events (provider, event_id, event_type, received_at)
			VALUES (:provider, :eventId, :eventType, :receivedAt)
			ON CONFLICT (provider, event_id) DO NOTHING
			""", nativeQuery = true)
	int insertIfAbsent(String provider, String eventId, String eventType, Instant receivedAt);

}
