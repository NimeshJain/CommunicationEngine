package com.nbfc.comm.orchestrator.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nbfc.comm.orchestrator.domain.ChannelConfig;
import com.nbfc.comm.orchestrator.repository.ChannelConfigRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChannelConfigService {

    private final ChannelConfigRepository repository;
    private final ObjectMapper objectMapper;

    /**
     * Gets the full configuration map for a given channel.
     * Decrypts configJson automatically via JPA AttributeConverter.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getConfig(String channel) {
        return repository.findByChannel(channel)
                .filter(ChannelConfig::getIsActive)
                .map(this::parseJson)
                .orElse(Collections.emptyMap());
    }

    /**
     * Helper to get provider for a given channel.
     */
    @Transactional(readOnly = true)
    public Optional<String> getProvider(String channel) {
        return repository.findByChannel(channel)
                .filter(ChannelConfig::getIsActive)
                .map(ChannelConfig::getProvider);
    }

    /**
     * Saves or updates a channel configuration.
     * The config map is serialized to JSON and encrypted via JPA AttributeConverter.
     */
    @Transactional
    public ChannelConfig saveConfig(String channel, String provider, Map<String, Object> configMap) {
        try {
            String json = objectMapper.writeValueAsString(configMap);
            
            ChannelConfig config = repository.findByChannel(channel).orElseGet(() -> 
                ChannelConfig.builder().channel(channel).build()
            );
            
            config.setProvider(provider);
            config.setConfigJson(json);
            config.setIsActive(true);
            
            log.info("Saving updated configuration for channel: {}", channel);
            return repository.save(config);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize config map for channel {}", channel, e);
            throw new RuntimeException("Invalid config format", e);
        }
    }

    private Map<String, Object> parseJson(ChannelConfig config) {
        try {
            return objectMapper.readValue(config.getConfigJson(), new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                "Corrupted config JSON for channel '" + config.getChannel() +
                "' (id=" + config.getId() + "): " + e.getOriginalMessage(), e);
        }
    }
}
