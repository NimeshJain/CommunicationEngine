package com.nbfc.comm.orchestrator.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

import java.util.concurrent.Executor;

/**
 * Central Spring configuration bean factory.
 *
 * <p>Declares:
 * <ul>
 *   <li>{@link KafkaTemplate} — reuses the auto-configured {@link ProducerFactory}</li>
 *   <li>{@link Executor} (campaign-async pool) — used by {@code @Async} fan-out</li>
 *   <li>{@link ObjectMapper} — Jackson with Java 8 time module</li>
 *   <li>{@link SecurityFilterChain} — open for all paths in local dev</li>
 *   <li>{@link RedisTemplate} — string key/value template</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
public class AppConfig {

    // -----------------------------------------------------------------------
    // OpenAPI / Swagger UI
    // -----------------------------------------------------------------------

    @Bean
    public OpenAPI campaignOrchestratorOpenAPI() {
        return new OpenAPI()
            .info(new Info()
                .title("NBFC Campaign Orchestrator API")
                .description("""
                    Post-disbursement communication engine for 20M+ loan customers.

                    **Workflow:**
                    1. `POST /v1/campaigns` — create & launch a campaign
                    2. `GET /v1/campaigns/{id}/status` — poll execution progress
                    3. `POST /v1/campaigns/{id}/pause` / `resume` — lifecycle control

                    **Test before going live** using the `/test/*` endpoints (6-mode harness):
                    dry-run → seed-list → sample-% → sample-N → A/B → region-pilot
                    """)
                .version("1.0.0")
                .contact(new Contact().name("NBFC Platform Team").email("platform@nbfc.internal"))
                .license(new License().name("Internal — Not for public distribution")))
            .addServersItem(new Server().url("http://localhost:8081").description("Local dev"));
    }

    // -----------------------------------------------------------------------
    // Kafka
    // -----------------------------------------------------------------------

    /**
     * KafkaTemplate wired with the auto-configured producer factory.
     * The producer factory is fully configured from {@code spring.kafka.producer.*}
     * properties in application.yml (StringSerializer, acks=all, retries=3, idempotent).
     */
    @Bean
    public KafkaTemplate<String, String> kafkaTemplate(ProducerFactory<String, String> producerFactory) {
        KafkaTemplate<String, String> template = new KafkaTemplate<>(producerFactory);
        template.setObservationEnabled(true);
        return template;
    }

    // -----------------------------------------------------------------------
    // Async executor
    // -----------------------------------------------------------------------

    /**
     * Thread pool used by Spring's {@code @Async} infrastructure for campaign fan-out.
     *
     * <p>Sizing rationale:
     * <ul>
     *   <li>Core 10 threads — always-on workers for concurrent campaigns</li>
     *   <li>Max 50 threads — burst capacity for large campaigns</li>
     *   <li>Queue 1000 — backpressure buffer before rejection</li>
     * </ul>
     */
    @Bean(name = "campaignAsyncExecutor")
    public Executor campaignAsyncExecutor(
            @Value("${campaign.async.core-pool-size:10}") int corePoolSize,
            @Value("${campaign.async.max-pool-size:50}") int maxPoolSize,
            @Value("${campaign.async.queue-capacity:1000}") int queueCapacity) {

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("campaign-async-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        return executor;
    }

    // -----------------------------------------------------------------------
    // Jackson ObjectMapper
    // -----------------------------------------------------------------------

    /**
     * Primary Jackson ObjectMapper configured for Java Time support, ISO-8601 timestamps, and tolerant deserialization.
     *
     * <p>The mapper registers support for Java 8+ date/time types, disables numeric timestamps so dates are written
     * as ISO-8601 strings, and ignores unknown properties during deserialization.</p>
     *
     * @return an ObjectMapper that supports Java Time types, writes dates as ISO-8601 strings, and ignores unknown JSON properties
     */
    @Bean
    @Primary
    public ObjectMapper objectMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    // -----------------------------------------------------------------------
    // Security — open for local development
    // -----------------------------------------------------------------------

    /**
     * Disables CSRF and permits all requests so the service can be exercised
     * locally without authentication.
     *
     * <p><strong>Do not use in production</strong> — replace with OAuth2 /
     * API-key validation before deploying.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }

    // -----------------------------------------------------------------------
    // Redis
    // -----------------------------------------------------------------------

    /**
     * RedisTemplate that uses {@link StringRedisSerializer} for both keys and values,
     * ensuring all data stored by this service is human-readable in the Redis CLI.
     */
    @Bean
    public RedisTemplate<String, String> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, String> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        StringRedisSerializer serializer = new StringRedisSerializer();
        template.setKeySerializer(serializer);
        template.setValueSerializer(serializer);
        template.setHashKeySerializer(serializer);
        template.setHashValueSerializer(serializer);
        template.afterPropertiesSet();
        return template;
    }
}
