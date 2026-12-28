package com.greensteps.mobile.ui;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.greensteps.mobile.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A quiet, immersive photo album. Photos move with the finger instead of switching abruptly. */
final class PhotoViewer {
    private PhotoViewer() {}

    static void attach(ImageView source, String url) {
        if (url == null || url.trim().isEmpty()) return;
        attach(source, Collections.singletonList(url), 0);
    }

    static void attach(ImageView source, List<String> photos, int start) {
        if (photos == null || start < 0 || start >= photos.size()) return;
        final List<String> album = new ArrayList<>();
        int selected = 0;
        for (int i = 0; i < photos.size(); i++) {
            String url = photos.get(i);
            if (url == null || url.trim().isEmpty()) continue;
            if (i == start) selected = album.size();
            album.add(url);
        }
        if (album.isEmpty()) return;
        final int first = Math.min(selected, album.size()-1);
        source.setContentDescription(album.size() == 1 ? "Mở ảnh toàn màn hình" :
                source.getContext().getString(R.string.photo_number, first+1, album.size()));
        source.setOnClickListener(v -> new Gallery(v.getContext(), album, first).show());
    }

    private static final class Gallery {
        private static final int INK = 0xff111516;
        final Context context;
        final List<String> photos;
        final Dialog dialog;
        final FrameLayout stage;
        final LinearLayout root;
        final TextView count;
        final ImageButton prev, next;
        final LinearLayout thumbnails;
        final HorizontalScrollView strip;
        ImageView left, center, right;
        int index;
        float offset, startX, startY;
        boolean paging, animating, zoomGesture;
        int touchSlop;
        final AlbumSwipe swipe;
        ValueAnimator slide;

        Gallery(Context context, List<String> photos, int start) {
            this.context = context;
            this.photos = photos;
            this.index = start;
            swipe = new AlbumSwipe(context.getResources().getDisplayMetrics().density);
            touchSlop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
            dialog = new Dialog(context, android.R.style.Theme_Material_NoActionBar);
            root = new LinearLayout(context);
            root.setBackgroundColor(INK);
            root.setOrientation(LinearLayout.VERTICAL);

            LinearLayout top = new LinearLayout(context);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.setPadding(dp(16), 0, dp(12), 0);
            TextView title = new TextView(context);
            title.setText("Bộ sưu tập");
            title.setTextColor(Color.WHITE);
            title.setTextSize(19);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            top.addView(title, new LinearLayout.LayoutParams(0, dp(56), 1));
            title.setGravity(Gravity.CENTER_VERTICAL);
            ImageButton close = button(R.drawable.ic_arrow_back, "Đóng bộ sưu tập");
            close.setOnClickListener(v -> dialog.dismiss());
            top.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
            root.addView(top, new LinearLayout.LayoutParams(-1, dp(60)));

            stage = new FrameLayout(context);
            stage.setClipChildren(true);
            root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
            left = image(); center = image(); right = image();
            for (ImageView view : new ImageView[]{left, right, center})
                stage.addView(view, new FrameLayout.LayoutParams(-1, -1));

            LinearLayout bar = new LinearLayout(context);
            bar.setGravity(Gravity.CENTER);
            prev = button(R.drawable.ic_chevron_right, "Ảnh trước");
            prev.setRotation(180);
            next = button(R.drawable.ic_chevron_right, "Ảnh tiếp theo");
            prev.setId(R.id.albumPrev);
            next.setId(R.id.albumNext);
            count = new TextView(context);
            count.setId(R.id.albumCount);
            count.setTextColor(Color.WHITE);
            count.setTextSize(15);
            count.setGravity(Gravity.CENTER);
            count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            bar.addView(prev, new LinearLayout.LayoutParams(dp(48), dp(48)));
            bar.addView(count, new LinearLayout.LayoutParams(dp(108), dp(48)));
            bar.addView(next, new LinearLayout.LayoutParams(dp(48), dp(48)));
            root.addView(bar, new LinearLayout.LayoutParams(-1, dp(48)));

            strip = new HorizontalScrollView(context);
            strip.setHorizontalScrollBarEnabled(false);
            strip.setClipToPadding(false);
            strip.setPadding(dp(16), dp(4), dp(16), dp(12));
            thumbnails = new LinearLayout(context);
            thumbnails.setGravity(Gravity.CENTER_VERTICAL);
            strip.addView(thumbnails);
            if (photos.size() > 1) root.addView(strip, new LinearLayout.LayoutParams(-1, dp(78)));
            else { prev.setVisibility(View.INVISIBLE); next.setVisibility(View.INVISIBLE); }

            if (photos.size() > 1) for (int i = 0; i < photos.size(); i++) {
                final int selected = i;
                ImageView tile = image();
                tile.setScaleType(ImageView.ScaleType.CENTER_CROP);
                tile.setContentDescription(context.getString(R.string.photo_number, i+1, photos.size()));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(62), dp(62));
                lp.setMarginEnd(dp(8));
                thumbnails.addView(tile, lp);
                Glide.with(tile).load(photos.get(i)).centerCrop().override(dp(124))
                        .placeholder(R.drawable.bg_image_placeholder).error(R.drawable.bg_image_placeholder).into(tile);
                tile.setOnClickListener(v -> jump(selected));
            }

            prev.setOnClickListener(v -> change(-1));
            next.setOnClickListener(v -> change(1));
            installGestures();
            stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
                if (r-l != or-ol) position(0);
            });
            dialog.setContentView(root);
            dialog.setOnDismissListener(d -> {
                if (slide != null) { slide.removeAllListeners(); slide.cancel(); }
                for (ImageView view : new ImageView[]{left,center,right})
                    Glide.with(context.getApplicationContext()).clear(view);
                for (int i=0;i<thumbnails.getChildCount();i++)
                    Glide.with(context.getApplicationContext()).clear(thumbnails.getChildAt(i));
            });
        }

        void show() {
            dialog.show();
            Window window = dialog.getWindow();
            if (window != null) {
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window,false);
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                window.setStatusBarColor(INK);
                window.setNavigationBarColor(INK);
                window.getDecorView().setSystemUiVisibility(0);
            }
            com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(root);
            fill();
        }

        ImageView image() {
            ImageView result = new ImageView(context);
            result.setScaleType(ImageView.ScaleType.FIT_CENTER);
            return result;
        }

        ImageButton button(int icon, String description) {
            ImageButton result = new ImageButton(context);
            result.setImageResource(icon);
            result.setColorFilter(Color.WHITE);
            android.content.res.TypedArray a = context.obtainStyledAttributes(new int[]{android.R.attr.selectableItemBackgroundBorderless});
            result.setBackgroundResource(a.getResourceId(0, 0));
            a.recycle();
            result.setContentDescription(description);
            return result;
        }

        int dp(int n) { return Math.round(n * context.getResources().getDisplayMetrics().density); }

        void load(ImageView view, int photoIndex) {
            view.setScaleX(1); view.setScaleY(1); view.setTranslationY(0);
            if (photoIndex < 0 || photoIndex >= photos.size()) {
                Glide.with(view).clear(view);
                view.setImageDrawable(null);
                view.setVisibility(View.INVISIBLE);
                return;
            }
            view.setVisibility(View.VISIBLE);
            Glide.with(view).load(photos.get(photoIndex)).fitCenter()
                    .placeholder(R.drawable.bg_image_placeholder).error(R.drawable.bg_image_placeholder).into(view);
        }

        void fill() {
            load(left,index-1); load(center,index); load(right,index+1);
            position(0);
            refreshChrome();
        }

        void refreshChrome() {
            prev.setEnabled(index > 0);
            next.setEnabled(index < photos.size()-1);
            prev.setAlpha(prev.isEnabled() ? 1f : .25f);
            next.setAlpha(next.isEnabled() ? 1f : .25f);
            count.setText((index+1) + " / " + photos.size());
            left.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            right.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            center.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            center.setContentDescription(context.getString(R.string.photo_number,index+1,photos.size()));
            for (int i=0;i<thumbnails.getChildCount();i++) {
                View thumb = thumbnails.getChildAt(i);
                thumb.setSelected(i == index);
                // Opacity and a simple outline leave the photograph itself untouched.
                thumb.setAlpha(i == index ? 1 : .50f);
                GradientDrawable border = new GradientDrawable();
                border.setColor(Color.TRANSPARENT);
                border.setStroke(dp(2), i == index ? 0xfff1f5f1 : Color.TRANSPARENT);
                thumb.setForeground(border);
            }
            if (photos.size() > 1) strip.post(() -> {
                View tile = thumbnails.getChildAt(index);
                if (tile != null) {
                    int x = tile.getLeft() - (strip.getWidth() - tile.getWidth())/2;
                    if (Motion.enabled()) strip.smoothScrollTo(Math.max(0,x),0);
                    else strip.scrollTo(Math.max(0,x),0);
                }
            });
        }

        void position(float x) {
            offset = x;
            int width = stage.getWidth();
            center.setTranslationX(x);
            left.setTranslationX(x-width);
            right.setTranslationX(x+width);
        }

        void animate(float target, Runnable finished) {
            if (!Motion.enabled() || stage.getWidth() == 0) { position(target); finished.run(); return; }
            animating = true;
            slide = ValueAnimator.ofFloat(offset,target);
            slide.setDuration(205);
            slide.setInterpolator(new DecelerateInterpolator(1.5f));
            slide.addUpdateListener(a -> position((Float)a.getAnimatedValue()));
            slide.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    animating = false;
                    finished.run();
                }
            });
            slide.start();
        }

        void change(int direction) {
            if (animating) return;
            if (index+direction < 0 || index+direction >= photos.size() || direction == 0) {
                animate(0, () -> {});
                return;
            }
            zoom(center,1,0,0);
            position(offset);
            animate(-direction * stage.getWidth(), () -> {
                ImageView old;
                if (direction > 0) {
                    old = left; left = center; center = right; right = old;
                    index++;
                    load(right,index+1);
                } else {
                    old = right; right = center; center = left; left = old;
                    index--;
                    load(left,index-1);
                }
                center.bringToFront();
                position(0);
                refreshChrome();
            });
        }

        void jump(int to) {
            if (animating || to == index) return;
            if (Math.abs(index-to)==1) { change(to-index); return; }
            index = to;
            fill();
        }

        void installGestures() {
            ScaleGestureDetector scale = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector detector) {
                    zoom(center, center.getScaleX() * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                    return true;
                }
            });
            GestureDetector drag = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(MotionEvent e) { return true; }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (paging) return false;
                    swipe.cancel();
                    zoom(center, center.getScaleX() > 1 ? 1 : 2.5f, e.getX(), e.getY());
                    return true;
                }
                @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                    if (!paging && !scale.isInProgress() && center.getScaleX() > 1)
                        move(center, center.getTranslationX() - dx, center.getTranslationY() - dy);
                    return true;
                }
            });
            stage.setOnTouchListener((v,event) -> {
                int action = event.getActionMasked();
                if (animating) return true;
                if (action == MotionEvent.ACTION_DOWN) {
                    startX = event.getX(); startY = event.getY();
                    paging = false; zoomGesture = center.getScaleX() > 1.001f;
                    swipe.start(startX,startY);
                    if (zoomGesture) swipe.cancel();
                }
                if (action == MotionEvent.ACTION_POINTER_DOWN || event.getPointerCount() > 1) {
                    swipe.cancel();
                    if (paging) position(0);
                    paging = false; zoomGesture = true;
                }
                scale.onTouchEvent(event);
                drag.onTouchEvent(event);
                if (center.getScaleX() > 1.001f || scale.isInProgress()) {
                    swipe.cancel(); zoomGesture = true;
                }
                if (action == MotionEvent.ACTION_MOVE && !zoomGesture) {
                    float x = event.getX()-startX, y = event.getY()-startY;
                    if (!paging && Math.abs(x) > touchSlop && Math.abs(x) > Math.abs(y)*1.2f) paging = true;
                    if (paging) {
                        float width = stage.getWidth();
                        x = Math.max(-width, Math.min(width, x));
                        if ((index == 0 && x > 0) || (index == photos.size()-1 && x < 0)) x *= .20f;
                        if (Motion.enabled()) position(x);
                    }
                }
                if (action == MotionEvent.ACTION_UP) {
                    int step = paging && !zoomGesture ? swipe.finish(event.getX(),event.getY()) : 0;
                    if (step != 0) change(step);
                    else if (paging) animate(0, () -> {});
                    else v.performClick();
                    swipe.cancel();
                    paging = false;
                } else if (action == MotionEvent.ACTION_CANCEL) {
                    swipe.cancel();
                    if (paging) animate(0, () -> {});
                    paging = false;
                }
                return true;
            });
        }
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
