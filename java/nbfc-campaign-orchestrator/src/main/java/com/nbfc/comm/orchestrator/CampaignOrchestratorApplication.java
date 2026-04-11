package com.nbfc.comm.orchestrator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.cassandra.CassandraAutoConfiguration;
import org.springframework.boot.autoconfigure.data.cassandra.CassandraDataAutoConfiguration;
import org.springframework.boot.autoconfigure.data.cassandra.CassandraRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.data.mongo.MongoRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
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
 *
 * <p><strong>Auto-configuration exclusions:</strong> Cassandra and MongoDB starters are on the
 * classpath as optional adapters but are excluded from auto-configuration by default.
 * When switching to the {@code cassandra} or {@code mongodb} adapter, remove the
 * corresponding exclusions and set the connection properties in {@code application.yml}.
 */
@SpringBootApplication(exclude = {
    // Cassandra — excluded by default; remove when customer-segment.adapter=cassandra
    CassandraAutoConfiguration.class,
    CassandraDataAutoConfiguration.class,
    CassandraRepositoriesAutoConfiguration.class,
    // MongoDB — excluded by default; remove when customer-segment.adapter=mongodb
    MongoAutoConfiguration.class,
    MongoDataAutoConfiguration.class,
    MongoRepositoriesAutoConfiguration.class
})
@EnableAsync
@EnableScheduling
public class CampaignOrchestratorApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampaignOrchestratorApplication.class, args);
    }
}
