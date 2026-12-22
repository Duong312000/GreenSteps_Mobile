package com.greensteps.mobile.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Button;
import com.bumptech.glide.Glide;

final class PhotoViewer {
    private PhotoViewer() {}

    static void attach(ImageView source, String url) {
        if (url == null || url.trim().isEmpty()) return;
        source.setContentDescription("Mở ảnh toàn màn hình");
        source.setOnClickListener(view -> show(view.getContext(), url));
    }

    private static void show(Context context, String url) {
        Dialog dialog = new Dialog(context, android.R.style.Theme_Material_NoActionBar);
        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(Color.BLACK);
        ImageView photo = new ImageView(context);
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(photo, new FrameLayout.LayoutParams(-1, -1));
        Button close = new Button(context);
        close.setText("Đóng");
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(close, new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP | android.view.Gravity.END));
        dialog.setContentView(root);
        dialog.show();
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(root);
        Glide.with(context).load(url).into(photo);
        dialog.setOnDismissListener(d -> Glide.with(photo.getContext().getApplicationContext()).clear(photo));
        ScaleGestureDetector scale = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                zoom(photo, photo.getScaleX() * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        GestureDetector drag = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onDoubleTap(MotionEvent e) {
                zoom(photo, photo.getScaleX() > 1 ? 1 : 2.5f, e.getX(), e.getY());
                return true;
            }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (!scale.isInProgress()) move(photo, photo.getTranslationX() - dx, photo.getTranslationY() - dy);
                return true;
            }
        });
        root.setOnTouchListener((v, event) -> {
            scale.onTouchEvent(event);
            drag.onTouchEvent(event);
            if (event.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
            return true;
        });
    }

    private static void zoom(ImageView v, float target, float x, float y) {
        float value = Math.max(1, Math.min(4, target));
        float ratio = value / v.getScaleX();
        v.setScaleX(value);
        v.setScaleY(value);
        move(v, v.getTranslationX() * ratio + (x - v.getWidth() / 2f) * (1 - ratio),
                v.getTranslationY() * ratio + (y - v.getHeight() / 2f) * (1 - ratio));
    }

    private static void move(ImageView v, float x, float y) {
        if (v.getDrawable() == null) return;
        android.graphics.RectF bounds = new android.graphics.RectF(v.getDrawable().getBounds());
        v.getImageMatrix().mapRect(bounds);
        float dx = Math.max(0, (bounds.width() * v.getScaleX() - v.getWidth()) / 2);
        float dy = Math.max(0, (bounds.height() * v.getScaleY() - v.getHeight()) / 2);
        v.setTranslationX(Math.max(-dx, Math.min(dx, x)));
        v.setTranslationY(Math.max(-dy, Math.min(dy, y)));
    }
}
