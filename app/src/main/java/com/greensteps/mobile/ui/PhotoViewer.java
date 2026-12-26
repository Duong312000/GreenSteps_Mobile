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
        attach(source, java.util.Collections.singletonList(url), 0);
    }

    static void attach(ImageView source, java.util.List<String> photos, int start) {
        if (start < 0 || start >= photos.size()) return;
        source.setContentDescription(photos.size() == 1 ? "Mở ảnh toàn màn hình" :
                source.getContext().getString(com.greensteps.mobile.R.string.photo_number,start+1,photos.size()));
        source.setOnClickListener(v -> show(v.getContext(),photos,start));
    }

    private static void show(Context context, java.util.List<String> photos, int start) {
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
        android.widget.LinearLayout controls = new android.widget.LinearLayout(context);
        controls.setGravity(android.view.Gravity.CENTER);
        controls.setBackgroundColor(0x99000000);
        Button prev = new Button(context), next = new Button(context);
        prev.setText("Trước");
        next.setText("Sau");
        android.widget.TextView count = new android.widget.TextView(context);
        prev.setId(com.greensteps.mobile.R.id.albumPrev);
        next.setId(com.greensteps.mobile.R.id.albumNext);
        count.setId(com.greensteps.mobile.R.id.albumCount);
        count.setTextColor(Color.WHITE);
        count.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        count.setPadding(28,0,28,0);
        controls.addView(prev);
        controls.addView(count);
        controls.addView(next);
        if (photos.size() > 1) root.addView(controls,new FrameLayout.LayoutParams(-1,-2,android.view.Gravity.BOTTOM));
        class Pager {
            int index = start;
            boolean go(int to) {
                if (to < 0 || to >= photos.size()) return false;
                index = to;
                prev.setEnabled(to > 0);
                next.setEnabled(to < photos.size()-1);
                count.setText((to+1) + " / " + photos.size());
                zoom(photo,1,0,0);
                Glide.with(context).load(photos.get(to)).error(com.greensteps.mobile.R.drawable.bg_image_placeholder)
                        .transition(Motion.photoFade()).into(photo);
                return true;
            }
        }
        Pager pager = new Pager();
        prev.setOnClickListener(v -> pager.go(pager.index-1));
        next.setOnClickListener(v -> pager.go(pager.index+1));
        pager.go(start);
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
        AlbumSwipe swipe = new AlbumSwipe(context.getResources().getDisplayMetrics().density);
        root.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) swipe.start(event.getX(), event.getY());
            scale.onTouchEvent(event);
            drag.onTouchEvent(event);
            if (action == MotionEvent.ACTION_CANCEL || event.getPointerCount() != 1
                    || scale.isInProgress() || photo.getScaleX() > 1f) swipe.cancel();
            if (action == MotionEvent.ACTION_UP) {
                int step = swipe.finish(event.getX(), event.getY());
                if (step != 0) pager.go(pager.index + step);
                else v.performClick();
            }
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
