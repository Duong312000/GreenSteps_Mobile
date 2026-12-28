package com.greensteps.mobile;

import android.app.Application;
import androidx.appcompat.app.AppCompatDelegate;

public class GreenStepsApplication extends Application {
    private static final String KEY = "theme";

    @Override public void onCreate() {
        super.onCreate();
        if(BuildConfig.LOCAL_DIAGNOSTICS)com.greensteps.mobile.util.LocalDiagnostics.install(this);
        AppCompatDelegate.setDefaultNightMode(themeMode());
        registerActivityLifecycleCallbacks(new com.greensteps.mobile.ui.CinematicEffects());
        registerActivityLifecycleCallbacks(new com.greensteps.mobile.ui.EnvironmentStyler());
        // Re-arm device reminders after app restart without blocking the first frame.
        new Thread(() -> com.greensteps.mobile.util.TripReminders.restore(this),"gs-reminder-restore").start();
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
