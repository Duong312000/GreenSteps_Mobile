package com.greensteps.mobile.data.local;

import android.content.Context;
import android.content.SharedPreferences;

public class SessionManager {
    private static final String PREF_NAME = "greensteps_session";
    private static final String KEY_TOKEN = "jwt_token";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_USER_EMAIL = "user_email";
    private static final String KEY_ROLE = "server_role";
    private static final String KEY_WIDGET_EPOCH = "widget_guest_epoch";
    private static final String KEY_PENDING_BOOKING_ID = "pending_booking_id";
    private static final String KEY_PENDING_CAPABILITY = "pending_sepay_capability";

    private final SharedPreferences prefs;
    private final Context appContext;

    public SessionManager(Context context) {
        this.appContext=context.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(String token, String userId, String fullName, String email) {
        if(isLoggedIn()&&!java.util.Objects.equals(getUserId(),userId))com.greensteps.mobile.util.TripReminders.cancelAccountChecklists(appContext,getUserId());
        if(!java.util.Objects.equals(getUserId(),userId)||!java.util.Objects.equals(getToken(),token))prefs.edit().remove(KEY_ROLE).apply();
        prefs.edit()
                .putString(KEY_TOKEN, token)
                .putString(KEY_USER_ID, userId)
                .putString(KEY_USER_NAME, fullName)
                .putString(KEY_USER_EMAIL, email)
                .putString(KEY_WIDGET_EPOCH,java.util.UUID.randomUUID().toString())
                .apply();
        com.greensteps.mobile.widget.TripWidgetProvider.sessionChanged(appContext);
        try{TripBudgetAlerts.sessionChanged(appContext);}catch(RuntimeException ignored){}
    }

    public String widgetGuestEpoch(){return prefs.getString(KEY_WIDGET_EPOCH,"initial");}

    /** Routing hint only, never authorization. Verify server profile on entering partner workspace. */
    public String getRole(){return prefs.getString(KEY_ROLE,"");}
    public void setRole(String role){prefs.edit().putString(KEY_ROLE,role==null?"":role).apply();}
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
        if(isLoggedIn())com.greensteps.mobile.util.TripReminders.cancelAccountChecklists(appContext,getUserId());
        prefs.edit().clear().putString(KEY_WIDGET_EPOCH,java.util.UUID.randomUUID().toString()).apply();
        com.greensteps.mobile.widget.TripWidgetProvider.sessionChanged(appContext);
        try{TripBudgetAlerts.sessionChanged(appContext);}catch(RuntimeException ignored){}
    }
}
