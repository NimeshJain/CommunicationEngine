package com.nbfc.comm.orchestrator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.cassandra.CassandraAutoConfiguration;
import org.springframework.boot.autoconfigure.data.cassandra.CassandraDataAutoConfiguration;
import org.springframework.boot.autoconfigure.data.cassandra.CassandraRepositoriesAutoConfiguration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Main entry point for the NBFC Campaign Orchestrator Service.
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Receive campaign creation requests via REST API</li>
 *   <li>Persist campaign metadata to PostgreSQL</li>
 *   <li>Fan-out notification events per customer/channel to Kafka topic comm.notification.outbound</li>
 *   <li>Enforce idempotency via Redis deduplication keys</li>
 *   <li>Track delivery counters back to campaign record</li>
 * </ul>
 */
@SpringBootApplication(exclude = {
    CassandraAutoConfiguration.class,
    CassandraDataAutoConfiguration.class,
    CassandraRepositoriesAutoConfiguration.class
})
@EnableAsync
@EnableScheduling
public class CampaignOrchestratorApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampaignOrchestratorApplication.class, args);
    }
}
