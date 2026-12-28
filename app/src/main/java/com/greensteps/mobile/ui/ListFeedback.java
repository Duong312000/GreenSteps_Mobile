package com.greensteps.mobile.ui;

import android.view.View;
import android.widget.TextView;
import com.greensteps.mobile.R;

final class ListFeedback {
    private ListFeedback() {}

    static void loading(TextView label, View progress) {
        label.animate().cancel();
        label.setAlpha(1f);
        label.setTranslationY(0f);
        label.setOnClickListener(null);
        label.setClickable(false);
        label.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
    }

    static void retry(TextView label, View progress, String subject, Runnable reload) {
        progress.setVisibility(View.GONE);
        label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        label.setText(label.getResources().getString(R.string.list_issue, subject));
        label.setVisibility(View.VISIBLE);
        if (Motion.ambientAllowed(label)) Motion.rise(label);
        label.setOnClickListener(v -> reload.run());
    }
}
