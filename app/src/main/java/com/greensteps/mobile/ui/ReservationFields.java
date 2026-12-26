package com.greensteps.mobile.ui;

import android.app.DatePickerDialog;
import android.widget.EditText;
import android.widget.ImageView;
import com.bumptech.glide.Glide;
import java.util.Calendar;
import java.util.Locale;

final class ReservationFields {
    private ReservationFields() {}

    static void date(EditText input, Calendar date) {
        input.setFocusable(false);
        input.setOnClickListener(v -> {
            DatePickerDialog picker = new DatePickerDialog(v.getContext(), (view, year, month, day) -> {
                date.set(year, month, day);
                input.setText(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day));
            }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH));
            picker.getDatePicker().setMinDate(System.currentTimeMillis());
            picker.show();
        });
    }

    static int quantity(EditText input) {
        try {
            int count = Integer.parseInt(input.getText().toString().trim());
            if (count > 0) return count;
        } catch (NumberFormatException ignored) {}
        input.setError("Nhập số lượng lớn hơn 0");
        input.requestFocus();
        return 0;
    }

    static void photo(ImageView image, String url) {
        if (url == null || url.trim().isEmpty()) return;
        if (url.equals(image.getTag())) return;
        image.setTag(url);
        image.setVisibility(android.view.View.VISIBLE);
        Glide.with(image.getContext()).load(url).centerCrop()
                .placeholder(com.greensteps.mobile.R.drawable.gs_contours)
                .transition(Motion.photoFade())
                .listener(new com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable>() {
                    @Override public boolean onLoadFailed(com.bumptech.glide.load.engine.GlideException error, Object model,
                            com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target, boolean first) {
                        image.setVisibility(android.view.View.GONE);
                        image.setTag(null);
                        return true;
                    }
                    @Override public boolean onResourceReady(android.graphics.drawable.Drawable drawable, Object model,
                            com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target,
                            com.bumptech.glide.load.DataSource source, boolean first) { return false; }
                }).into(image);
        PhotoViewer.attach(image, url);
    }
}
