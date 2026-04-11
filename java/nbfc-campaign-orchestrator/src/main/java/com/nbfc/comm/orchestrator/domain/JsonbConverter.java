package com.nbfc.comm.orchestrator.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * JPA AttributeConverter that transparently passes a JSON string through to/from
 * a PostgreSQL {@code jsonb} column.  The column is declared as
 * {@code columnDefinition = "jsonb"} on the entity field; this converter ensures
 * Hibernate treats the value as a plain {@code String} on the Java side while
 * PostgreSQL stores and indexes it as native JSONB.
 */
@Converter
public class JsonbConverter implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return attribute;
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return dbData;
    }
}
