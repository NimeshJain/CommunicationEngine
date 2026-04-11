package com.nbfc.comm.router;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Entry point for the NBFC Notification Router Service.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Consumes outbound notification events from Kafka topic {@code comm.notification.outbound}</li>
 *   <li>Routes each event to the appropriate vendor adapter (Sinch SMS / Sinch WhatsApp)</li>
 *   <li>Persists delivery logs in PostgreSQL</li>
 *   <li>Publishes delivery status updates to {@code comm.notification.status}</li>
 *   <li>On unrecoverable failures, publishes to {@code comm.notification.dlq}</li>
 * </ul>
 */
@SpringBootApplication
@EnableAsync
public class NotificationRouterApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationRouterApplication.class, args);
    }
}
