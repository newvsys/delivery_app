package com.delivery.support.model;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.List;

/** Stores the chatbot's quick reply buttons as a JSON array in a VARCHAR column. */
@Converter
public class QuickRepliesConverter implements AttributeConverter<List<QuickReply>, String> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<QuickReply>> TYPE = new TypeReference<>() {
    };

    @Override
    public String convertToDatabaseColumn(List<QuickReply> replies) {
        if (replies == null || replies.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(replies);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Could not serialize quick replies", e);
        }
    }

    @Override
    public List<QuickReply> convertToEntityAttribute(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return MAPPER.readValue(json, TYPE);
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }
}

