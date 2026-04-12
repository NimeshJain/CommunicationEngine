package com.nbfc.comm.orchestrator.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Persists the dynamic data-source configuration for the customer segment engine.
 *
 * <p>By storing this in the database rather than {@code application.yml}, operators
 * can point to new LMS/Collection tables or update field mappings through the
 * Admin UI without restarting the application.
 */
@Entity
@Table(name = "segment_source_configs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SegmentSourceConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Unique name for this configuration (e.g., "DEFAULT", "LMS_PROD").
     * Currently, only the configuration named "ACTIVE" is used by the engine.
     */
    @Column(name = "config_name", nullable = false, unique = true)
    private String configName;

    /**
     * Type of adapter: postgresql, mysql, oracle, mongodb, cassandra.
     */
    @Column(name = "adapter_type", nullable = false)
    private String adapterType;

    // -- JDBC Details --
    @Column(name = "jdbc_url")
    private String jdbcUrl;

    @Column(name = "username")
    private String username;

    @Column(name = "password")
    private String password;

    @Column(name = "driver_class_name")
    private String driverClassName;

    /**
     * Can be a table name or a full SQL join expression/subquery.
     */
    @Column(name = "source_expression", length = 2048)
    private String sourceExpression;

    // -- MongoDB Details --
    @Column(name = "mongo_uri")
    private String mongoUri;

    @Column(name = "mongo_database")
    private String mongoDatabase;

    @Column(name = "mongo_collection")
    private String mongoCollection;

    /**
     * JSON map from logical field names to physical source column/field names.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "column_mappings", columnDefinition = "jsonb")
    private Map<String, String> columnMappings;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
