package com.greensteps.mobile.data.model;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public final class CustomerModels {

    public static class FavoriteItem {
        public String id;
        @SerializedName(value="target_type",alternate={"type"}) public String type;
        @SerializedName("target_id")
        public String targetId;
        public String title;
        public String name;
        public String destination;
        @SerializedName(value="price",alternate={"cost"}) public Double cost;
        public String image;
        @SerializedName("image_url")
        public String imageUrl;

        public String getDisplayTitle() {
            if (title != null && !title.isEmpty()) return title;
            if (name != null && !name.isEmpty()) return name;
            return "Mục yêu thích";
        }
    }

    public static class FavoritesResponse {
        public int total;
        public boolean success;
        public List<FavoriteItem> items;
        public List<FavoriteItem> data;

        public List<FavoriteItem> getList() {
            if (items != null) return items;
            return data;
        }
    }

    public static class ReviewItem {
        public static class Author {
            public String fullname;
        }
        public Author user;
        public String text;
        public String id;
        @SerializedName("user_name")
        public String userName;
        public String username;
        public String fullname;
        public Integer rating;
        public String comment;
        public String content;
        @SerializedName(value="createdAt", alternate={"created_at"})
        public String createdAt;
        public int likesCount;
        public boolean verified;
        public List<ReviewItem> replies;

        public String getAuthor() {
            if (user != null && user.fullname != null && !user.fullname.trim().isEmpty()) return user.fullname.trim();
            if (fullname != null && !fullname.isEmpty()) return fullname;
            if (userName != null && !userName.isEmpty()) return userName;
            if (username != null && !username.isEmpty()) return username;
            return "Khách hàng";
        }

        public String getBody() {
            if (text != null && !text.trim().isEmpty()) return text.trim();
            if (comment != null && !comment.isEmpty()) return comment;
            if (content != null && !content.isEmpty()) return content;
            return "";
        }
    }

    public static class PostReviewRequest {
        public String tourId;
        public String serviceId;
        public int rating;
        @SerializedName("text") public String comment;
        public String parentCommentId;

        public PostReviewRequest(String tourId, String serviceId, int rating, String comment) {
            this.tourId = tourId;
            this.serviceId = serviceId;
            this.rating = rating;
            this.comment = comment;
        }
    }

    public static class VoucherItem {
        public String id;
        public String code;
        public String title;
        public String description;
        public Double discount;
        @SerializedName("discount_amount")
        public Double discountAmount;
        @SerializedName("discount_percent")
        public Double discountPercent;
        public String status;
        @SerializedName("expires_at")
        public String expiresAt;
    }

    public static class VouchersResponse {
        public boolean success;
        public List<VoucherItem> vouchers;
        public List<VoucherItem> data;

        public List<VoucherItem> getList() {
            if (vouchers != null) return vouchers;
            return data;
        }
    }

    public static class ValidateVoucherRequest {
        public String code;
        public double amount;

        public ValidateVoucherRequest(String code, double amount) {
            this.code = code;
            this.amount = amount;
        }
    }

    public static class ValidateVoucherResponse {
        public boolean success;
        public boolean valid;
        public String message;
        @SerializedName(value = "discount_amount", alternate = {"discountAmount"})
        public double discountAmount;
        public double discount;
        public double finalAmount;

        public double estimate(double payable) {
            if (payable <= 0 || !Double.isFinite(payable)) return 0;
            double value = discountAmount > 0 ? discountAmount : payable * discount / 100;
            return Double.isFinite(value) ? Math.max(0, Math.min(payable, value)) : 0;
        }
    }

    public static class CommunityPost {
        public boolean isSaved;
        public String itemId;
        public String type;
        public transient boolean fetching;
        public String id;
        public String authorId;
        public String title;
        public String content;
        public String text;
        public String author;
        public String avatar;
        public String time;
        public String postType;
        public String tripName;
        public String dest;
        public String location;
        public String days;
        public Double rating;
        @SerializedName("user_name")
        public String userName;
        public String fullname;
        public Integer likes;
        public Integer comments;
        public Integer shares;
        public Integer saves;
        @SerializedName("likes_count")
        public Integer likesCount;
        @SerializedName("comments_count")
        public Integer commentsCount;
        public String image;
        public List<String> images;
        public String videoUrl;
        public List<String> hashtags;
        @SerializedName("created_at")
        public String createdAt;

        public String getAuthorName() {
            if (author != null && !author.isEmpty()) return author;
            if (fullname != null && !fullname.isEmpty()) return fullname;
            if (userName != null && !userName.isEmpty()) return userName;
            return "Thành viên GreenSteps";
        }

        public String getAvatarUrl() {
            return com.greensteps.mobile.config.AppConfig.resolveImageUrl(avatar);
        }

        public String getDisplayText() {
            if (text != null && !text.trim().isEmpty()) return text.trim();
            if (content != null && !content.trim().isEmpty()) return content.trim();
            if (title != null && !title.trim().isEmpty()) return title.trim();
            return "";
        }

        public java.util.ArrayList<String> photoUrls() {
            java.util.LinkedHashSet<String> urls = new java.util.LinkedHashSet<>();
            if (image != null) urls.add(com.greensteps.mobile.config.AppConfig.resolveImageUrl(image));
            if (images != null) for (String raw : images)
                if (raw != null) urls.add(com.greensteps.mobile.config.AppConfig.resolveImageUrl(raw));
            urls.remove("");
            urls.remove(null);
            return new java.util.ArrayList<>(urls);
        }

        public String getDisplayImage() {
            List<String> urls = photoUrls();
            return urls.isEmpty() ? "" : urls.get(0);
        }

        public int getLikesCount() {
            if (likes != null) return likes;
            return likesCount != null ? likesCount : 0;
        }

        public int getCommentsCount() {
            if (comments != null) return comments;
            return commentsCount != null ? commentsCount : 0;
        }

        public String getHashtagsText() {
            if (hashtags == null || hashtags.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(3, hashtags.size()); i++) {
                String tag = hashtags.get(i);
                if (tag == null || tag.trim().isEmpty()) continue;
                if (sb.length() > 0) sb.append(" ");
                sb.append(tag.startsWith("#") ? tag : "#" + tag);
            }
            return sb.toString();
        }
    }

    public static class CommunityPostsResponse {
        public boolean success;
        public List<CommunityPost> posts;
        public List<CommunityPost> data;

        public List<CommunityPost> getList() {
            if (posts != null) return posts;
            return data;
        }
    }

    public static class CreatePostRequest {
        public final String text;
        public final String image;
        public String challengeId;
        public String postType, videoUrl, itineraryId, tripName, location;
        public List<String> images, hashtags;
        public Boolean allowClone, allowCollab;
        public void setMedia(String type, List<String> imageUrls, String video) {
            if (!java.util.Arrays.asList("post","question","reel").contains(type)) throw new IllegalArgumentException("Post type");
            if (imageUrls == null || imageUrls.size() > 8) throw new IllegalArgumentException("Image count");
            if ("reel".equals(type) != (video != null && video.startsWith("https://"))) throw new IllegalArgumentException("Video");
            this.postType=type; this.images=new java.util.ArrayList<>(new java.util.LinkedHashSet<>(imageUrls)); this.videoUrl=video;
        }
        public CreatePostRequest(String title, String content) { this(title, content, null); }
        public CreatePostRequest(String title, String content, String image) {
            this.text = title == null || title.trim().isEmpty() ? content : title.trim() + "\n" + content;
            this.image = image == null || image.isEmpty() ? null : image;
        }
    }

    public static class UpdateCommunityPostRequest {
        public final String text, location;
        public final List<String> hashtags;
        // Intentionally omit images/video if not edited, preserving original attachments.
        public UpdateCommunityPostRequest(String text, String location, List<String> hashtags) {
            if (text == null || text.trim().isEmpty() || text.trim().length() > 5000) throw new IllegalArgumentException("Post text");
            this.text = text.trim();
            this.location = location == null ? "" : location.trim();
            if (this.location.length() > 160) throw new IllegalArgumentException("Location");
            this.hashtags = hashtags == null ? java.util.Collections.emptyList() : hashtags;
        }
    }
    public static class WalletTransactionItem {
        public String id;
        public String type;
        public Double amount;
        public String status;
        @SerializedName(value="description", alternate={"desc"}) public String description;
        @SerializedName(value="created_at", alternate={"date","createdAt"})
        public String createdAt;
    }

    public static class WalletTransactionsResponse {
        public boolean success;
        public List<WalletTransactionItem> transactions;
        public List<WalletTransactionItem> data;

        public List<WalletTransactionItem> getList() {
            if (transactions != null) return transactions;
            return data;
        }
    }

    public static class CreateItineraryRequest {
        public String id = "iti_" + java.util.UUID.randomUUID();
        public String source;
        public String startDate, endDate;
        public List<List<ItineraryModels.Stop>> daysData;

        public void attachPlan(ItineraryModels.Plan plan) {
            if (!plan.usable()) throw new IllegalArgumentException("Invalid itinerary");
            id = null; // For AI drafts the backend assigns the identifier.
            source = "ai";
            daysData = plan.days;
            startDate = plan.startDate;
            endDate = plan.endDate;
        }
        @SerializedName("name") public String title;
        public String destination;
        public String days;
        public String notes;

        public CreateItineraryRequest(String title, String destination, String days, String notes) {
            this.title = title;
            this.destination = destination;
            this.days = days;
            this.notes = notes;
        }
    }

    public static class UpdateProfileRequest {
        public String dob;
        public String gender;
        public String address;
        public String avatarUrl;
        public String fullname;
        public String phone;

        public UpdateProfileRequest(String fullname, String phone) {
            this.fullname = fullname;
            this.phone = phone;
        }
    }
}
