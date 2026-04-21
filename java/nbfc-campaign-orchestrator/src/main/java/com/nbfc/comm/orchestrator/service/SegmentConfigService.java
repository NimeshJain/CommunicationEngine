package com.nbfc.comm.orchestrator.service;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.nbfc.comm.orchestrator.config.DataSourceAdapterProperties;
import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import com.nbfc.comm.orchestrator.repository.SegmentSourceConfigRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.SimpleMongoClientDatabaseFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages database connections and templates for external customer data sources.
 * Caches templates by configuration to avoid recreating connection pools on every call.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SegmentConfigService {

    private final SegmentSourceConfigRepository repository;
    private final DataSourceAdapterProperties legacyProps;

    private final Map<Long, JdbcTemplate> jdbcCache = new ConcurrentHashMap<>();
    private final Map<Long, MongoTemplate> mongoCache = new ConcurrentHashMap<>();

    /**
     * Resolves the active configuration from the database, or falls back
     * to application.yml settings for bootstrapping.
     */
    public SegmentSourceConfig getActiveConfig() {
        return repository.findByIsActiveTrue()
                .orElseGet(this::createConfigFromLegacyProps);
    }

    public JdbcTemplate getJdbcTemplate(SegmentSourceConfig config) {
        if (config.getId() != null) {
            return jdbcCache.computeIfAbsent(config.getId(), id -> createJdbcTemplate(config));
        }
        return createJdbcTemplate(config);
    }

    public MongoTemplate getMongoTemplate(SegmentSourceConfig config) {
        if (config.getId() != null) {
            return mongoCache.computeIfAbsent(config.getId(), id -> createMongoTemplate(config));
        }
        return createMongoTemplate(config);
    }

    public void clearCache() {
        jdbcCache.clear();
        mongoCache.clear();
        log.info("[SEGMENT-CONFIG] Connection cache cleared.");
    }

    private JdbcTemplate createJdbcTemplate(SegmentSourceConfig config) {
        Map<String, String> details = config.getConnectionDetails();
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName(details.getOrDefault("driverClassName", getJdbcDriver(config.getAdapterType())));
        ds.setUrl(details.get("jdbcUrl"));
        ds.setUsername(details.get("username"));
        ds.setPassword(details.get("password"));
        log.info("[SEGMENT-CONFIG] Created new JdbcTemplate for {}", config.getName());
        return new JdbcTemplate(ds);
    }

    private MongoTemplate createMongoTemplate(SegmentSourceConfig config) {
        Map<String, String> details = config.getConnectionDetails();
        String uri = details.get("mongoUri");
        String dbName = details.get("mongoDatabase");
        MongoClient client = MongoClients.create(uri);
        log.info("[SEGMENT-CONFIG] Created new MongoTemplate for {}", config.getName());
        return new MongoTemplate(new SimpleMongoClientDatabaseFactory(client, dbName));
    }

    private String getJdbcDriver(String type) {
        return switch (type) {
            case "postgresql" -> "org.postgresql.Driver";
            case "mysql"      -> "com.mysql.cj.jdbc.Driver";
            case "oracle"     -> "oracle.jdbc.OracleDriver";
            default           -> "org.postgresql.Driver";
        };
    }

    private SegmentSourceConfig createConfigFromLegacyProps() {
        DataSourceAdapterProperties.Source src = legacyProps.getSource();
        return SegmentSourceConfig.builder()
                .name("BOOTSTRAP")
                .isActive(true)
                .adapterType(legacyProps.getAdapter())
                .sourceExpression(src.getTableName() != null ? src.getTableName() : src.getMongoCollection())
                .connectionDetails(Map.of(
                        "jdbcUrl", src.getJdbcUrl() != null ? src.getJdbcUrl() : "",
                        "username", src.getUsername() != null ? src.getUsername() : "",
                        "password", src.getPassword() != null ? src.getPassword() : "",
                        "mongoUri", src.getMongoUri() != null ? src.getMongoUri() : "",
                        "mongoDatabase", src.getMongoDatabase() != null ? src.getMongoDatabase() : ""
                ))
                .columnMappings(src.getColumnMappings())
                .build();
    }
}
