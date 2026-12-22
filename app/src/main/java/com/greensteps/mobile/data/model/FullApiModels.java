package com.greensteps.mobile.data.model;

import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;

import java.util.List;
import java.util.Map;

public final class FullApiModels {

    // --- M01: Auth, Forgot Password, Security ---
    public static class EmailRequest {
        public String email;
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
        public String img;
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

    public static class RouteResponse {
        public boolean success;
        public double distanceKm;
        public double durationMin;
        public String distanceText;
        public String durationText;
        public List<LatLngPoint> geometry;
        public List<LatLngPoint> coordinates;
        public List<LatLngPoint> path;

        public List<LatLngPoint> getBestPath() {
            if (geometry != null && !geometry.isEmpty()) return geometry;
            if (coordinates != null && !coordinates.isEmpty()) return coordinates;
            return path;
        }
    }

    // --- M06: Transport ---
    public static class TransportVehicle {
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
        public String id;
        @SerializedName("_id")
        public String mongoId;
        public String title;
        public String name;
        public String route;
        public String origin;
        public String destination;
        public String departureTime;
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
            if (route != null && !route.isEmpty()) return route;
            return "Phương tiện xanh";
        }

        public String getDisplaySubtitle() {
            if (route != null && !route.isEmpty()) return route;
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
            }
            return com.greensteps.mobile.config.AppConfig.resolveImageUrl(raw);
        }

        public double getPriceValue() {
            if (price != null && price > 0) return price;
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

    public static class TransportBookingRequest {
        public String kind; // "trip" or "rental"
        public String targetId;
        public String date;
        public int seats;
        public TransportBookingRequest(String kind, String targetId, String date, int seats) {
            this.kind = kind;
            this.targetId = targetId;
            this.date = date;
            this.seats = seats;
        }
    }

    public static class TransportBookingItem {
        public String id;
        public String title;
        public String status;
        public String date;
        public Double amount;
    }

    public static class TransportBookingsResponse {
        public boolean success;
        public List<TransportBookingItem> bookings;
        public List<TransportBookingItem> data;
    }

    // --- M07: Local Food ---
    public static class FoodPlaceItem {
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

    public static class FoodReservationRequest {
        public String date;
        public String time;
        public int guests;
        public String note;
        public FoodReservationRequest(String date, String time, int guests, String note) {
            this.date = date;
            this.time = time;
            this.guests = guests;
            this.note = note;
        }
    }

    // --- M09: Schedule Editor & AI ---
    public static class ItineraryDetailResponse {
        public String status;
        public boolean success;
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
        public String email;
        public InviteRequest(String email) { this.email = email; }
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
