package com.example.internaltransfers.error;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public record ApiError(
        @JsonProperty("error") String error,
        @JsonProperty("message") String message,
        @JsonProperty("details") Map<String, Object> details
) {
    public static ApiError of(String error, String message) {
        return new ApiError(error, message, Map.of());
    }

    public static ApiError of(String error, String message, Map<String, Object> details) {
        return new ApiError(error, message, details == null ? Map.of() : details);
    }
}

