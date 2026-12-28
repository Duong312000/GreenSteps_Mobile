package com.greensteps.mobile.data.model;

import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;

import java.util.List;
import java.util.Map;

public final class FullApiModels {
    public static class SupportContactResponse {
        public boolean available;
        public String phone,email,hours;
    }

    // --- M01: Auth, Forgot Password, Security ---
    public static class EmailRequest {
        public String email;
        public String fullname;
        public EmailRequest(String email) { this.email = email; }
    }

    public static class ResetPasswordRequest {
        public String resetToken;
        public String newPassword;
        public ResetPasswordRequest(String resetToken, String newPassword) {
            this.resetToken = resetToken;
            this.newPassword = newPassword;
        }
    }

    public static class ResetOtpResponse {
        public boolean success;
        public String message;
        public String resetToken;
    }

    public static class ChangePasswordRequest {
        public String currentPassword;
        public String newPassword;
        public ChangePasswordRequest(String currentPassword, String newPassword) {
            this.currentPassword = currentPassword;
            this.newPassword = newPassword;
        }
    }

    public static class SecurityOverviewResponse {
        public boolean success;
        public String email;
        public boolean emailVerified;
        public int activeSessionsCount;
        public String lastPasswordChangedAt;
    }

    public static class SessionItem {
        public String id;
        public String sessionId;
        public String device;
        public String userAgent;
        public String ip;
        public boolean current;
        public String lastActiveAt;
    }

    public static class SessionsResponse {
        public boolean success;
        public List<SessionItem> sessions;
    }

    public static class EmailChangeRequest {
        public String newEmail;
        public String password;
        public EmailChangeRequest(String newEmail, String password) {
            this.newEmail = newEmail;
            this.password = password;
        }
    }

    public static class EmailChangeConfirmRequest {
        public String otp;
        public EmailChangeConfirmRequest(String otp) { this.otp = otp; }
    }

    // --- M02: Notifications ---
    public static class NotificationItem {
        public String link;
        @SerializedName(value="reference_id", alternate={"referenceId"}) public String referenceId;
        public String id;
        public String title;
        public String message;
        public String type;
        public boolean read;
        @SerializedName("created_at")
        public String createdAt;
    }

    public static class NotificationsResponse {
        public boolean success;
        public List<NotificationItem> notifications;
        public List<NotificationItem> data;
    }

    // --- M03 & M04: Geography & EcoScore ---
    public static class GeographyItem {
        public String id;
        public String name;
        public String slug;
        public String description;
        public String image;
        @SerializedName("image_url")
        public String imageUrl;
        public String coverImage;
        public String province;
        public String region;
        public Double ecoScore;

        public String getDisplayImage() {
            if (image != null && !image.trim().isEmpty()) return com.greensteps.mobile.config.AppConfig.resolveImageUrl(image);
            if (imageUrl != null && !imageUrl.trim().isEmpty()) return com.greensteps.mobile.config.AppConfig.resolveImageUrl(imageUrl);
            if (coverImage != null && !coverImage.trim().isEmpty()) return com.greensteps.mobile.config.AppConfig.resolveImageUrl(coverImage);
            return "";
        }
    }

    public static class GeographyListResponse {
        public boolean success;
        public List<GeographyItem> items;
        public List<GeographyItem> data;
        public Integer total;

        public List<GeographyItem> getList() {
            if (items != null) return items;
            return data;
        }
    }

    public static class EcoScoreResponse {
        public boolean success;
        public Double score;
        public String grade;
        public List<String> criteria;
        public Map<String, Object> breakdown;
    }

    // --- M05: Maps ---
    public static class MapPlaceItem {
        // Existing map endpoints already include the Google Places types array.
        public List<String> types;
        public String id;
        @SerializedName("place_id")
        public String placeId;
        public String title;
        public String name;
        public String address;
        public Double lat;
        public Double lng;
        public Double rating;
        public String hours;
        public List<String> weekdayText;
        public String img;
        public JsonElement photos;
        public String destination;

        public String getDisplayName() {
            if (title != null && !title.isEmpty()) return title;
            if (name != null && !name.isEmpty()) return name;
            return "Địa điểm GreenSteps";
        }

        public String getDisplayImage() {
            return com.greensteps.mobile.config.AppConfig.resolveImageUrl(img);
        }
    }

    public static class MapPlacesResponse {
        public boolean success;
        public List<MapPlaceItem> places;
        public List<MapPlaceItem> data;
        public MapPlaceItem place;
    }

    public static class RouteRequest {
        public LatLngPoint origin;
        public LatLngPoint destination;
        public List<LatLngPoint> waypoints;
        public String travelMode;
        public List<LatLngPoint> points;
        public String mode;

        public RouteRequest(LatLngPoint origin, LatLngPoint destination, List<LatLngPoint> waypoints, String travelMode) {
            this.origin = origin;
            this.destination = destination;
            this.waypoints = waypoints;
            this.travelMode = travelMode != null ? travelMode : "DRIVING";
            this.mode = this.travelMode;
        }

        public RouteRequest(List<LatLngPoint> points, String mode) {
            this.points = points;
            this.mode = mode;
            this.travelMode = mode != null && mode.equalsIgnoreCase("walking") ? "WALKING" : "DRIVING";
            if (points != null && points.size() >= 2) {
                this.origin = points.get(0);
                this.destination = points.get(points.size() - 1);
                if (points.size() > 2) {
                    this.waypoints = points.subList(1, points.size() - 1);
                }
            }
        }
    }

    public static class LatLngPoint {
        public double lat;
        public double lng;
        public LatLngPoint(double lat, double lng) { this.lat = lat; this.lng = lng; }
    }

    public static class RouteStep {
        public String instruction;
        public String maneuver;
        public String distance;
        public String duration;
        public int meters;
    }

    public static class RouteResponse {
        public List<RouteStep> steps;
        public String travelMode;
        public boolean success;
        public double distanceKm;
        public double durationMin;
        public double distanceMeters;
        public double durationSeconds;
        public String encodedPolyline;
        @SerializedName(value = "distanceText", alternate = {"distance"})
        public String distanceText;
        @SerializedName(value = "durationText", alternate = {"duration"})
        public String durationText;

        public double kilometers() { return distanceMeters > 0 ? distanceMeters / 1000.0 : distanceKm; }
        public double minutes() { return durationSeconds > 0 ? durationSeconds / 60.0 : durationMin; }
        public List<LatLngPoint> geometry;
        public List<LatLngPoint> coordinates;
        public List<LatLngPoint> path;

        public List<LatLngPoint> getBestPath() {
            if (geometry != null && !geometry.isEmpty()) return geometry;
            if (coordinates != null && !coordinates.isEmpty()) return coordinates;
            if (path != null && !path.isEmpty()) return path;
            if (encodedPolyline == null || encodedPolyline.isEmpty()) return null;
            java.util.ArrayList<LatLngPoint> decoded = new java.util.ArrayList<>();
            // Google E5 stores signed coordinate deltas in alternating latitude/longitude groups.
            int lat = 0, lng = 0, bits = 0, shift = 0;
            boolean latitude = true;
            for (int i = 0; i < encodedPolyline.length(); i++) {
                int chunk = encodedPolyline.charAt(i) - 63;
                if (chunk < 0 || chunk > 63 || shift > 25) return null;
                bits |= (chunk & 31) << shift;
                if ((chunk & 32) != 0) { shift += 5; continue; }
                int delta = (bits >>> 1) ^ -(bits & 1);
                if (latitude) {
                    lat += delta;
                    if (Math.abs(lat) > 9000000) return null;
                } else {
                    lng += delta;
                    if (Math.abs(lng) > 18000000) return null;
                    decoded.add(new LatLngPoint(lat / 100000.0, lng / 100000.0));
                }
                latitude = !latitude;
                shift = bits = 0;
            }
            if (!latitude || shift != 0 || decoded.size() < 2) return null;
            return path = decoded;
        }
    }

    // --- M06: Transport ---
    public static class TransportVehicle {
        public List<String> images;
        public Integer capacity;
        public String id;
        public String name;
        public String brand;
        public String model;
        public String type;
        public String image;
        @SerializedName("image_url")
        public String imageUrl;
        public Integer seats;
        @SerializedName("fuel_type")
        public String fuelType;
    }

    public static class TransportPartner {
        public String id;
        public String name;
        public String phone;
    }

    public static class TransportItem {
        public Boolean available;
        public TransportQuote quote;
        public Double price_per_person;
        public Integer available_seats;
        public List<TransportStop> stops;
        public String rental_conditions;
        public String id;
        @SerializedName("_id")
        public String mongoId;
        public String title;
        public String name;
        public com.google.gson.JsonElement route;
        public String origin;
        public String destination;
        @SerializedName(value="departure_time", alternate={"departureTime"}) public String departureTime;
        public String vehicleType;
        @SerializedName("pickup_location")
        public String pickupLocation;
        @SerializedName("price_per_day")
        public Double pricePerDay;
        @SerializedName("price_per_hour")
        public Double pricePerHour;
        public Double deposit;
        @SerializedName("booking_notice")
        public String bookingNotice;
        public Double price;
        public Double cost;
        public Double carbonSavedKg;
        public String image;
        @SerializedName("image_url")
        public String imageUrl;
        public TransportVehicle vehicle;
        public TransportPartner partner;

        public String getId() {
            if (id != null && !id.isEmpty()) return id;
            return mongoId != null ? mongoId : "";
        }

        public String getDisplayTitle() {
            if (title != null && !title.isEmpty()) return title;
            if (name != null && !name.isEmpty()) return name;
            if (vehicle != null && vehicle.name != null && !vehicle.name.isEmpty()) return vehicle.name;
            if (route != null && route.isJsonPrimitive()) return route.getAsString();
            if (route != null && route.isJsonObject()) {
                com.google.gson.JsonObject r = route.getAsJsonObject();
                if (r.has("origin") && r.has("destination") && r.get("origin").isJsonPrimitive() && r.get("destination").isJsonPrimitive()) return r.get("origin").getAsString() + " → " + r.get("destination").getAsString();
            }
            return "Phương tiện xanh";
        }

        public String getDisplaySubtitle() {
            if (route != null && route.isJsonPrimitive()) return route.getAsString();
            if (route != null && route.isJsonObject()) {
                com.google.gson.JsonObject r = route.getAsJsonObject();
                if (r.has("origin") && r.has("destination") && r.get("origin").isJsonPrimitive() && r.get("destination").isJsonPrimitive()) return r.get("origin").getAsString() + " → " + r.get("destination").getAsString();
            }
            if (pickupLocation != null && !pickupLocation.isEmpty()) return pickupLocation;
            if (destination != null && !destination.isEmpty()) return destination;
            if (vehicle != null && vehicle.type != null) return vehicle.type;
            return "Di chuyển thân thiện môi trường";
        }

        public String getDisplayImage() {
            String raw = image;
            if ((raw == null || raw.trim().isEmpty()) && imageUrl != null) raw = imageUrl;
            if ((raw == null || raw.trim().isEmpty()) && vehicle != null) {
                raw = (vehicle.image != null && !vehicle.image.isEmpty()) ? vehicle.image : vehicle.imageUrl;
                if ((raw == null || raw.isEmpty()) && vehicle.images != null && !vehicle.images.isEmpty()) raw = vehicle.images.get(0);
            }
            return com.greensteps.mobile.config.AppConfig.resolveImageUrl(raw);
        }

        public double getPriceValue() {
            if (price != null && price > 0) return price;
            if (price_per_person != null) return price_per_person;
            if (pricePerDay != null && pricePerDay > 0) return pricePerDay;
            if (cost != null && cost > 0) return cost;
            return pricePerHour != null ? pricePerHour : 0;
        }
    }

    public static class TransportListResponse {
        public boolean success;
        public List<TransportItem> trips;
        public List<TransportItem> rentals;
        public List<TransportItem> data;
    }

    public static class TransportQuote { public Double total_price,deposit; public String rental_start,rental_end; }

    public static class TransportStop {
        public String id, name, address, estimated_time;
        public Integer order;
        public Boolean allow_pickup, allow_dropoff;
    }

    public static class TransportDetailResponse {
        public TransportItem data;
    }

    public static class TransportBookingRequest {
        public String rental_id, rental_start, rental_end;
        public String trip_id, pickup_stop_id, dropoff_stop_id;
        public Integer passenger_count;
    }

    public static class TransportBookingResult {
        public TransportBookingItem data;
    }

    public static class TransportBookingItem {
        @SerializedName(value="_id", alternate={"id"}) public String id;
        @SerializedName(value="booking_code", alternate={"title"}) public String title;
        @SerializedName(value="booking_status", alternate={"status"}) public String status;
        @SerializedName(value="service_start", alternate={"date"}) public String date;
        @SerializedName(value="total_price", alternate={"amount"}) public Double amount;
        public boolean can_cancel;
        public TransportVehicle vehicle;
    }

    public static class TransportBookingsResponse {
        public boolean success;
        public List<TransportBookingItem> bookings;
        public List<TransportBookingItem> data;
    }

    // --- M07: Local Food ---
    public static class FoodPlaceItem {
        public List<String> reservationSlots;
        public Boolean bookingEnabled;
        public Integer capacity;
        public String id;
        public String name;
        public String title;
        public String category;
        public String destination;
        public String address;
        public String cuisine;
        public String description;
        public String hours;
        public Double rating;
        public Integer reviewCount;
        public Double avgPrice;
        public Double priceMin;
        public Double priceMax;
        public String priceUnit;
        public String image;
        @SerializedName("image_url")
        public String imageUrl;

        public String getDisplayName() {
            if (name != null && !name.isEmpty()) return name;
            if (title != null && !title.isEmpty()) return title;
            return "Ẩm thực địa phương";
        }

        public String getDisplayImage() {
            String raw = (image != null && !image.trim().isEmpty()) ? image : imageUrl;
            return com.greensteps.mobile.config.AppConfig.resolveImageUrl(raw);
        }

        public String getDisplayCategory() {
            if (category != null && !category.trim().isEmpty()) return category.trim();
            if (cuisine != null && !cuisine.trim().isEmpty()) return cuisine.trim();
            return "Đặc sản bản địa";
        }

        public String getDisplayPrice() {
            if (priceMin != null && priceMax != null && priceMax > 0) {
                return com.greensteps.mobile.util.FormatUtils.formatVnd(priceMin)
                        + " - " + com.greensteps.mobile.util.FormatUtils.formatVnd(priceMax);
            }
            if (avgPrice != null && avgPrice > 0) {
                return com.greensteps.mobile.util.FormatUtils.formatVnd(avgPrice);
            }
            return "Giá tại quán";
        }
    }

    public static class FoodListResponse {
        public boolean success;
        public List<FoodPlaceItem> places;
        public List<FoodPlaceItem> data;
        public FoodPlaceItem place;
    }

    public static class FoodReservationResult {
        public String id, status,managementCapability,date,time,placeName;
        public Integer guests; public Boolean paymentRequired;
    }

    public static class FoodReservationRequest {
        public String fullname, phone, idempotencyKey;
        public String date;
        public String time;
        public int guests;
        public FoodReservationRequest(String date, String time, int guests, String fullname, String phone) {
            this.date = date;
            this.time = time;
            this.guests = guests;
            this.fullname = fullname;
            this.phone = phone;
        }
    }

    // --- M09: Schedule Editor & AI ---
    public static class Collaborator {
        public String id, username, fullname, avatarUrl, role;
        public String displayName() {
            if (fullname != null && !fullname.isBlank()) return fullname;
            return username != null && !username.isBlank() ? username : "Thành viên";
        }
    }

    public static class TripMemberRoster {
        public boolean success;
        public String collaborationRole;
        public Long revision;
        public List<Collaborator> members;
    }
    public static class TripInvite {
        public String inviteId,email,role,expiresAt,consumedAt,revokedAt;
    }
    public static class TripInviteRoster {
        public boolean success;
        public List<TripInvite> invites;
    }
    public static class TripOperationSummary {
        public Boolean canRestore;
        public Long revision;
        public String actorId,summary,at;
    }
    public static class TripHistory {
        public boolean success;
        public Long revision;
        public List<TripOperationSummary> operations;
    }
    public static class ItineraryDetailResponse {
        public Long collaborationEpoch;
        public Long revision;
        public String collaborationRole;
        @SerializedName(value="user_id", alternate={"userId"}) public String userId;
        public List<Collaborator> collaborators;
        @com.google.gson.annotations.SerializedName("start_date") public String startDate;
        @com.google.gson.annotations.SerializedName("end_date") public String endDate;
        public String status;
        public boolean success;
        @SerializedName(value="imageUrl",alternate={"image_url","image"}) public String imageUrl;
        public String id;
        public String title;
        public String name;
        public String destination;
        public String days;
        public Double totalCost;
        public Double totalCarbon;
        public List<JsonElement> activities;
        public List<List<JsonElement>> daysData;

        public String getDisplayTitle() {
            if (name != null && !name.isEmpty()) return name;
            if (title != null && !title.isEmpty()) return title;
            return "Lịch trình du lịch";
        }
    }

    public static class SaveItineraryRequest {
        public Long baseRevision;
        public String opId;
        @com.google.gson.annotations.SerializedName("start_date") public String startDate;
        @com.google.gson.annotations.SerializedName("end_date") public String endDate;
        @SerializedName(value="imageUrl",alternate={"image_url","image"}) public String imageUrl;
        public String id;
        public String name;
        public String destination;
        public int days;
        public double totalCost;
        public double totalCarbon;
        public List<List<Map<String, Object>>> daysData;

        public SaveItineraryRequest(String id, String name, String destination, int days,
                                    double totalCost, double totalCarbon,
                                    List<List<Map<String, Object>>> daysData) {
            this.id = id;
            this.name = name;
            this.destination = destination;
            this.days = days;
            this.totalCost = totalCost;
            this.totalCarbon = totalCarbon;
            this.daysData = daysData;
        }
    }

    public static class InviteRequest {
        public String emails;
        public String inviteUrl;
        public String role;
        public InviteRequest(String email) { this(email, null); }
        public InviteRequest(String email, String inviteUrl) { this.emails = email; this.inviteUrl = inviteUrl; }
        public static InviteRequest forRole(String email,String role) {
            InviteRequest r=new InviteRequest(email);
            r.role=role;
            return r;
        }
    }

    public static class PayItineraryRequest {
        public String itineraryId;
        public PayItineraryRequest(String itineraryId) { this.itineraryId = itineraryId; }
    }

    // --- M10: Promotions ---
    public static class RedeemVoucherRequest {
        public int points;
        public RedeemVoucherRequest(int points) { this.points = points; }
    }

    // --- M11: Booking Quote, Lookup, Change Request, Refund ---
    public static class QuoteRequest {
        public String paymentMethod;
        public String type;
        public String targetId;
        public String bookingDate;
        public int guests;
        public String roomId;
        public Integer roomCount;
        public String checkOutDate;
        public String flashSaleId;
        public QuoteRequest(String type, String targetId, String bookingDate, int guests) {
            this.type = type;
            this.targetId = targetId;
            this.bookingDate = bookingDate;
            this.guests = guests;
        }
    }

    public static class Pricing {
        public Double total;
        public Double deposit;
        public Double amountDueNow;
        public Double remaining;

        public Double payable() {
            if (total == null || total <= 0 || !Double.isFinite(total)) return null;
            Double now = amountDueNow;
            if (now == null) now = deposit != null && deposit > 0 ? deposit : total;
            return Double.isFinite(now) && now >= 0 && now <= total ? now : null;
        }
    }

    public static class QuoteResponse extends Pricing {
        public boolean success;
        public Pricing pricing;
        public String message;

        public Pricing amounts() {
            return pricing == null ? this : pricing;
        }
    }

    public static class CheckoutOtpRequest {
        public String email;
        public String otp;
        public String fullname, phone, idempotencyKey;
        public CheckoutOtpRequest(String email, String otp) {
            this.email = email;
            this.otp = otp;
        }
    }

    public static class ChangeRequestCreate {
        public final String booking_id;
        public final String booking_type;
        public final String type = "date_change";
        public final java.util.Map<String, String> old_content;
        public final java.util.Map<String, String> new_content;
        public final String notes;

        public ChangeRequestCreate(BookingModels.BookingItem booking, String date, String reason) {
            booking_id = booking.id;
            booking_type = "tour".equals(booking.type) ? "tour" : "service";
            old_content = java.util.Collections.singletonMap("date", booking.bookingDate);
            new_content = java.util.Collections.singletonMap("date", date);
            notes = reason;
        }
    }

    public static class RefundRequestBody {
        public String bookingId;
        public String reason;
        public RefundRequestBody(String bookingId, String reason) {
            this.bookingId = bookingId;
            this.reason = reason;
        }
    }

    public static class SepayConfigResponse {
        public boolean configured;
        public String environment;
    }

    // --- M12: Wallet v2 ---
    public static class WalletActionRequest {
        public Integer amount;
        public Integer points;
        public String email;
        public String bankName;
        public String bankAccount;
        public String accountHolder;
    }

    // --- M13: Community Full ---
    public static class UploadBase64Request {
        public String base64;
        public String type;
        public UploadBase64Request(String base64, String type) {
            this.base64 = base64;
            this.type = type;
        }
    }

    public static class UploadBase64Response {
        public boolean success;
        public String url;
    }

    public static class CommentItem {
        public String id;
        public String author;
        public String fullname;
        @SerializedName(value = "text", alternate = {"content"})
        public String content;
        public int helpfulCount;
        public CommentAuthor user;
        public List<CommentItem> replies;

        public String displayAuthor() {
            if (user != null && user.fullname != null && !user.fullname.trim().isEmpty()) return user.fullname;
            if (fullname != null && !fullname.trim().isEmpty()) return fullname;
            return author == null || author.trim().isEmpty() ? "Thành viên" : author;
        }
    }

    public static class CommentAuthor {
        public String fullname;
    }

    public static class AddCommentRequest {
        public final String text;
        public final String parentCommentId;

        public AddCommentRequest(String content) { this(content, null); }

        public AddCommentRequest(String content, String parentCommentId) {
            this.text = content;
            this.parentCommentId = parentCommentId;
        }
    }

    public static class ReportContentRequest {
        public String targetType;
        public String targetId;
        public String reason;
        public String details;
        public ReportContentRequest(String targetType, String targetId, String reason, String details) {
            this.targetType = targetType;
            this.targetId = targetId;
            this.reason = reason;
            this.details = details;
        }
    }

    public static class StandardItem {
        public String id;
        public String title;
        public String description;
    }

    public static class ChallengeResponse {
        public String id;
        public String hashtag;
        public String badge;
        public String image;
        public Integer points;
        public Integer participantCount;
        public boolean joined;

        public String tag() {
            return hashtag == null ? "" : hashtag.trim().replaceFirst("^#+", "");
        }

        public boolean canJoin() {
            return id != null && !id.trim().isEmpty() && !tag().isEmpty() && !joined;
        }

        public String reward() {
            String label = points == null ? "" : points + " điểm";
            if (badge != null && !badge.trim().isEmpty()) {
                if (!label.isEmpty()) label += " · ";
                label += badge;
            }
            return label;
        }

        public String standings() {
            if (leaderboard == null) return "";
            StringBuilder list = new StringBuilder();
            int rank = 0;
            for (Map<String, Object> row : leaderboard) {
                if (row == null || row.get("name") == null || !(row.get("points") instanceof Number)) continue;
                if (rank == 0) list.append("Bảng xếp hạng điểm xanh");
                list.append("\n").append(++rank).append(".  ").append(row.get("name"))
                        .append("  ·  ").append(((Number) row.get("points")).longValue()).append(" điểm");
            }
            return list.toString();
        }

        public boolean success;
        public String title;
        public String description;
        public List<Map<String, Object>> leaderboard;
        public List<Map<String, Object>> hashtags;
    }
}
