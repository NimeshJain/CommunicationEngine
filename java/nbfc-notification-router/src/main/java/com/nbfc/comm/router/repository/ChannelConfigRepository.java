package com.nbfc.comm.router.repository;

import com.nbfc.comm.router.domain.ChannelConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Spring Data JPA repository for reading channel configs from the shared
 * {@code channel_configs} table (owned/written by the orchestrator service).
 */
public interface ChannelConfigRepository extends JpaRepository<ChannelConfig, Long> {

    /**
     * Finds the active config for a channel, or empty if none exists or it is
     * disabled. The {@code configJson} field is auto-decrypted by
     * {@link com.nbfc.comm.router.domain.AesEncryptionConverter}.
     */
    Optional<ChannelConfig> findByChannelAndIsActiveTrue(String channel);
}
