package com.nbfc.comm.orchestrator.domain;

import com.nbfc.comm.orchestrator.config.AesEncryptionService;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * JPA Attribute Converter that encrypts entity strings on write and decrypts
 * them on read using AES-256-GCM.
 */
@Converter
public class AesEncryptionConverter implements AttributeConverter<String, String> {

    @Autowired
    private AesEncryptionService aesEncryptionService;

    @Override
    public String convertToDatabaseColumn(String attribute) {
        if (attribute == null || attribute.isEmpty()) {
            return attribute;
        }
        return aesEncryptionService.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isEmpty()) {
            return dbData;
        }
        return aesEncryptionService.decrypt(dbData);
    }
}
