package com.greensteps.mobile.data.model;

import com.google.gson.JsonElement;

import java.util.List;
import java.util.Map;

public final class ItineraryModels {

    public static class ItineraryItem {
        public String id;
        @com.google.gson.annotations.SerializedName(value="title", alternate={"name"}) public String title;
        public String destination;
        public String days;
        public String status;
        @com.google.gson.annotations.SerializedName(value="cost", alternate={"totalCost"}) public JsonElement cost;
    }

    public static class AiChatRequest {
        public String message;
        public String prompt;
        public List<Map<String, String>> history;

        public AiChatRequest(String message) {
            this.message = message;
            this.prompt = message;
        }

        public AiChatRequest(String message, List<Map<String, String>> history) {
            this.message = message;
            this.prompt = message;
            this.history = history;
        }
    }

    public static class AiChatResponse {
        public boolean success;
        public String reply;
        public String message;
        public String answer;

        public String getBestReply() {
            if (reply != null && !reply.trim().isEmpty()) return reply.trim();
            if (answer != null && !answer.trim().isEmpty()) return answer.trim();
            if (message != null && !message.trim().isEmpty()) return message.trim();
            return "Trợ lý AI đã tiếp nhận yêu cầu của bạn.";
        }
    }
}
