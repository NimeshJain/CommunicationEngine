package com.nbfc.comm.orchestrator.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Map;

/**
 * Persisted configuration for an external customer data source.
 * This allows the Communication Engine to connect to secondary databases
 * (Postgres, MySQL, Oracle, MongoDB, etc.) at runtime without redeployment.
 */
@Entity
@Table(name = "segment_source_configs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SegmentSourceConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(name = "adapter_type", nullable = false)
    private String adapterType; // mock, postgresql, mysql, oracle, mongodb, cassandra

    @Builder.Default
    @Column(name = "is_active")
    private boolean isActive = false;

    /**
     * Source expression: Table name, view name, or MongoDB collection name.
     */
    @Column(name = "source_expression")
    private String sourceExpression;

    /**
     * Connection details such as jdbc-url, username, password, mongo-uri, etc.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "connection_details", columnDefinition = "jsonb")
    private Map<String, String> connectionDetails;

    /**
     * Mapping from generic logical names to physical column/field names.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "column_mappings", columnDefinition = "jsonb")
    private Map<String, String> columnMappings;
}
