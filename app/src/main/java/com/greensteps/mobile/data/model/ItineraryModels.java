package com.greensteps.mobile.data.model;

import com.google.gson.JsonElement;

import java.util.List;
import java.util.Map;

public final class ItineraryModels {

    public static class ItineraryItem {
        public transient boolean localOnly;
        @com.google.gson.annotations.SerializedName(value="imageUrl", alternate={"image_url","image","coverImage"}) public String imageUrl;
        public String id;
        @com.google.gson.annotations.SerializedName(value="title", alternate={"name"}) public String title;
        public String destination;
        public String days;
        public String status;
        @com.google.gson.annotations.SerializedName(value="cost", alternate={"totalCost"}) public JsonElement cost;
    }

    public static class AiChatRequest {
        public transient String localPlaceQuery;
        public String message;
        public String prompt;
        public String sessionId;
        public String destination;
        public Plan plannerState;
        public List<Trip> currentTours;
        public List<Map<String, String>> history;
        public List<Map<String, Object>> currentActivities;
        public Map<String,Object> companionContext;
        public Boolean agentMode;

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

    public static class Trip {
        public String id, destination, imageUrl, image, description;
        @com.google.gson.annotations.SerializedName(value="name", alternate={"title"}) public String name;
        @com.google.gson.annotations.SerializedName(value="price", alternate={"cost"}) public Double price;
        public Double rating;
        @com.google.gson.annotations.SerializedName(value="durationDays", alternate={"days"}) public Integer durationDays;
        public Boolean bookingAvailable;

        public CatalogItem toCatalog() {
            CatalogItem item = new CatalogItem();
            item.isTour = true;
            item.id = id;
            item.title = name;
            item.destination = destination;
            item.imageUrl = imageUrl;
            item.image = image;
            item.description = description;
            item.rating = rating;
            item.bookingEnabled = bookingAvailable;
            if (durationDays != null) item.days = String.valueOf(durationDays);
            if (price != null) item.cost = new com.google.gson.JsonPrimitive(price);
            return item;
        }
    }

    public static class Stop {
        public String time, name, serviceId, type;
        public boolean verified;
        public Double cost, carbon;
    }

    public static class Plan {
        public transient boolean manualDraft;
        public String name, destination, startDate, endDate;
        public List<List<Stop>> days;

        public boolean usable() {
            if (destination == null || destination.trim().isEmpty() || days == null || days.isEmpty() || days.size() > 14) return false;
            boolean found = false;
            for (List<Stop> day : days) {
                if (day == null || day.size() > 12) return false;
                for (Stop stop : day) {
                    if (stop == null || stop.name == null || stop.name.trim().isEmpty()) return false;
                    found = true;
                }
            }
            return found;
        }
    }

    public static class CompanionAction { public String type,label; }
    public static class AppAction { public String type,label,mode; public Boolean requiresConfirmation; public com.google.gson.JsonObject args; }
    public static class AgentPlan { public String status,source,reason; }
    public static class AiChatResponse {
        public List<Trip> tours;
        public Plan itinerary;
        public List<String> suggestedQuestions;
        public String type;
        public boolean success;
        public String reply;
        public String message;
        public String answer;
        public String action;
        public JsonElement recommendation;
        public Boolean contextUsed;
        public List<CompanionAction> companionActions;
        public List<AppAction> appActions;
        public AgentPlan agentPlan;
        public transient java.util.Set<String> openedAppActions=new java.util.HashSet<>();

        public String getBestReply() {
            if (reply != null && !reply.trim().isEmpty()) return reply.trim();
            if (answer != null && !answer.trim().isEmpty()) return answer.trim();
            if (message != null && !message.trim().isEmpty()) return message.trim();
            return "Trợ lý AI đã tiếp nhận yêu cầu của bạn.";
        }
    }
}
