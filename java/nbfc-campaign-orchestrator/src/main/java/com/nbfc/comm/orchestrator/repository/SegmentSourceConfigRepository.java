package com.nbfc.comm.orchestrator.repository;

import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SegmentSourceConfigRepository extends JpaRepository<SegmentSourceConfig, Long> {

    /**
     * Find the configuration by its unique name.
     * The engine typically looks for the config named "ACTIVE".
     */
    Optional<SegmentSourceConfig> findByConfigName(String configName);
}
