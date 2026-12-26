package com.greensteps.mobile.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.imageview.ShapeableImageView;
import com.greensteps.mobile.R;

/**
 * Tạo marker pin tùy biến (đánh số thứ tự chặng hoặc ảnh địa điểm) cho OSMDroid MapView.
 */
public final class MapMarkerHelper {

    private MapMarkerHelper() {}

    public static Drawable createNumberedPin(Context ctx, int index, String label) {
        View view = LayoutInflater.from(ctx).inflate(R.layout.view_map_marker, null, false);
        ShapeableImageView iv = view.findViewById(R.id.ivMarkerPhoto);
        TextView tvIdx = view.findViewById(R.id.tvMarkerIndex);
        TextView tvLabel = view.findViewById(R.id.tvMarkerLabel);

        if (label == null) tvLabel.setVisibility(View.GONE);
        iv.setVisibility(View.GONE);
        tvIdx.setVisibility(View.VISIBLE);
        tvIdx.setText(String.valueOf(index));
        tvLabel.setText(FormatUtils.safeText(label, "Điểm #" + index));

        return viewToDrawable(ctx, view);
    }

    public static Drawable createGroupPin(Context ctx, int count) {
        View view = LayoutInflater.from(ctx).inflate(R.layout.view_map_marker, null, false);
        TextView number = view.findViewById(R.id.tvMarkerIndex);
        number.setText("×" + count);
        number.setVisibility(View.VISIBLE);
        view.findViewById(R.id.ivMarkerPhoto).setVisibility(View.GONE);
        view.findViewById(R.id.tvMarkerLabel).setVisibility(View.GONE);
        return viewToDrawable(ctx, view);
    }

    public static Drawable createPhotoPin(Context ctx, Bitmap photo, String label, int fallbackIndex) {
        View view = LayoutInflater.from(ctx).inflate(R.layout.view_map_marker, null, false);
        ShapeableImageView iv = view.findViewById(R.id.ivMarkerPhoto);
        TextView tvIdx = view.findViewById(R.id.tvMarkerIndex);
        TextView tvLabel = view.findViewById(R.id.tvMarkerLabel);

        if (photo != null) {
            iv.setVisibility(View.VISIBLE);
            iv.setImageBitmap(photo);
            tvIdx.setVisibility(View.GONE);
        } else {
            iv.setVisibility(View.GONE);
            tvIdx.setVisibility(View.VISIBLE);
            tvIdx.setText(String.valueOf(fallbackIndex));
        }
        tvLabel.setText(FormatUtils.safeText(label, "Điểm #" + fallbackIndex));

        return viewToDrawable(ctx, view);
    }

    private static Drawable viewToDrawable(Context ctx, View view) {
        int spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        view.measure(spec, spec);
        int w = Math.max(1, view.getMeasuredWidth());
        int h = Math.max(1, view.getMeasuredHeight());
        view.layout(0, 0, w, h);

        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        view.draw(canvas);
        return new BitmapDrawable(ctx.getResources(), bmp);
    }
}
