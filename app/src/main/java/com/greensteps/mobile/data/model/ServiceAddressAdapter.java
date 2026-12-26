package com.greensteps.mobile.data.model;

import com.google.gson.*;

public final class ServiceAddressAdapter implements JsonDeserializer<String>, JsonSerializer<String> {
    @Override public JsonElement serialize(String value, java.lang.reflect.Type type, JsonSerializationContext context) {
        return value == null ? JsonNull.INSTANCE : new JsonPrimitive(value);
    }
    @Override public String deserialize(JsonElement json, java.lang.reflect.Type type, JsonDeserializationContext context) {
        if (json == null || json.isJsonNull()) return null;
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) return json.getAsString();
        if (!json.isJsonObject()) return null;
        for (String key : new String[]{"full","formattedAddress","formatted_address","address"}) {
            JsonElement text = json.getAsJsonObject().get(key);
            if (text != null && text.isJsonPrimitive() && text.getAsJsonPrimitive().isString()) {
                String value = text.getAsString().trim();
                if (!value.isEmpty()) return value;
            }
        }
        return null;
    }
}
