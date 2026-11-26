package dev.jamie.ddd.domain.model.enums;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class StatusConverter implements AttributeConverter<EN_Status, Integer> {

    @Override
    public Integer convertToDatabaseColumn(EN_Status status) {
        return (status == null) ? EN_Status.ACTIVE.getCode() : status.getCode();
    }

    @Override
    public EN_Status convertToEntityAttribute(Integer code) {
        return (code == null) ? null : EN_Status.fromCode(code);
    }
}