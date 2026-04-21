package com.nbfc.comm.router.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/**
 * Read-only JPA entity for the shared {@code channel_configs} table.
 *
 * <p>Channel configurations are <em>written</em> by the orchestrator service
 * (via its admin REST API) and <em>read</em> by the router to drive adapter
 * behaviour at runtime. The {@code configJson} column is AES-256-GCM encrypted
 * by {@link AesEncryptionConverter} using the shared {@code CHANNEL_CONFIG_ENCRYPTION_KEY}.
 *
 * <p>Supported channel values: {@code sms}, {@code whatsapp}, {@code email},
 * {@code ivr}, {@code datasource}.
 */
@Entity
@Table(name = "channel_configs")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChannelConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Channel identifier: sms | whatsapp | email | ivr | datasource */
    @Column(name = "channel", nullable = false, unique = true, length = 50)
    private String channel;

    /** Active provider for this channel (e.g. sinch, meta, smtp, exotel). */
    @Column(name = "provider", length = 50)
    private String provider;

    /**
     * AES-256-GCM encrypted JSON blob containing all provider-specific settings.
     * Automatically decrypted on load by {@link AesEncryptionConverter}.
     */
    @Column(name = "config_json", nullable = false, columnDefinition = "TEXT")
    @Convert(converter = AesEncryptionConverter.class)
    private String configJson;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = Boolean.TRUE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }
}
