package com.greensteps.mobile.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.bumptech.glide.Glide;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.util.FormatUtils;
import java.util.function.Consumer;

final class AssistantCards {
    private final AppCompatActivity host;
    private final LinearLayout root;

    AssistantCards(AppCompatActivity host, LinearLayout root) {
        this.host = host;
        this.root = root;
    }

    private int dp(int size) { return Math.round(host.getResources().getDisplayMetrics().density * size); }

    private TextView label(String value, boolean strong) {
        TextView text = new TextView(host);
        text.setText(value);
        text.setTextSize(strong ? 15 : 14);
        text.setTextColor(ContextCompat.getColor(host, strong ? R.color.gs_primary : R.color.gs_text_primary));
        if (strong) text.setTypeface(text.getTypeface(), Typeface.BOLD);
        text.setLineSpacing(dp(3), 1);
        text.setPadding(dp(12), dp(7), dp(12), dp(7));
        return text;
    }

    private void append(View view) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(8);
        root.addView(view,lp);
        root.setVisibility(View.VISIBLE);
    }

    private void action(String title, Runnable run) {
        TextView text = label(title,true);
        text.setMinHeight(dp(48));
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setBackgroundResource(R.drawable.gs_mist);
        text.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,R.drawable.ic_chevron_right,0);
        text.setOnClickListener(v -> run.run());
        append(text);
    }

    private void previewTour(CatalogItem item, TextView button, Consumer<ItineraryModels.Plan> save) {
        button.setEnabled(false);
        button.setText("Đang tải lịch…");
        com.greensteps.mobile.data.network.ApiClient.get(host).tourDetail(item.id).enqueue(new retrofit2.Callback<>() {
            private void show(com.greensteps.mobile.data.model.TourDetail detail) {
                if (host.isFinishing() || host.isDestroyed() || button.getParent() != root) return;
                button.setEnabled(true);
                button.setText("Xem lịch từng ngày  ↓");
                if (detail == null) { button.setText("Tải lại lịch"); return; }
                if (detail.destination == null) detail.destination = item.destination;
                ItineraryModels.Plan plan = TourMatches.fromTour(detail);
                if (plan == null) {
                    host.startActivity(new Intent(host,ServiceDetailActivity.class).putExtra("item",item));
                    return;
                }
                showTourSheet(item, plan, save);
            }
            @Override public void onResponse(retrofit2.Call<com.greensteps.mobile.data.model.TourDetail> call,
                    retrofit2.Response<com.greensteps.mobile.data.model.TourDetail> result) { show(result.body()); }
            @Override public void onFailure(retrofit2.Call<com.greensteps.mobile.data.model.TourDetail> call, Throwable error) { show(null); }
        });
    }

    private void showTourSheet(CatalogItem item, ItineraryModels.Plan plan, Consumer<ItineraryModels.Plan> save) {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(host);
        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundResource(R.color.gs_bg_primary);
        content.setPadding(dp(16), dp(12), dp(16), dp(10));
        View handle = new View(host);
        handle.setBackgroundResource(R.drawable.gs_handle);
        LinearLayout.LayoutParams grab = new LinearLayout.LayoutParams(dp(40), dp(5));
        grab.gravity = Gravity.CENTER_HORIZONTAL;
        grab.bottomMargin = dp(12);
        content.addView(handle, grab);
        androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(host);
        LinearLayout body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        android.widget.FrameLayout cover = new android.widget.FrameLayout(host);
        cover.setBackgroundResource(R.drawable.gs_paper);
        cover.setClipToOutline(true);
        LivingPhoto photo = new LivingPhoto(host);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Glide.with(host).load(item.getDisplayImage()).placeholder(R.drawable.gs_horizon)
                .error(R.drawable.gs_horizon).centerCrop().into(photo);
        cover.addView(photo,-1,-1);
        TextView heading = label(plan.name,true);
        heading.setTextSize(20);
        heading.setGravity(Gravity.BOTTOM);
        heading.setTextColor(android.graphics.Color.WHITE);
        heading.setBackgroundResource(R.drawable.gs_cover_fade);
        heading.setPadding(dp(16),dp(40),dp(16),dp(16));
        cover.addView(heading,-1,-1);
        body.addView(cover,-1,dp(170));
        for (int i=0;i<plan.days.size();i++) {
            TextView day = label("Ngày " + (i+1) + "   ·   " + plan.days.get(i).size() + " hoạt động",true);
            day.setBackgroundResource(R.drawable.gs_mist);
            LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(-1,-2);
            space.topMargin = dp(14);
            space.bottomMargin = dp(6);
            body.addView(day,space);
            for (ItineraryModels.Stop stop : plan.days.get(i)) {
                LinearLayout line = new LinearLayout(host);
                line.addView(label(stop.time,true));
                line.addView(label(stop.name,false), new LinearLayout.LayoutParams(0,-2,1));
                body.addView(line);
            }
        }
        TextView note = label("Chỉ sao chép giờ và điểm dừng. Bạn chưa đặt dịch vụ.",false);
        note.setTextSize(13);
        note.setTextColor(ContextCompat.getColor(host,R.color.gs_text_secondary));
        body.addView(note);
        int available = host.getWindow().getDecorView().getHeight();
        content.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView apply = label("Dùng lịch này",true);
        apply.setTextColor(ContextCompat.getColor(host,R.color.gs_on_primary));
        android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
        surface.setColor(ContextCompat.getColor(host,R.color.gs_primary));
        surface.setCornerRadius(dp(16));
        apply.setBackground(surface);
        apply.setGravity(Gravity.CENTER);
        apply.setMinHeight(dp(52));
        apply.setOnClickListener(v -> { sheet.dismiss(); save.accept(plan); });
        content.addView(apply,-1,-2);
        sheet.setContentView(content,new android.view.ViewGroup.LayoutParams(-1,(int)(available*.84f)));
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        sheet.show();
    }

    private void chooseStop(StopDraft draft, Consumer<ItineraryModels.Plan> save) {
        var body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12),dp(4),dp(12),dp(8));
        body.addView(label(draft.city + " · " + draft.days + " ngày",true));
        body.addView(label("Bản nháp chỉ gồm " + draft.stop + ". Bạn có thể thêm hoạt động sau khi lưu.",false));
        var days = new com.google.android.material.chip.ChipGroup(host);
        int[] selectedDay = {1};
        days.setSingleSelection(true);
        days.setSelectionRequired(true);
        days.setPadding(dp(8),0,dp(8),0);
        for (int i = 1; i <= draft.days; i++) {
            var chip = new com.google.android.material.chip.Chip(host);
            chip.setId(View.generateViewId());
            chip.setText("Ngày " + i);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            int day = i;
            chip.setOnClickListener(v -> selectedDay[0] = day);
            days.addView(chip);
            if (i == 1) days.check(chip.getId());
        }
        if (draft.days > 1) body.addView(days);
        int[] time = {8,0};
        var clock = new com.google.android.material.button.MaterialButton(host);
        clock.setText("08:00  ·  Đổi giờ ghé");
        clock.setOnClickListener(v -> new android.app.TimePickerDialog(host,(picker,h,m) -> {
            time[0] = h;
            time[1] = m;
            clock.setText(String.format(java.util.Locale.US,"%02d:%02d  ·  Đổi giờ ghé",h,m));
        },time[0],time[1],true).show());
        body.addView(clock);
        var scroll = new android.widget.ScrollView(host);
        scroll.addView(body);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                .setTitle("Ngày và giờ ghé").setView(scroll)
                .setNegativeButton("Hủy",null)
                .setPositiveButton("Xem lại", (dialog,which) -> save.accept(draft.create(selectedDay[0],time[0],time[1])))
                .show();
    }

    void render(ItineraryModels.AiChatResponse answer, String placeQuery, StopDraft draft, Consumer<String> askPlace, Consumer<ItineraryModels.Plan> save, Consumer<String> ask) {
        root.removeAllViews();
        root.setVisibility(View.GONE);
        if (answer == null) return;
        if ("lookup_booking".equals(answer.action)||"resend_ticket".equals(answer.action)) {
            action("Tra c\u1ee9u \u0111\u01a1n \u0111\u1eb7t ch\u1ed7 an to\u00e0n",()->host.startActivity(new Intent(host,BookingLookupActivity.class)));
            return;
        }
        if (draft != null && save != null && !draft.includedIn(answer.itinerary)) {
            if (draft.stop != null) append(label("Điểm bạn chọn  ·  " + draft.stop,true));
            if (draft.days <= 14) {
                if (placeQuery != null && placeQuery.length() <= 200) {
                    action("Gợi ý lịch " + draft.days + " ngày từ Google Places", () ->
                            new PlaceScheduleSheet(host,draft,placeQuery,save).show());
                }
                if (draft.stop != null) action("Chỉ thêm điểm này vào lịch riêng", () -> chooseStop(draft,save));
            } else append(label("Để lưu lịch gợi ý, chọn tối đa 14 ngày trong Chỉnh chuyến đi.",false));
        }
        if (placeQuery != null && placeQuery.length() <= 200)
            action(placeQuery, () -> new InterestPlaces(host, askPlace).show(placeQuery));
        if (answer.tours != null) {
            int count = 0;
            for (ItineraryModels.Trip tour : answer.tours) {
                if (tour == null || tour.id == null || tour.id.trim().isEmpty() || tour.name == null) continue;
                if (++count > 6) break;
                CatalogItem item = tour.toCatalog();
                LinearLayout card = new LinearLayout(host);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(8),dp(8),dp(8),dp(8));
                card.setBackgroundResource(R.drawable.gs_paper);
                ImageView photo = new ImageView(host);
                photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                photo.setBackgroundResource(R.drawable.gs_paper);
                photo.setClipToOutline(true);
                card.addView(photo,dp(94),dp(104));
                Glide.with(host).load(item.getDisplayImage()).placeholder(R.drawable.gs_horizon)
                        .error(R.drawable.gs_horizon).transform(new com.bumptech.glide.load.resource.bitmap.CenterCrop(),
                            new com.bumptech.glide.load.resource.bitmap.RoundedCorners(dp(12))).transition(Motion.photoFade()).into(photo);
                LinearLayout info = new LinearLayout(host);
                info.setOrientation(LinearLayout.VERTICAL);
                TextView title = label(item.getDisplayTitle(),false);
                title.setTypeface(title.getTypeface(), Typeface.BOLD);
                title.setPadding(dp(12),dp(4),dp(8),dp(2));
                info.addView(title);
                String details = "Tour có sẵn";
                if (tour.durationDays != null && tour.durationDays > 0) details += "  ·  " + tour.durationDays + " ngày";
                TextView meta = label(details, false);
                meta.setTextSize(13);
                meta.setTextColor(ContextCompat.getColor(host, R.color.gs_text_secondary));
                meta.setPadding(dp(12),dp(3),dp(8),0);
                info.addView(meta);
                info.addView(label(tour.price == null || tour.price <= 0 ? "Xem tour →" : FormatUtils.formatVnd(tour.price) + "  →",true));
                card.addView(info,new LinearLayout.LayoutParams(0,-2,1));
                card.setOnClickListener(v -> {
                    if (host instanceof MainActivity) ((MainActivity) host).remember(item);
                    host.startActivity(new Intent(host,ServiceDetailActivity.class).putExtra("item",item));
                });
                append(card);
                if (save != null) {
                    TextView schedule = label("Xem lịch từng ngày  ↓", true);
                    schedule.setGravity(Gravity.CENTER);
                    schedule.setMinHeight(dp(48));
                    schedule.setBackgroundResource(R.drawable.gs_mist);
                    schedule.setOnClickListener(v -> previewTour(item, schedule, save));
                    append(schedule);
                }
            }
        }
        ItineraryModels.Plan plan = answer.itinerary;
        if (plan != null && plan.usable()) {
            append(label(plan.destination + "  ·  " + plan.days.size() + " ngày",true));
            for (int i=0;i<plan.days.size();i++) {
                LinearLayout day = new LinearLayout(host);
                day.setBackgroundResource(R.drawable.gs_paper);
                day.setOrientation(LinearLayout.VERTICAL);
                TextView heading = label("Ngày " + (i+1) + "   ·   " + plan.days.get(i).size() + " hoạt động",true);
                heading.setMinHeight(dp(48));
                heading.setGravity(Gravity.CENTER_VERTICAL);
                day.addView(heading);
                LinearLayout stops = new LinearLayout(host);
                stops.setOrientation(LinearLayout.VERTICAL);
                for (ItineraryModels.Stop stop : plan.days.get(i)) {
                    stops.addView(label((stop.time == null ? "" : stop.time + "   ") + stop.name,false));
                }
                stops.setVisibility(i == 0 ? View.VISIBLE : View.GONE);
                day.addView(stops);
                Runnable arrow = () -> heading.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,
                        stops.getVisibility() == View.VISIBLE ? android.R.drawable.arrow_up_float : android.R.drawable.arrow_down_float,0);
                arrow.run();
                heading.setOnClickListener(v -> {
                    boolean open = stops.getVisibility() != View.VISIBLE;
                    stops.setVisibility(open ? View.VISIBLE : View.GONE);
                    if (open) Motion.rise(stops);
                    arrow.run();
                });
                append(day);
            }
            if (save != null) action("Lưu lịch trình này", () -> save.accept(plan));
        }
        if (answer.suggestedQuestions != null) {
            int count = 0;
            for (String question : answer.suggestedQuestions) {
                if (question == null || question.trim().isEmpty() || ++count > 2) continue;
                action(question, () -> ask.accept(question));
            }
        }
    }
}
