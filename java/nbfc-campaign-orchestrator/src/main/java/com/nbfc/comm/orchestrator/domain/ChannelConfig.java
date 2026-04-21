package com.nbfc.comm.orchestrator.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/**
 * JPA entity for the {@code channel_configs} table.
 *
 * <p>The {@code configJson} column stores the channel's full configuration as an
 * AES-256-GCM encrypted string. Use {@link com.nbfc.comm.orchestrator.service.ChannelConfigService}
 * to read/write configs — never access the raw {@code configJson} field directly.
 *
 * <p>Supported channels: {@code sms}, {@code whatsapp}, {@code email}, {@code ivr},
 * {@code datasource}.
 */
@Entity
@Table(name = "channel_configs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChannelConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Channel identifier: sms | whatsapp | email | ivr | datasource */
    @Column(name = "channel", nullable = false, unique = true, length = 50)
    private String channel;

    /** Active provider within that channel (e.g. sinch, meta, smtp, api, mock). */
    @Column(name = "provider", length = 50)
    private String provider;

    /**
     * AES-256-GCM encrypted JSON blob containing all provider-specific settings
     * (URLs, credentials, timeouts, etc.). Encrypted by
     * {@link com.nbfc.comm.orchestrator.config.AesEncryptionService}.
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
