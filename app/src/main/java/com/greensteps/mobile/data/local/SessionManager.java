package com.greensteps.mobile.data.local;

import android.content.Context;
import android.content.SharedPreferences;

public class SessionManager {
    private static final String PREF_NAME = "greensteps_session";
    private static final String KEY_TOKEN = "jwt_token";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_USER_EMAIL = "user_email";
    private static final String KEY_PENDING_BOOKING_ID = "pending_booking_id";
    private static final String KEY_PENDING_CAPABILITY = "pending_sepay_capability";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(String token, String userId, String fullName, String email) {
        prefs.edit()
                .putString(KEY_TOKEN, token)
                .putString(KEY_USER_ID, userId)
                .putString(KEY_USER_NAME, fullName)
                .putString(KEY_USER_EMAIL, email)
                .apply();
    }

    public boolean isLoggedIn() {
        String token = getToken();
        return token != null && !token.trim().isEmpty();
    }

    public String getToken() {
        return prefs.getString(KEY_TOKEN, null);
    }

    public String getUserId() {
        return prefs.getString(KEY_USER_ID, "");
    }

    public String getUserName() {
        return prefs.getString(KEY_USER_NAME, "Khách hàng");
    }

    public String getUserEmail() {
        return prefs.getString(KEY_USER_EMAIL, "");
    }

    public void savePendingPayment(String bookingId, String capability) {
        prefs.edit()
                .putString(KEY_PENDING_BOOKING_ID, bookingId)
                .putString(KEY_PENDING_CAPABILITY, capability)
                .apply();
    }

    public String getPendingBookingId() {
        return prefs.getString(KEY_PENDING_BOOKING_ID, null);
    }

    public String getPendingCapability() {
        return prefs.getString(KEY_PENDING_CAPABILITY, null);
    }

    public void clearPendingPayment() {
        prefs.edit()
                .remove(KEY_PENDING_BOOKING_ID)
                .remove(KEY_PENDING_CAPABILITY)
                .apply();
    }

    public void clearSession() {
        prefs.edit().clear().apply();
    }
}
