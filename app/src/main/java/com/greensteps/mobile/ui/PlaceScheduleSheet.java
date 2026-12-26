package com.greensteps.mobile.ui;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.button.MaterialButton;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem;
import com.greensteps.mobile.data.model.FullApiModels.MapPlacesResponse;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.data.network.ApiClient;
import java.util.*;
import java.util.function.Consumer;
import retrofit2.*;

final class PlaceScheduleSheet {
    private final AppCompatActivity host;
    private final StopDraft draft;
    private final String query;
    private final Consumer<ItineraryModels.Plan> save;
    private final BottomSheetDialog sheet;
    private final LinearLayout rows;
    private final MaterialButton apply;
    private final List<Call<MapPlacesResponse>> calls = new ArrayList<>();
    private List<MapPlaceItem> focus, other;
    private int pending;
    private androidx.activity.result.ActivityResultLauncher<android.content.Intent> routeLauncher;

    PlaceScheduleSheet(AppCompatActivity host, StopDraft draft, String query, Consumer<ItineraryModels.Plan> save) {
        this.host = host;
        this.draft = draft;
        this.query = query;
        this.save = save;
        sheet = new BottomSheetDialog(host);
        rows = column();
        apply = new MaterialButton(host);
    }

    private int dp(int n) { return Math.round(n * host.getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private TextView text(String value, int size, boolean strong) {
        TextView label = new TextView(host);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(ContextCompat.getColor(host,strong ? R.color.gs_text_primary : R.color.gs_text_secondary));
        label.setPadding(0,dp(4),0,dp(4));
        if (strong) label.setTypeface(label.getTypeface(),Typeface.BOLD);
        return label;
    }

    private android.content.Context pickerContext() {
        var config = new android.content.res.Configuration();
        config.setLocale(Locale.forLanguageTag("vi-VN"));
        var context = new android.view.ContextThemeWrapper(host,host.getTheme());
        context.applyOverrideConfiguration(config);
        return context;
    }

    void show() {
        LinearLayout content = column();
        content.setPadding(dp(16),dp(16),dp(16),dp(12));
        content.setBackgroundResource(R.drawable.gs_paper);
        content.addView(text(draft.city + "  ·  " + draft.days + " ngày",22,true));
        content.addView(text("Google Places  ·  Giờ có thể thay đổi vào dịp lễ.",13,false));
        var scroll = new androidx.core.widget.NestedScrollView(host);
        scroll.addView(rows);
        content.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        content.addView(apply,-1,-2);
        sheet.setContentView(content,new android.view.ViewGroup.LayoutParams(-1,(int)(host.getWindow().getDecorView().getHeight()*.86)));
        routeLauncher = host.getActivityResultRegistry().register("day-route-" + UUID.randomUUID(),
                new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                    var data = result.getData();
                    if (draft.preview == null || data == null || result.getResultCode() != android.app.Activity.RESULT_OK) return;
                    int day = data.getIntExtra("tripDay",0)-1;
                    String mode = data.getStringExtra("travelMode");
                    if (day >= 0 && day < draft.days && mode != null) draft.preview.modes.put(day,mode);
                });
        sheet.setOnDismissListener(d -> {
            routeLauncher.unregister();
            for (var call : calls) call.cancel();
        });
        sheet.show();
        sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        if (draft.preview == null) load();
        else render(draft.preview);
    }

    private void load() {
        rows.removeAllViews();
        rows.addView(new ProgressBar(host),-1,dp(72));
        apply.setEnabled(false);
        apply.setText("Đang tìm địa điểm…");
        pending = 2;
        boolean food = query.startsWith("Quán ăn");
        search(query,true,food);
        search((food ? "Điểm tham quan tại " : "Quán ăn đặc sản tại ") + draft.city,false,food);
    }

    private void search(String q, boolean primary, boolean food) {
        var call = ApiClient.get(host).searchMapPlaces(q);
        calls.add(call);
        call.enqueue(new Callback<>() {
            public void onResponse(Call<MapPlacesResponse> c, Response<MapPlacesResponse> res) {
                MapPlacesResponse data = res.body();
                finish(data == null ? null : data.places != null ? data.places : data.data);
            }
            public void onFailure(Call<MapPlacesResponse> c, Throwable e) { finish(null); }
            private void finish(List<MapPlaceItem> places) {
                if (!sheet.isShowing() || host.isDestroyed() || host.isFinishing()) return;
                if (primary) focus = places;
                else other = places;
                if (--pending == 0) {
                    PlaceSchedule schedule = new PlaceSchedule(draft,focus,other,food);
                    schedule.partial = focus == null || other == null;
                    render(schedule);
                }
            }
        });
    }

    private void render(PlaceSchedule schedule) {
        rows.removeAllViews();
        if (schedule.visits.size() == (draft.stop == null ? 0 : 1)) {
            rows.addView(text("Chưa tìm thấy địa điểm có địa chỉ khớp với " + draft.city + ".",16,true));
            apply.setEnabled(true);
            apply.setText("Thử lại");
            apply.setOnClickListener(v -> load());
            return;
        }
        draft.preview = schedule;
        TextView dateLink = text(schedule.departure == null ? "Chọn ngày đi để kiểm tra giờ mở cửa  ›"
                : "Khởi hành " + VisitHours.format(schedule.departure,"dd/MM/yyyy") + "   ·   Đổi ngày",15,true);
        dateLink.setTextColor(ContextCompat.getColor(host,R.color.gs_primary));
        dateLink.setMinHeight(dp(48));
        dateLink.setGravity(Gravity.CENTER_VERTICAL);
        dateLink.setOnClickListener(v -> {
            Calendar now = Calendar.getInstance(VisitHours.VN);
            Calendar base = schedule.departure == null ? now : schedule.departure;
            Calendar chosen = (Calendar) base.clone();
            CalendarView calendar = new CalendarView(pickerContext());
            calendar.setFirstDayOfWeek(Calendar.MONDAY);
            calendar.setMinDate(now.getTimeInMillis());
            calendar.setDate(Math.max(now.getTimeInMillis(),base.getTimeInMillis()),false,true);
            var scrollCalendar = new ScrollView(host);
            scrollCalendar.addView(calendar);
            var picker = new com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                    .setTitle(VisitHours.label(chosen)).setView(scrollCalendar)
                    .setPositiveButton("Chọn",(dialog,which) -> {
                        schedule.departure = chosen;
                        if (sheet.isShowing()) render(schedule);
                    })
                    .setNegativeButton("Hủy",null)
                    .setNeutralButton("Bỏ ngày",(dialog,which) -> {
                        schedule.departure = null;
                        if (sheet.isShowing()) render(schedule);
                    }).create();
            calendar.setOnDateChangeListener((view,y,m,d) -> {
                chosen.clear();
                chosen.set(y,m,d,12,0);
                picker.setTitle(VisitHours.label(chosen));
            });
            picker.show();
        });
        rows.addView(dateLink);
        if (schedule.partial) rows.addView(text("Một nhóm địa điểm chưa tải được.",14,false));
        List<Runnable> routeUpdates = new ArrayList<>();
        Runnable update = () -> {
            for (Runnable refresh : routeUpdates) refresh.run();
            int count = 0;
            for (var v : schedule.visits) if (v.selected) count++;
            apply.setEnabled(count > 0);
            apply.setText(count == 0 ? "Chọn ít nhất một điểm" : "Xem lại lịch  ·  " + count + " điểm");
        };
        for (int i=0;i<draft.days;i++) {
            Calendar date = schedule.departure == null ? null : VisitHours.date(schedule.departure,i);
            TextView title = text("Ngày " + (i+1) + (date == null ? "" : "   ·   " + VisitHours.label(date)),17,true);
            title.setBackgroundResource(R.drawable.gs_mist);
            title.setPadding(dp(12),dp(9),dp(12),dp(9));
            int dayIndex = i;
            LinearLayout heading = new LinearLayout(host);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            heading.setBackgroundResource(R.drawable.gs_mist);
            heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            TextView route = text("Xem tuyến  ↗",14,true);
            route.setPadding(dp(8),0,dp(12),0);
            route.setTextColor(ContextCompat.getColor(host,R.color.gs_primary));
            route.setGravity(Gravity.CENTER);
            route.setMinHeight(dp(48));
            route.setContentDescription("Xem tuyến ngày " + (i+1));
            route.setOnClickListener(v -> {
                var stops = schedule.route(dayIndex);
                if (stops.size() < 2) return;
                routeLauncher.launch(new android.content.Intent(host, InteractiveMapActivity.class)
                        .putExtra("travelMode",schedule.modes.get(dayIndex))
                        .putExtra("tripDay",dayIndex+1)
                        .putExtra("dayRoute",new com.google.gson.Gson().toJson(stops)));
            });
            routeUpdates.add(() -> route.setVisibility(schedule.route(dayIndex).size() >= 2 ? View.VISIBLE : View.GONE));
            heading.addView(route);
            rows.addView(heading);
            boolean empty = true;
            for (var visit : schedule.visits) if (visit.day == i) {
                empty = false;
                LinearLayout row = new LinearLayout(host);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0,dp(8),0,dp(8));
                var p = visit.place;
                if (p.img != null && !p.img.isEmpty()) {
                    ImageView image = new ImageView(host);
                    row.addView(image,dp(68),dp(78));
                    Glide.with(host).load(p.getDisplayImage()).placeholder(R.drawable.gs_horizon)
                            .transform(new com.bumptech.glide.load.resource.bitmap.CenterCrop(),
                                    new com.bumptech.glide.load.resource.bitmap.RoundedCorners(dp(12))).into(image);
                }
                LinearLayout details = column();
                details.setPadding(dp(9),0,0,0);
                TextView clock = text(visit.time + "   ·   Đổi giờ",13,true);
                clock.setMinHeight(dp(40));
                clock.setGravity(Gravity.CENTER_VERTICAL);
                clock.setTextColor(ContextCompat.getColor(host,R.color.gs_primary));
                clock.setContentDescription("Đổi giờ ghé " + p.getDisplayName() + ", " + visit.time);
                clock.setOnClickListener(v -> {
                    String[] parts = visit.time.split(":");
                    new android.app.TimePickerDialog(pickerContext(),(picker,h,m) -> {
                        if (!sheet.isShowing()) return;
                        if (schedule.retime(visit,String.format(Locale.US,"%02d:%02d",h,m))) render(schedule);
                        else Toast.makeText(host,"Giờ này đã có điểm ghé trong ngày.",Toast.LENGTH_SHORT).show();
                    },Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),true).show();
                });
                details.addView(clock);
                if (visit.pinned) details.addView(text("Điểm bạn chọn",12,false));
                details.addView(text(p.getDisplayName(),15,true));
                if (date != null) {
                    String hours = VisitHours.hours(p.weekdayText,date);
                    VisitHours.State state = VisitHours.check(hours,visit.time);
                    boolean conflict = state == VisitHours.State.OUTSIDE;
                    TextView status = text(state == VisitHours.State.UNKNOWN ? "Chưa rõ giờ mở cửa" :
                            (conflict ? "Ngoài giờ · " : "Trong giờ · ") + hours,13,true);
                    status.setTextColor(ContextCompat.getColor(host,conflict ? R.color.gs_status_error_text :
                            state == VisitHours.State.UNKNOWN ? R.color.gs_text_secondary : R.color.gs_primary));
                    details.addView(status);
                    if (conflict) {
                        String alternative = VisitHours.alternative(schedule,visit,hours);
                        if (alternative != null) {
                            TextView change = text("Đổi sang " + alternative + "  ›",14,true);
                            change.setMinHeight(dp(48));
                            change.setGravity(Gravity.CENTER);
                            change.setBackgroundResource(R.drawable.gs_mist);
                            change.setOnClickListener(v -> {
                                if (schedule.retime(visit,alternative)) render(schedule);
                            });
                            details.addView(change);
                        }
                    }
                }
                if (p.address != null) details.addView(text(p.address,12,false));
                row.addView(details,new LinearLayout.LayoutParams(0,-2,1));
                var toggle = new com.google.android.material.checkbox.MaterialCheckBox(host);
                toggle.setContentDescription(p.getDisplayName());
                toggle.setChecked(visit.selected);
                toggle.setOnCheckedChangeListener((button,checked) -> { visit.selected = checked; update.run(); });
                row.addView(toggle);
                row.setOnClickListener(v -> toggle.toggle());
                rows.addView(row);
            }
            if (empty) rows.addView(text("Ngày trống · Bạn có thể thêm điểm sau khi lưu.",14,false));
        }
        update.run();
        apply.setOnClickListener(v -> {
            var plan = schedule.plan();
            if (!plan.usable()) return;
            int conflicts = 0;
            if (schedule.departure != null) for (var entry : schedule.visits) {
                if (!entry.selected) continue;
                String line = VisitHours.hours(entry.place.weekdayText,VisitHours.date(schedule.departure,entry.day));
                if (VisitHours.check(line,entry.time) == VisitHours.State.OUTSIDE) conflicts++;
            }
            Runnable proceed = () -> { sheet.dismiss(); save.accept(plan); };
            if (conflicts == 0) proceed.run();
            else new com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                    .setTitle(conflicts + " điểm ngoài giờ mở cửa")
                    .setMessage("Bạn có thể đổi giờ hoặc bỏ chọn điểm trước khi lưu.")
                    .setNegativeButton("Vẫn tiếp tục",(d,w) -> proceed.run())
                    .setPositiveButton("Sửa lịch",null).show();
        });
    }
}
