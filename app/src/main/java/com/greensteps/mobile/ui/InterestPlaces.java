package com.greensteps.mobile.ui;

import android.graphics.Typeface;
import android.view.Gravity;

import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.FullApiModels.MapPlacesResponse;
import com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem;
import com.greensteps.mobile.data.network.ApiClient;
import java.util.List;
import java.util.function.Consumer;
import retrofit2.*;

final class InterestPlaces {
    private final AppCompatActivity host;
    private final Consumer<String> ask;
    private final LinearLayout rows;
    private final BottomSheetDialog sheet;
    private Call<MapPlacesResponse> call;

    InterestPlaces(AppCompatActivity host, Consumer<String> ask) {
        this.host = host;
        this.ask = ask;
        sheet = new BottomSheetDialog(host);
        rows = new LinearLayout(host);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(16),dp(20),dp(16),dp(32));
        var scroll = new androidx.core.widget.NestedScrollView(host);
        scroll.setBackgroundResource(R.drawable.gs_mist);
        scroll.addView(rows);
        sheet.setContentView(scroll);
        sheet.setOnDismissListener(d -> { if (call != null) call.cancel(); });
    }

    private int dp(int n) { return Math.round(n * host.getResources().getDisplayMetrics().density); }

    private TextView text(String value, int size, boolean bold) {
        var view = new TextView(host);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(ContextCompat.getColor(host, bold ? R.color.gs_text_primary : R.color.gs_text_secondary));
        if (bold) view.setTypeface(view.getTypeface(), Typeface.BOLD);
        view.setPadding(0,dp(3),0,dp(3));
        return view;
    }

    void show(String query) {
        rows.addView(text(query, 20, true));
        var hint = text("Đang tìm qua Google Places…",14,false);
        hint.setMinHeight(dp(52));
        rows.addView(hint);
        sheet.show();
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        load(query, hint);
    }

    private void load(String query, TextView hint) {
        hint.setOnClickListener(null);
        hint.setText("Đang tìm qua Google Places…");
        call = ApiClient.get(host).searchMapPlaces(query);
        call.enqueue(new Callback<>() {
            @Override public void onResponse(Call<MapPlacesResponse> c, Response<MapPlacesResponse> response) {
                if (!sheet.isShowing() || host.isDestroyed() || host.isFinishing()) return;
                var body = response.body();
                if (!response.isSuccessful() || body == null) { onFailure(c, new java.io.IOException()); return; }
                List<MapPlaceItem> places = body.places != null ? body.places : body.data;
                int count = 0;
                if (places != null) for (var place : places) {
                    if (place == null || (place.title == null && place.name == null)) continue;
                    addPlace(place);
                    if (++count >= 5) break;
                }
                hint.setText(count == 0 ? "Google Places chưa có kết quả cho yêu cầu này."
                        : "Google Places  ·  Chọn một nơi để soạn câu hỏi cho trợ lý.");
            }
            @Override public void onFailure(Call<MapPlacesResponse> c, Throwable error) {
                if (!sheet.isShowing() || c.isCanceled()) return;
                hint.setText("Chưa tải được địa điểm. Chạm để thử lại.");
                hint.setOnClickListener(v -> load(query, hint));
            }
        });
    }

    private void addPlace(MapPlaceItem place) {
        var row = new LinearLayout(host);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10),dp(10),dp(10),dp(10));
        row.setBackgroundResource(R.drawable.gs_paper);
        var params = new LinearLayout.LayoutParams(-1,-2);
        params.topMargin = dp(10);
        rows.addView(row,params);
        var photo = new ImageView(host);
        row.addView(photo,dp(84),dp(94));
        Glide.with(host).load(place.getDisplayImage()).placeholder(R.drawable.gs_horizon)
                .error(R.drawable.gs_horizon).transform(new com.bumptech.glide.load.resource.bitmap.CenterCrop(),
                new com.bumptech.glide.load.resource.bitmap.RoundedCorners(dp(12))).into(photo);
        var info = new LinearLayout(host);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(12),0,0,0);
        row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        info.addView(text(place.getDisplayName(),15,true));
        String address = place.address == null ? "" : place.address.trim();
        if (!address.isEmpty()) info.addView(text(address,13,false));
        var hours = text("", 13, true);
        hours.setGravity(Gravity.CENTER_VERTICAL);
        hours.setMinHeight(dp(48));
        hours.setTextColor(ContextCompat.getColor(host,R.color.gs_primary));
        PlaceHours.bind(hours, place);
        info.addView(hours);
        String rating = place.rating != null && place.rating > 0 ? "★ " + place.rating + "   ·   " : "";
        var link = text(rating + "Hỏi trợ lý  ↗",13,true);
        link.setTextColor(ContextCompat.getColor(host,R.color.gs_primary));
        info.addView(link);
        row.setOnClickListener(v -> {
            sheet.dismiss();
            ask.accept(PlaceHours.question(place));
        });
        Motion.rise(row);
    }
}
