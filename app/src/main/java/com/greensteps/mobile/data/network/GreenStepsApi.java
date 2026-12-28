package com.greensteps.mobile.data.network;

import com.greensteps.mobile.data.model.AuthModels;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.data.model.SepayModels;
import com.greensteps.mobile.data.model.WalletModels;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.PATCH;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface GreenStepsApi {

    // --- M01: Auth & Account Security ---
    @POST("auth/login")
    Call<AuthModels.AuthResponse> login(@Body AuthModels.LoginRequest body);

    @POST("auth/register")
    Call<AuthModels.AuthResponse> register(@Body AuthModels.RegisterRequest body);

    @POST("auth/register/verify-otp")
    Call<AuthModels.AuthResponse> verifyOtp(@Body AuthModels.VerifyOtpRequest body);

    @POST("auth/register/resend-otp")
    Call<BookingModels.BasicResponse> resendRegisterOtp(@Body FullApiModels.EmailRequest body);

    @POST("auth/forgot-password/request-otp")
    Call<BookingModels.BasicResponse> requestForgotOtp(@Body FullApiModels.EmailRequest body);

    @POST("auth/forgot-password/verify-otp")
    Call<FullApiModels.ResetOtpResponse> verifyForgotOtp(@Body AuthModels.VerifyOtpRequest body);

    @POST("auth/forgot-password/reset")
    Call<BookingModels.BasicResponse> resetPassword(@Body FullApiModels.ResetPasswordRequest body);

    @GET("auth/profile")
    Call<AuthModels.ProfileResponse> getProfile();

    @PUT("auth/profile")
    Call<AuthModels.ProfileResponse> updateProfile(@Body CustomerModels.UpdateProfileRequest body);

    @PUT("auth/change-password")
    Call<BookingModels.BasicResponse> changePassword(@Body FullApiModels.ChangePasswordRequest body);

    @POST("auth/logout")
    Call<BookingModels.BasicResponse> logout();

    @GET("account/security/overview")
    Call<FullApiModels.SecurityOverviewResponse> getSecurityOverview();

    @GET("account/security/sessions")
    Call<FullApiModels.SessionsResponse> getSecuritySessions();

    @POST("account/security/sessions/revoke-others")
    Call<BookingModels.BasicResponse> revokeOtherSessions();

    @POST("account/security/email-change/request")
    Call<BookingModels.BasicResponse> requestEmailChange(@Body FullApiModels.EmailChangeRequest body);

    @POST("account/security/email-change/confirm")
    Call<BookingModels.BasicResponse> confirmEmailChange(@Body FullApiModels.EmailChangeConfirmRequest body);

    // --- M02: Notifications ---
    @GET("notifications/user/{userId}")
    Call<List<FullApiModels.NotificationItem>> getUserNotifications(@Path("userId") String userId);

    @POST("notifications/{id}/read")
    Call<BookingModels.BasicResponse> markNotificationRead(@Path("id") String id);

    @POST("notifications/user/{userId}/read-all")
    Call<BookingModels.BasicResponse> markAllNotificationsRead(@Path("userId") String userId);

    @DELETE("notifications/{id}")
    Call<BookingModels.BasicResponse> deleteNotification(@Path("id") String id);

    @DELETE("notifications/user/{userId}")
    Call<BookingModels.BasicResponse> clearNotifications(@Path("userId") String userId);

    // --- M03: Home, Geography & Search ---
    @GET("regions")
    Call<FullApiModels.GeographyListResponse> getRegions();

    @GET("provinces")
    Call<FullApiModels.GeographyListResponse> getProvinces();

    @GET("destinations")
    Call<FullApiModels.GeographyListResponse> getDestinations();

    @GET("tours?summary=1")
    Call<List<CatalogItem>> getTours();

    @GET("tours/{id}")
    Call<com.greensteps.mobile.data.model.TourDetail> tourDetail(@Path("id") String id);

    @GET("tours/{id}")
    Call<CatalogItem> getTourById(@Path("id") String id);

    @GET("tours/search")
    Call<List<CatalogItem>> searchTours(@Query("q") String query);

    @GET("services")
    Call<List<CatalogItem>> getServices();

    @GET("services/{id}")
    Call<CatalogItem> getServiceById(@Path("id") String id);

    @GET("services/search")
    Call<List<CatalogItem>> searchServices(@Query("q") String query);

    // --- M04: EcoScore & Reviews ---
    @GET("eco-score/criteria")
    Call<FullApiModels.EcoScoreResponse> getEcoCriteria();

    @GET("eco-score/{targetType}/{targetId}")
    Call<FullApiModels.EcoScoreResponse> getEcoScore(@Path("targetType") String targetType, @Path("targetId") String targetId);

    @GET("reviews/tour/{tourId}")
    Call<List<CustomerModels.ReviewItem>> getTourReviews(@Path("tourId") String tourId);

    @GET("reviews/service/{serviceId}")
    Call<List<CustomerModels.ReviewItem>> getServiceReviews(@Path("serviceId") String serviceId);

    @POST("reviews/tour")
    Call<BookingModels.BasicResponse> postTourReview(@Body CustomerModels.PostReviewRequest body);

    @POST("reviews/service")
    Call<BookingModels.BasicResponse> postServiceReview(@Body CustomerModels.PostReviewRequest body);

    @POST("reviews/{commentId}/like")
    Call<BookingModels.BasicResponse> likeReview(@Path("commentId") String commentId);

    @POST("reviews/{commentId}/report")
    Call<BookingModels.BasicResponse> reportReview(@Path("commentId") String commentId, @Body FullApiModels.ReportContentRequest body);

    // --- M05: Maps ---
    @GET("maps/popular-places")
    Call<FullApiModels.MapPlacesResponse> getPopularPlaces();

    @GET("maps/places/search")
    Call<FullApiModels.MapPlacesResponse> searchMapPlaces(@Query("query") String query);

    @GET("maps/places/details/{placeId}")
    Call<FullApiModels.MapPlacesResponse> getMapPlaceDetails(@Path("placeId") String placeId);

    @POST("maps/routes")
    Call<FullApiModels.RouteResponse> computeMapRoute(@Body FullApiModels.RouteRequest body);

    // --- M06: Green Transport ---
    @GET("transport/trips")
    Call<FullApiModels.TransportListResponse> getTransportTrips();

    @GET("transport/trips/{id}")
    Call<FullApiModels.TransportDetailResponse> getTransportTripDetail(@Path("id") String id);

    @GET("transport/rentals?limit=100")
    Call<FullApiModels.TransportListResponse> getTransportRentals();

    @GET("transport/rentals/{id}")
    Call<FullApiModels.TransportDetailResponse> getTransportRentalDetail(@Path("id") String id);

    @GET("transport/rentals/{id}")
    Call<FullApiModels.TransportDetailResponse> quoteTransportRental(@Path("id") String id,@Query("pickupDate") String pickupDate,@Query("returnDate") String returnDate);

    @GET("transport/emissions/compare")
    Call<Map<String, Object>> compareTransportEmissions(@Query("distanceKm") double distanceKm);

    @GET("transport/emissions/compare")
    Call<Map<String,Object>> compareRentalEmissions(@Query("rentalId") String rentalId, @Query("distanceKm") double distanceKm);

    @POST("transport/bookings")
    Call<FullApiModels.TransportBookingResult> createTransportBooking(@Body FullApiModels.TransportBookingRequest body);

    @GET("transport/bookings/me")
    Call<FullApiModels.TransportBookingsResponse> getMyTransportBookings();

    @POST("transport/bookings/{id}/cancel")
    Call<BookingModels.BasicResponse> cancelTransportBooking(@Path("id") String id);

    // --- M07: Local Food ---
    @GET("food/places")
    Call<List<FullApiModels.FoodPlaceItem>> getFoodPlaces();

    @GET("food/places/{id}")
    Call<FullApiModels.FoodPlaceItem> getFoodPlaceDetail(@Path("id") String id);

    @POST("food/places/{id}/reservations")
    Call<FullApiModels.FoodReservationResult> reserveFoodPlace(@Path("id") String id, @Body FullApiModels.FoodReservationRequest body);

    @GET("food/reservations/{id}")
    Call<FullApiModels.FoodReservationResult> getFoodReservation(@Path("id") String id,@Header("x-food-reservation-capability") String capability);
    @POST("food/reservations/{id}/cancel")
    Call<FullApiModels.FoodReservationResult> cancelFoodReservation(@Path("id") String id,@Header("x-food-reservation-capability") String capability,@Body Map<String,Object> body);
    // --- M08: Favorites ---
    @GET("favorites?limit=100")
    Call<CustomerModels.FavoritesResponse> favoritePage(@Query("page") int page);

    @PUT("favorites/{type}/{targetId}")
    Call<BookingModels.BasicResponse> saveFavorite(@Path("type") String type, @Path("targetId") String targetId, @Body Map<String, Object> body);

    @DELETE("favorites/{type}/{targetId}")
    Call<BookingModels.BasicResponse> removeFavorite(@Path("type") String type, @Path("targetId") String targetId);

    // --- M09: AI Chat & Schedule Editor ---
    @GET("support/contact")
    Call<FullApiModels.SupportContactResponse> supportContact();

    @POST("support/chat")
    Call<ItineraryModels.AiChatResponse> planChat(@Body ItineraryModels.AiChatRequest body);

    @POST("ai/chat")
    Call<ItineraryModels.AiChatResponse> chatAi(@Body ItineraryModels.AiChatRequest body);

    @GET("itineraries/user/{userId}")
    Call<List<ItineraryModels.ItineraryItem>> getUserItineraries(@Path("userId") String userId);

    @GET("itineraries/{id}")
    Call<FullApiModels.ItineraryDetailResponse> getItineraryDetail(@Path("id") String id);

    @GET("itineraries/{id}/revision")
    Call<com.google.gson.JsonObject> tripRevision(@Path("id") String id);

    @POST("itineraries")
    Call<BookingModels.BasicResponse> createItinerary(@Body CustomerModels.CreateItineraryRequest body);

    @POST("itineraries")
    Call<BookingModels.BasicResponse> saveItinerary(@Body FullApiModels.SaveItineraryRequest body);

    @DELETE("itineraries/{id}")
    Call<BookingModels.BasicResponse> deleteItinerary(@Path("id") String id);

    @POST("itineraries/{id}/clone")
    Call<BookingModels.BasicResponse> cloneItinerary(@Path("id") String id);

    @POST("itineraries/{id}/invite")
    Call<BookingModels.BasicResponse> inviteCollaborator(@Path("id") String id, @Body FullApiModels.InviteRequest body);

    @POST("itineraries/{id}/join")
    Call<BookingModels.BasicResponse> joinItinerary(@Path("id") String id);

    @POST("itineraries/{id}/join")
    Call<BookingModels.BasicResponse> joinItineraryWithToken(@Path("id") String id,@Body java.util.Map<String,String> body);

    @GET("itineraries/{id}/members")
    Call<FullApiModels.TripMemberRoster> listTripMembers(@Path("id") String id);

    @GET("itineraries/{id}/invites")
    Call<FullApiModels.TripInviteRoster> listTripInvites(@Path("id") String id);

    @GET("itineraries/{id}/history")
    Call<FullApiModels.TripHistory> tripHistory(@Path("id") String id);

    @POST("itineraries/{id}/transfer")
    Call<BookingModels.BasicResponse> transferTrip(@Path("id") String id,@Body java.util.Map<String,Object> body);

    @POST("itineraries/{id}/restore")
    Call<BookingModels.BasicResponse> restoreTrip(@Path("id") String id,@Body java.util.Map<String,Object> body);

    @PATCH("itineraries/{id}/members/{userId}")
    Call<BookingModels.BasicResponse> updateTripMemberRole(@Path("id") String id,@Path("userId") String userId,@Body java.util.Map<String,String> body);

    @DELETE("itineraries/{id}/members/{userId}")
    Call<BookingModels.BasicResponse> removeTripMember(@Path("id") String id,@Path("userId") String userId);

    @DELETE("itineraries/{id}/invites/{inviteId}")
    Call<BookingModels.BasicResponse> revokeTripInvite(@Path("id") String id,@Path("inviteId") String inviteId);

    @POST("wallet/pay")
    Call<BookingModels.BasicResponse> payItineraryWithWallet(@Body FullApiModels.PayItineraryRequest body);

    // --- M10: Promotions & Vouchers ---
    @GET("partner/promotions/public")
    Call<com.greensteps.mobile.data.model.PublicPromotion.Response> getPublicPromotions();

    @GET("vouchers/my")
    Call<CustomerModels.VouchersResponse> getMyVouchers();

    @GET("vouchers/saved")
    Call<CustomerModels.VouchersResponse> getSavedPromotions();

    @POST("vouchers/campaigns/{campaignId}/claim")
    Call<BookingModels.BasicResponse> claimPromotion(@Path("campaignId") String campaignId);

    @POST("vouchers/redeem")
    Call<BookingModels.BasicResponse> redeemVoucher(@Body FullApiModels.RedeemVoucherRequest body);

    @POST("vouchers/validate")
    Call<CustomerModels.ValidateVoucherResponse> validateVoucher(@Body CustomerModels.ValidateVoucherRequest body);

    // --- M11: Booking, SePay, Lookup, Change Request, Refund ---
    @POST("bookings/quote")
    Call<FullApiModels.QuoteResponse> quoteBooking(@Body FullApiModels.QuoteRequest body);

    @POST("auth/request-checkout-otp")
    Call<BookingModels.BasicResponse> requestCheckoutOtp(@Body FullApiModels.EmailRequest body);

    @POST("auth/verify-checkout-otp")
    Call<AuthModels.AuthResponse> verifyCheckoutOtp(@Body FullApiModels.CheckoutOtpRequest body);

    @POST("bookings")
    Call<BookingModels.CreateBookingResponse> createBooking(
            @Header("Idempotency-Key") String idempotencyKey,
            @Body BookingModels.CreateBookingRequest body
    );

    @GET("bookings")
    Call<List<BookingModels.BookingItem>> getBookings();

    @GET("bookings/{id}")
    Call<BookingModels.DetailResponse> getBookingById(@Path("id") String id);

    @GET("bookings/lookup/phone")
    Call<BookingModels.LookupResponse> lookupBookingsByPhone(@Query("phone") String phone, @Query("email") String email);

    @GET("bookings/lookup/phone")
    Call<BookingModels.LookupResponse> lookupOwnBookings(@Query("phone") String phone, @Query("email") String email, @Query("bookingId") String bookingId);

    @POST("bookings/cancel")
    Call<BookingModels.BasicResponse> cancelBooking(@Body BookingModels.CancelBookingRequest body);

    @POST("bookings/request-refund")
    Call<BookingModels.BasicResponse> requestBookingRefund(@Body FullApiModels.RefundRequestBody body);

    @GET("change-requests")
    Call<List<Map<String, Object>>> getChangeRequests();

    @POST("change-requests")
    Call<BookingModels.BasicResponse> createChangeRequest(@Body FullApiModels.ChangeRequestCreate body);

    @GET("payments/sepay/config")
    Call<FullApiModels.SepayConfigResponse> getSepayConfig();

    @POST("payments/sepay/create")
    Call<SepayModels.CreateSepayResponse> createSepayCheckout(
            @Header("x-booking-payment-capability") String capability,
            @Body SepayModels.CreateSepayRequest body
    );

    @GET("payments/sepay/status/{bookingId}")
    Call<SepayModels.SepayStatusResponse> getSepayStatus(
            @Path("bookingId") String bookingId,
            @Header("x-booking-payment-capability") String capability
    );

    @POST("bookings/guest/recovery/start")
    Call<com.greensteps.mobile.data.model.GuestOrderModels.RecoveryResponse> startGuestRecovery(@Body com.greensteps.mobile.data.model.GuestOrderModels.RecoveryStart request);
    @POST("bookings/guest/recovery/verify")
    Call<com.greensteps.mobile.data.model.GuestOrderModels.RecoveryResponse> verifyGuestRecovery(@Body com.greensteps.mobile.data.model.GuestOrderModels.RecoveryVerify request);

    @GET("bookings/guest/{id}")
    Call<com.greensteps.mobile.data.model.GuestOrderModels.Detail> getGuestOrder(
            @Path("id") String id, @Header("X-Guest-Management-Capability") String capability);
    @POST("bookings/guest/{id}/requests")
    Call<com.greensteps.mobile.data.model.GuestOrderModels.SubmitResponse> submitGuestOrderRequest(
            @Path("id") String id, @Header("X-Guest-Management-Capability") String capability,
            @Body com.greensteps.mobile.data.model.GuestOrderModels.Request request);

    // --- M12: GreenSteps Wallet v2 ---
    @GET("wallet/overview")
    Call<WalletModels.WalletOverviewResponse> getWalletOverview();

    @POST("wallet/activate")
    Call<BookingModels.BasicResponse> activateWallet();

    @POST("wallet/deposit")
    Call<BookingModels.BasicResponse> depositWallet(@Body FullApiModels.WalletActionRequest body);

    @POST("wallet/withdraw")
    Call<BookingModels.BasicResponse> withdrawWallet(@Body FullApiModels.WalletActionRequest body);

    @POST("wallet/transfer")
    Call<BookingModels.BasicResponse> transferWallet(@Body FullApiModels.WalletActionRequest body);

    @POST("wallet/points/redeem")
    Call<BookingModels.BasicResponse> redeemPoints(@Body FullApiModels.WalletActionRequest body);

    @POST("wallet/points/transfer")
    Call<BookingModels.BasicResponse> transferPoints(@Body FullApiModels.WalletActionRequest body);

    @POST("wallet/methods")
    Call<BookingModels.BasicResponse> addWalletMethod(@Body FullApiModels.WalletActionRequest body);

    @GET("wallet/transactions")
    Call<CustomerModels.WalletTransactionsResponse> getWalletTransactions();

    @GET("wallet/transaction-status/{txId}")
    Call<Map<String, Object>> getWalletTransactionStatus(@Path("txId") String txId);

    // --- M13: Community Full ---
    @POST("upload-base64")
    Call<FullApiModels.UploadBase64Response> uploadBase64(@Body FullApiModels.UploadBase64Request body);

    @GET("community/posts")
    Call<List<CustomerModels.CommunityPost>> getCommunityPosts();

    @GET("community/posts/{id}")
    Call<CustomerModels.CommunityPost> getCommunityPostById(@Path("id") String id);

    @GET("community/posts/saved")
    Call<List<CustomerModels.CommunityPost>> getSavedCommunityPosts();

    @POST("community/posts")
    Call<BookingModels.BasicResponse> createCommunityPost(@Body CustomerModels.CreatePostRequest body);

    @PUT("community/posts/{id}")
    Call<BookingModels.BasicResponse> updateCommunityPost(@Path("id") String id, @Body CustomerModels.UpdateCommunityPostRequest body);

    @DELETE("community/posts/{id}")
    Call<BookingModels.BasicResponse> deleteCommunityPost(@Path("id") String id);

    @POST("community/posts/{id}/like")
    Call<BookingModels.BasicResponse> likeCommunityPost(@Path("id") String id);

    @POST("community/posts/{id}/unlike")
    Call<BookingModels.BasicResponse> unlikeCommunityPost(@Path("id") String id);

    @POST("community/posts/{id}/save")
    Call<BookingModels.BasicResponse> saveCommunityPost(@Path("id") String id);

    @POST("community/posts/{id}/share")
    Call<BookingModels.BasicResponse> shareCommunityPost(@Path("id") String id);

    @GET("community/posts/{id}/comments")
    Call<List<FullApiModels.CommentItem>> getPostComments(@Path("id") String id);

    @POST("community/posts/{id}/comments")
    Call<BookingModels.BasicResponse> addPostComment(@Path("id") String id, @Body FullApiModels.AddCommentRequest body);

    @POST("community/comments/{commentId}/helpful")
    Call<BookingModels.BasicResponse> markCommentHelpful(@Path("commentId") String commentId);

    @GET("community/standards")
    Call<List<FullApiModels.StandardItem>> getCommunityStandards();

    @POST("community/reports")
    Call<BookingModels.BasicResponse> reportCommunityContent(@Body FullApiModels.ReportContentRequest body);

    @GET("community/challenge/current")
    Call<FullApiModels.ChallengeResponse> getCurrentChallenge();

    @GET("community/leaderboard")
    Call<List<Map<String, Object>>> getCommunityLeaderboard();

    @GET("community/hashtags/trending")
    Call<List<Map<String, Object>>> getTrendingHashtags();
    // Explicit group tools: separate from guest/private device records.
    @GET("itineraries/{id}/group/{kind}")
    Call<com.google.gson.JsonObject> groupList(@Path("id") String id,@Path("kind") String kind);
    @GET("itineraries/{id}/group/{kind}/{recordId}")
    Call<com.google.gson.JsonObject> groupDetail(@Path("id") String id,@Path("kind") String kind,@Path("recordId") String recordId);
    @POST("itineraries/{id}/group/{kind}/ops")
    Call<com.google.gson.JsonObject> groupOp(@Path("id") String id,@Path("kind") String kind,@Body com.google.gson.JsonObject body);
    @GET("partner/mobile/orders")
    Call<com.greensteps.mobile.data.model.ProviderModels.OrdersResponse> providerMobileOrders(@Query("page") int page,@Query("limit") int limit,@Query("fromDate") String fromDate,@Query("toDate") String toDate,@Query("type") String type);
    @POST("partner/mobile/orders/{id}/accept")
    Call<com.greensteps.mobile.data.model.ProviderModels.ActionResponse> providerAccept(@Path("id") String id);
    @POST("partner/mobile/orders/{id}/checkin")
    Call<com.greensteps.mobile.data.model.ProviderModels.ActionResponse> providerCheckIn(@Path("id") String id,@Body com.greensteps.mobile.data.model.ProviderModels.CheckInRequest request);
    @POST("partner/mobile/orders/{id}/complete")
    Call<com.greensteps.mobile.data.model.ProviderModels.ActionResponse> providerComplete(@Path("id") String id);
}
