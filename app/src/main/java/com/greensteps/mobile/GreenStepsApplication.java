package com.greensteps.mobile;

import android.app.Application;
import androidx.appcompat.app.AppCompatDelegate;

public class GreenStepsApplication extends Application {
    private static final String KEY = "theme";

    @Override public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setDefaultNightMode(themeMode());
    }

    public int themeMode() {
        return getSharedPreferences("appearance", MODE_PRIVATE)
                .getInt(KEY, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    public void setThemeMode(int mode) {
        getSharedPreferences("appearance", MODE_PRIVATE).edit().putInt(KEY, mode).apply();
        AppCompatDelegate.setDefaultNightMode(mode);
    }
}
