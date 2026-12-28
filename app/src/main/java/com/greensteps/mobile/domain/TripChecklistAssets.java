package com.greensteps.mobile.domain;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Read-only, validated bundled catalog. Never mutates personal checklist state. */
public final class TripChecklistAssets {
    private TripChecklistAssets() {}
    public static final String FILE = "checklist/packing-v1.json";
    private static final int MAX_BYTES = 32768, MAX_ROWS = 80, MAX_TERMS = 16;
    private static final Set<String> ROOT_KEYS = keys("version", "templates");
    private static final Set<String> ROW_KEYS = keys("id", "title", "category", "quantity", "important", "perDay", "matchAny");

    private static Set<String> keys(String... names) {
        return new HashSet<>(Arrays.asList(names));
    }

    public static List<TripChecklist.Suggestion> read(InputStream source, String destination, int days) throws IOException {
        if (source == null) throw new IllegalArgumentException("missing asset");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[2048];
        int count;
        while ((count = source.read(buffer)) != -1) {
            if (output.size() + count > MAX_BYTES) throw new IllegalArgumentException("asset too large");
            output.write(buffer, 0, count);
        }
        String json = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(output.toByteArray())).toString();
        JsonReader reader = new JsonReader(new StringReader(json));
        reader.setLenient(false);
        JsonObject root = object(readElement(reader, 0), ROOT_KEYS);
        if (reader.peek() != JsonToken.END_DOCUMENT || integer(root, "version", 1, 1) != 1)
            throw new IllegalArgumentException("unsupported asset version");
        JsonArray templates = array(root, "templates", MAX_ROWS);
        Set<String> seen = new HashSet<>(), seenTitles = new HashSet<>();
        List<TripChecklist.Suggestion> result = new ArrayList<>();
        String query = TripChecklist.normalizeSearch(destination);
        boolean hasGeneric = false;
        for (JsonElement element : templates) {
            JsonObject row = object(element, ROW_KEYS);
            String id = string(row.get("id"), 120), title = string(row.get("title"), 160);
            String category = string(row.get("category"), 60);
            if (!id.matches("[a-z0-9][a-z0-9:_-]*") || !seen.add(id)
                    || !seenTitles.add(TripChecklist.canonical(category) + ":" + TripChecklist.canonical(title))
                    || !TripChecklist.DEFAULT_CATEGORIES.contains(category))
                throw new IllegalArgumentException("invalid or duplicate template");
            int quantity = integer(row, "quantity", 1, TripChecklist.MAX_QUANTITY);
            boolean important = bool(row, "important"), perDay = bool(row, "perDay");
            if (perDay && quantity != 1) throw new IllegalArgumentException("ambiguous quantity");
            JsonArray matches = array(row, "matchAny", MAX_TERMS);
            boolean include = matches.isEmpty();
            if (include) hasGeneric = true;
            Set<String> terms = new HashSet<>();
            for (JsonElement term : matches) {
                String normalized = TripChecklist.normalizeSearch(string(term, 60));
                if (normalized.isEmpty() || !terms.add(normalized)) throw new IllegalArgumentException("invalid match term");
                if (query.contains(normalized)) include = true;
            }
            if (include) result.add(new TripChecklist.Suggestion(id, title, category,
                    perDay ? Math.max(1, Math.min(7, days)) : quantity, important));
        }
        if (!hasGeneric) throw new IllegalArgumentException("missing generic templates");
        return result;
    }

    public static List<TripChecklist.Suggestion> load(InputStream source, String destination, int days) {
        try (InputStream input = source) {
            return read(input, destination, days);
        } catch (IOException | RuntimeException invalid) {
            return TripChecklist.suggestions(destination, days);
        }
    }

    /**
     * JsonParser.parseReader in old Gson enables lenient parsing internally and overwrites
     * duplicate keys. Read tokens directly with strict JsonReader and reject ambiguity.
     */
    private static JsonElement readElement(JsonReader reader, int depth) throws IOException {
        if (depth > 5) throw new IllegalArgumentException("asset nesting too deep");
        switch (reader.peek()) {
            case BEGIN_OBJECT:
                reader.beginObject();
                JsonObject object = new JsonObject();
                while (reader.hasNext()) {
                    String key = reader.nextName();
                    if (object.has(key) || object.size() >= ROW_KEYS.size())
                        throw new IllegalArgumentException("duplicate or excessive asset keys");
                    object.add(key, readElement(reader, depth + 1));
                }
                reader.endObject();
                return object;
            case BEGIN_ARRAY:
                reader.beginArray();
                JsonArray array = new JsonArray();
                while (reader.hasNext()) {
                    if (array.size() >= MAX_ROWS) throw new IllegalArgumentException("asset array too large");
                    array.add(readElement(reader, depth + 1));
                }
                reader.endArray();
                return array;
            case STRING:
                return new JsonPrimitive(reader.nextString());
            case NUMBER:
                String raw = reader.nextString();
                if (!raw.matches("[0-9]+")) throw new IllegalArgumentException("asset integer required");
                return new JsonPrimitive(Integer.parseInt(raw));
            case BOOLEAN:
                return new JsonPrimitive(reader.nextBoolean());
            default:
                throw new IllegalArgumentException("invalid asset token");
        }
    }

    private static JsonObject object(JsonElement element, Set<String> names) {
        if (element == null || !element.isJsonObject() || !element.getAsJsonObject().keySet().equals(names))
            throw new IllegalArgumentException("invalid asset object");
        return element.getAsJsonObject();
    }
    private static JsonArray array(JsonObject object, String name, int max) {
        JsonElement element = object.get(name);
        if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() > max)
            throw new IllegalArgumentException("invalid asset array");
        return element.getAsJsonArray();
    }
    private static String string(JsonElement element, int max) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("invalid asset string");
        String value = element.getAsString();
        if (value.isEmpty() || value.length() > max || !value.equals(value.trim()))
            throw new IllegalArgumentException("invalid asset text");
        return value;
    }
    private static int integer(JsonObject object, String name, int min, int max) {
        JsonElement element = object.get(name);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()
                || !element.getAsString().matches("[0-9]+"))
            throw new IllegalArgumentException("invalid asset number");
        int value = Integer.parseInt(element.getAsString());
        if (value < min || value > max) throw new IllegalArgumentException("asset number out of bounds");
        return value;
    }
    private static boolean bool(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean())
            throw new IllegalArgumentException("invalid asset boolean");
        return element.getAsBoolean();
    }
}
