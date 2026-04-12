import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.nbfc.comm.orchestrator.config.DataSourceAdapterProperties;
import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import com.nbfc.comm.orchestrator.repository.SegmentSourceConfigRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single source of truth for the customer segment data-source configuration.
 *
 * <p>This service manages the lifecycle of dynamic JDBC connections and ensures
 * that changes made via the Admin UI are reflected in the adapters without
 * requiring a restart.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SegmentConfigService {

    private final SegmentSourceConfigRepository repository;
    private final DataSourceAdapterProperties yamlProperties;

    private static final String ACTIVE_CONFIG_NAME = "ACTIVE";

    // Key is a hash of connection details.
    private final Map<String, JdbcTemplate> jdbcCache = new ConcurrentHashMap<>();
    private final Map<String, MongoTemplate> mongoCache = new ConcurrentHashMap<>();

    /**
     * Fetch the active configuration from the database.
     * Falls back to application.yml if no active config is found in DB.
     */
    public SegmentSourceConfig getActiveConfig() {
        return repository.findByConfigName(ACTIVE_CONFIG_NAME)
                .orElseGet(this::createInitialSeedFromYaml);
    }

    /**
     * Resolves a JdbcTemplate for the given database config.
     * Reuses previously created templates if the connection string matches.
     */
    public JdbcTemplate getJdbcTemplate(SegmentSourceConfig config) {
        if (!StringUtils.hasText(config.getJdbcUrl())) {
            throw new IllegalArgumentException("JDBC URL is not configured for adapter: " + config.getAdapterType());
        }

        String cacheKey = String.format("%s|%s|%s",
                config.getJdbcUrl(), config.getUsername(), config.getPassword());

        return jdbcCache.computeIfAbsent(cacheKey, key -> {
            log.info("[CONFIG] Initializing new JdbcTemplate for source: {}", config.getJdbcUrl());
            DriverManagerDataSource ds = new DriverManagerDataSource();
            ds.setDriverClassName(StringUtils.hasText(config.getDriverClassName())
                    ? config.getDriverClassName() : getDefaultDriver(config.getAdapterType()));
            ds.setUrl(config.getJdbcUrl());
            ds.setUsername(config.getUsername());
            ds.setPassword(config.getPassword());
            return new JdbcTemplate(ds);
        });
    }

    /**
     * Resolves a MongoTemplate for the given MongoDB config.
     */
    public MongoTemplate getMongoTemplate(SegmentSourceConfig config) {
        if (!StringUtils.hasText(config.getMongoUri())) {
            throw new IllegalArgumentException("Mongo URI is not configured.");
        }

        String cacheKey = String.format("%s|%s", config.getMongoUri(), config.getMongoDatabase());

        return mongoCache.computeIfAbsent(cacheKey, key -> {
            log.info("[CONFIG] Initializing new MongoTemplate for source: {}", config.getMongoUri());
            MongoClient client = MongoClients.create(config.getMongoUri());
            return new MongoTemplate(client, config.getMongoDatabase());
        });
    }

    /**
     * Updates the active configuration and clears any stale cached templates.
     */
    public SegmentSourceConfig saveConfig(SegmentSourceConfig config) {
        config.setConfigName(ACTIVE_CONFIG_NAME);
        SegmentSourceConfig saved = repository.save(config);
        log.info("[CONFIG] Dynamic data source configuration updated. Adapter: {}", saved.getAdapterType());
        // Simple cache clear on update — could be more targeted but this is safest.
        jdbcCache.clear();
        mongoCache.clear();
        return saved;
    }

    private SegmentSourceConfig createInitialSeedFromYaml() {
        DataSourceAdapterProperties.Source src = yamlProperties.getSource();
        return SegmentSourceConfig.builder()
                .configName(ACTIVE_CONFIG_NAME)
                .adapterType(yamlProperties.getAdapter())
                .jdbcUrl(src.getJdbcUrl())
                .username(src.getUsername())
                .password(src.getPassword())
                .driverClassName(src.getDriverClassName())
                .sourceExpression(src.getTableName())
                .columnMappings(src.getColumnMappings())
                .mongoUri(src.getMongoUri())
                .mongoDatabase(src.getMongoDatabase())
                .mongoCollection(src.getMongoCollection())
                .build();
    }

    private String getDefaultDriver(String adapterType) {
        return switch (adapterType.toLowerCase()) {
            case "mysql" -> "com.mysql.cj.jdbc.Driver";
            case "oracle" -> "oracle.jdbc.OracleDriver";
            default -> "org.postgresql.Driver";
        };
    }
}
