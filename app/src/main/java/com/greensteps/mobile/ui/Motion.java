package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.view.View;
import android.widget.ImageView;
import com.greensteps.mobile.data.model.CatalogItem;

final class Motion {
    private Motion() {}

    static boolean enabled() {
        return android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    static boolean ambientAllowed(View v) {
        android.content.Context c = v.getContext();
        android.os.PowerManager power = c.getSystemService(android.os.PowerManager.class);
        android.view.accessibility.AccessibilityManager access = c.getSystemService(android.view.accessibility.AccessibilityManager.class);
        return enabled() && (power == null || !power.isPowerSaveMode())
                && (access == null || !access.isTouchExplorationEnabled())
                && c.getSharedPreferences("display", android.content.Context.MODE_PRIVATE).getBoolean("ambient", true);
    }

    static void openDetail(Activity host, CatalogItem item, ImageView photo) {
        Intent intent = new Intent(host, ServiceDetailActivity.class).putExtra("item", item);
        if (!enabled() || !photo.isLaidOut() || photo.getDrawable() == null || item.id == null) {
            host.startActivity(intent);
            return;
        }
        String name = photo.getTransitionName();
        intent.putExtra("sharedPhoto", name);
        host.startActivity(intent, ActivityOptions.makeSceneTransitionAnimation(host, photo, name).toBundle());
    }

    static com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions photoFade() {
        com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions fade =
                new com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions();
        return enabled() ? fade.crossFade(190) : fade.dontTransition();
    }

    static void rise(View view) {
        if (!enabled() || !view.isShown()) return;
        view.animate().cancel();
        view.setAlpha(.28f);
        view.setTranslationY(12 * view.getResources().getDisplayMetrics().density);
        view.animate().alpha(1f).translationY(0f).setDuration(245)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }

    static void acknowledge(View view) {
        if (!view.isShown()) return;
        view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        if (!enabled()) return;
        view.animate().cancel();
        view.setScaleX(.80f);
        view.setScaleY(.80f);
        view.animate().scaleX(1f).scaleY(1f).setDuration(230)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.7f)).start();
    }
}
