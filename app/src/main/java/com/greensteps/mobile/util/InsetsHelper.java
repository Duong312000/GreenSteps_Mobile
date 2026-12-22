package com.greensteps.mobile.util;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Helper chuẩn hóa xử lý tràn viền (Edge-to-Edge WindowInsets) cho Xiaomi HyperOS / Samsung OneUI / Android 7-15.
 * Bảo đảm status bar (tai thỏ/nốt ruồi) và gesture bar không bao giờ đè lên toolbar hay nút bấm dưới cùng.
 */
public final class InsetsHelper {

    private InsetsHelper() {}

    public static void applyTopAndBottomInsets(@NonNull View rootView) {
        final int initLeft = rootView.getPaddingLeft();
        final int initTop = rootView.getPaddingTop();
        final int initRight = rootView.getPaddingRight();
        final int initBottom = rootView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(
                    initLeft + sys.left,
                    initTop + sys.top,
                    initRight + sys.right,
                    initBottom + sys.bottom
            );
            return insets;
        });
        ViewCompat.requestApplyInsets(rootView);
    }

    public static void applyTopInset(@NonNull View topView) {
        final int initLeft = topView.getPaddingLeft();
        final int initTop = topView.getPaddingTop();
        final int initRight = topView.getPaddingRight();
        final int initBottom = topView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(topView, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(
                    initLeft + sys.left,
                    initTop + sys.top,
                    initRight + sys.right,
                    initBottom
            );
            return insets;
        });
        ViewCompat.requestApplyInsets(topView);
    }

    public static void applyBottomInset(@NonNull View bottomView) {
        final int initLeft = bottomView.getPaddingLeft();
        final int initTop = bottomView.getPaddingTop();
        final int initRight = bottomView.getPaddingRight();
        final int initBottom = bottomView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(bottomView, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(
                    initLeft + sys.left,
                    initTop,
                    initRight + sys.right,
                    initBottom + sys.bottom
            );
            return insets;
        });
        ViewCompat.requestApplyInsets(bottomView);
    }

    public static void applyTopMarginInset(@NonNull View floatingView) {
        ViewGroup.LayoutParams lp = floatingView.getLayoutParams();
        if (!(lp instanceof ViewGroup.MarginLayoutParams)) return;
        final int initTopMargin = ((ViewGroup.MarginLayoutParams) lp).topMargin;

        ViewCompat.setOnApplyWindowInsetsListener(floatingView, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            params.topMargin = initTopMargin + sys.top;
            v.setLayoutParams(params);
            return insets;
        });
        ViewCompat.requestApplyInsets(floatingView);
    }
}
