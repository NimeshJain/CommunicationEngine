package com.nbfc.comm.router.domain;

import com.nbfc.comm.router.config.AesEncryptionService;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * JPA Attribute Converter that decrypts {@code channel_configs.config_json} on
 * read and encrypts it on write using AES-256-GCM.
 *
 * <p>The router primarily <em>reads</em> configs (written by the orchestrator),
 * but the converter is bidirectional so that the router's admin cache-flush
 * endpoint can also seed configs locally during development.
 */
@Converter
public class AesEncryptionConverter implements AttributeConverter<String, String> {

    @Autowired
    private AesEncryptionService aesEncryptionService;

    @Override
    public String convertToDatabaseColumn(String attribute) {
        if (attribute == null || attribute.isEmpty()) return attribute;
        return aesEncryptionService.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isEmpty()) return dbData;
        return aesEncryptionService.decrypt(dbData);
    }
}
