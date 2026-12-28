package com.greensteps.mobile.config;

import com.greensteps.mobile.BuildConfig;

public final class AppConfig {
    public static final String BASE_URL = BuildConfig.API_ORIGIN;
    public static final boolean STAGING = BuildConfig.STAGING;
    public static final boolean STAGING_CONFIGURED = BuildConfig.STAGING_CONFIGURED;
    public static final boolean STAGING_ALLOW_WRITES = BuildConfig.STAGING_ALLOW_WRITES;
    public static final String API_BASE_URL = BASE_URL + "api/";
    public static final int SEPAY_POLL_INTERVAL_MS = 4000;
    public static final int NETWORK_TIMEOUT_SECONDS = 25;

    private AppConfig() {}

    public static String resolveImageUrl(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return "";
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        if (trimmed.startsWith("/")) {
            return BASE_URL + trimmed.substring(1);
        }
        return BASE_URL + trimmed;
    }
}
