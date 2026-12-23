package com.dodo.vehicle;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class PlateNumberConverter implements AttributeConverter<PlateNumber, String> {

    @Override
    public String convertToDatabaseColumn(PlateNumber plate) {
        return plate == null ? null : plate.value();
    }

    @Override
    public PlateNumber convertToEntityAttribute(String value) {
        return value == null ? null : new PlateNumber(value);
    }
}
