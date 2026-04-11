package com.nbfc.comm.router.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * Central infrastructure bean configuration for the Notification Router.
 *
 * <p>Defines:
 * <ul>
 *   <li>{@link ObjectMapper} — Jackson mapper with Java-time support</li>
 *   <li>{@link RestTemplate} — synchronous HTTP client with explicit timeouts</li>
 *   <li>{@link RedisTemplate} — Redis template for idempotency key storage</li>
 *   <li>{@link KafkaTemplate} — Kafka producer for status and DLQ topics</li>
 * </ul>
 */
@Configuration
public class RouterConfig {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    // -----------------------------------------------------------------------
    // OpenAPI / Swagger UI
    // -----------------------------------------------------------------------

    @Bean
    public OpenAPI notificationRouterOpenAPI() {
        return new OpenAPI()
            .info(new Info()
                .title("NBFC Notification Router API")
                .description("""
                    Consumes `comm.notification.outbound` Kafka events and dispatches
                    SMS via Sinch XMS and WhatsApp via Sinch Conversation API.

                    **Inbound webhooks** (called by Sinch, not by your app):
                    - `POST /webhooks/sinch/sms` — SMS delivery reports (DLR)
                    - `POST /webhooks/sinch/wa`  — WhatsApp delivery events
                    """)
                .version("1.0.0")
                .contact(new Contact().name("NBFC Platform Team").email("platform@nbfc.internal"))
                .license(new License().name("Internal — Not for public distribution")))
            .addServersItem(new Server().url("http://localhost:8084").description("Local dev"));
    }

    // -----------------------------------------------------------------------
    // Jackson
    // -----------------------------------------------------------------------

    /**
     * Shared {@link ObjectMapper} configured for:
     * <ul>
     *   <li>Java 8+ date/time types (via {@link JavaTimeModule})</li>
     *   <li>ISO-8601 string serialization of dates (no timestamps)</li>
     *   <li>Lenient deserialization (unknown fields silently ignored)</li>
     * </ul>
     */
    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    // -----------------------------------------------------------------------
    // HTTP Client
    // -----------------------------------------------------------------------

    /**
     * {@link RestTemplate} with explicit connect and read timeouts to prevent
     * blocking Kafka listener threads indefinitely when vendor APIs are slow.
     *
     * <ul>
     *   <li>Connect timeout: 5 000 ms</li>
     *   <li>Read timeout: 30 000 ms</li>
     * </ul>
     */
    @Bean
    public RestTemplate restTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(30_000);
        return new RestTemplate(factory);
    }

    // -----------------------------------------------------------------------
    // Redis
    // -----------------------------------------------------------------------

    /**
     * {@link RedisTemplate} using {@link StringRedisSerializer} for both keys
     * and values so that idempotency keys are human-readable in Redis.
     *
     * @param connectionFactory auto-configured by Spring Boot from
     *                          {@code spring.data.redis.*} properties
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

    // -----------------------------------------------------------------------
    // Kafka Producer
    // -----------------------------------------------------------------------

    /**
     * {@link KafkaTemplate} for publishing to the status and DLQ topics.
     *
     * <p>Producer is configured for exactly-once-style delivery:
     * <ul>
     *   <li>acks=all</li>
     *   <li>retries=3</li>
     *   <li>idempotence enabled</li>
     * </ul>
     *
     * <p>A separate producer factory is defined here (rather than relying on
     * Spring Boot auto-configuration) so that the router can produce messages
     * independently of its consumer configuration.
     */
    @Bean
    public KafkaTemplate<String, String> kafkaTemplate() {
        Map<String, Object> producerProps = new HashMap<>();
        producerProps.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        producerProps.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        producerProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        producerProps.put(ProducerConfig.ACKS_CONFIG, "all");
        producerProps.put(ProducerConfig.RETRIES_CONFIG, 3);
        producerProps.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);

        ProducerFactory<String, String> producerFactory =
                new DefaultKafkaProducerFactory<>(producerProps);
        return new KafkaTemplate<>(producerFactory);
    }
}
