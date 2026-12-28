package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.ServiceInfo;
import com.greensteps.mobile.data.model.TourDetail;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityServiceDetailBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.GoogleMapsRenderer;

import org.osmdroid.config.Configuration;
import com.greensteps.mobile.util.EsriTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.Marker;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ServiceDetailActivity extends AppCompatActivity {

    private ActivityServiceDetailBinding binding;
    private CatalogItem item;
    private SessionManager sessionManager;
    private boolean isFavorite = false;
    private TourDetail editableTour;
    private CatalogItem detailService;
    private String selectedRoomId;
    private String roomAmenityFilter = "";
    private LinearLayout roomRows;
    private GoogleMapsRenderer googleMaps;
    private CatalogItem pendingDetailMap;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().setUserAgentValue(getPackageName());

        binding = ActivityServiceDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        String photo = getIntent().getStringExtra("sharedPhoto");
        if (photo != null && savedInstanceState == null) {
            binding.ivHero.setTransitionName(photo);
            postponeEnterTransition();
            binding.ivHero.postDelayed(this::startPostponedEnterTransition, 220);
        }
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        sessionManager = new SessionManager(this);
        item = (CatalogItem) getIntent().getSerializableExtra("item");
        if (item == null) {
            finish();
            return;
        }

        binding.btnBack.setOnClickListener(v -> finishAfterTransition());
        binding.tvDetailTitle.setText(item.getDisplayTitle());
        binding.miniTitle.setText(item.getDisplayTitle());
        binding.miniHeader.setClickable(true);
        binding.miniBack.setOnClickListener(v -> finishAfterTransition());
        binding.miniTitle.setOnClickListener(v -> binding.detailScroll.smoothScrollTo(0,0));
        binding.miniTitle.setContentDescription(getString(R.string.back_to_top,item.getDisplayTitle()));
        binding.detailScroll.setOnScrollChangeListener((v,x,y,oldX,oldY) -> {
            showDetailMapWhenVisible();
            int height = binding.ivHero.getHeight();
            if (height <= 0) return;
            // Overscan keeps the moving photo covering its entire original frame.
            // The controls retain their fixed layer and the image never exposes a blank strip.
            float drift = Motion.ambientAllowed(binding.ivHero) ? Math.min(height, Math.max(0,y)) * .075f : 0f;
            float overscan = 1f + 2f * drift / height;
            binding.ivHero.setScaleX(overscan);
            binding.ivHero.setScaleY(overscan);
            binding.ivHero.setTranslationY(drift);
            boolean show = y >= height - dp(52);
            binding.miniHeader.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE);
            binding.miniHeader.setAlpha(Motion.enabled() ? Math.max(0f, Math.min(1f,(y-height+dp(52))/(float)dp(48))) : 1f);
        });
        binding.tvDetailMeta.setText(item.getMetaLine());
        if (!android.text.TextUtils.isEmpty(item.getGstcBadgeText())) {
            binding.tvDetailBadge.setText(item.getGstcBadgeText());
            binding.tvDetailBadge.setVisibility(android.view.View.VISIBLE);
        }
        if (item.rating != null && item.rating > 0 && item.rating <= 5) {
            String label = String.format(Locale.forLanguageTag("vi-VN"), "★ %.1f · Danh mục", item.rating);
            binding.detailRating.setText(label + "  ›");
            binding.detailRating.setContentDescription(label + ", xem đánh giá");
            binding.detailRating.setOnClickListener(v -> jumpTo((android.view.View) binding.btnWriteReview.getParent()));
            binding.detailRating.setVisibility(android.view.View.VISIBLE);
        }
        if (Boolean.FALSE.equals(item.bookingEnabled)) {
            binding.btnBookNow.setText("Tạm ngừng đặt");
            binding.btnBookNow.setEnabled(false);
        }
        showDescription(item);
        selectedRoomId = savedInstanceState == null ? null : savedInstanceState.getString("selectedRoomId");
        if (!item.isTour) showServiceInfo(item);
        binding.cancelPolicy.setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Hủy và hoàn tiền")
                .setMessage("Đơn có cọc tạm giữ được hoàn cọc về ví khi hủy trước ít nhất 3 ngày. Hủy muộn sẽ mất cọc. Yêu cầu hoàn tiền riêng cần được xét duyệt.")
                .setPositiveButton("Đóng",null).setNeutralButton("Trợ giúp",(d,w) -> startActivity(new Intent(this, HelpCenterActivity.class))).show());
        if (!item.isLodging()) {
            binding.tvDetailPrice.setText(FormatUtils.formatVnd(item.getPriceValue()));
            if (item.isTour && item.getPriceValue()>0) binding.detailPriceLabel.setText("Giá từ / khách");
        }

        int radiusPx = (int) (12 * getResources().getDisplayMetrics().density);
        Glide.with(this)
                .load(item.getDisplayImage())
                .listener(new com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable>() {
                    private boolean ready() {
                        binding.ivHero.post(ServiceDetailActivity.this::startPostponedEnterTransition);
                        return false;
                    }
                    @Override public boolean onLoadFailed(com.bumptech.glide.load.engine.GlideException e, Object model,
                            com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target, boolean first) {
                        return ready();
                    }
                    @Override public boolean onResourceReady(android.graphics.drawable.Drawable image, Object model,
                            com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target,
                            com.bumptech.glide.load.DataSource source, boolean first) {
                        return ready();
                    }
                })
                .transition(Motion.photoFade())
                .transform(new CenterCrop(), new RoundedCorners(radiusPx))
                .placeholder(R.drawable.bg_image_placeholder)
                .error(R.drawable.bg_image_placeholder)
                .into(binding.ivHero);

        PhotoViewer.attach(binding.ivHero, item.getDisplayImage());
        refreshFavorite();
        setupMap(item);
        loadFullDetailAndEcoScore();
        loadReviews();

        binding.btnFavorite.setOnClickListener(v -> toggleFavorite());
        binding.btnWriteReview.setOnClickListener(v -> openWriteReviewDialog());

        binding.btnEditTour.setVisibility(item.isTour ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.btnEditTour.setEnabled(editableTour != null || item.isTour);
        binding.btnEditTour.setOnClickListener(v -> openTourEditor());

        binding.btnBookNow.setOnClickListener(v -> {
            CatalogItem selected = detailService == null ? item : detailService;
            if (!selected.canBook() || !item.canBook()) return;
            if (selected.isLodging() || item.isLodging()) {
                ServiceInfo.Room room = selected.roomById(selectedRoomId);
                if (room == null || !room.bookable()) {
                    if (roomRows != null) jumpTo(roomRows);
                    return;
                }
                startActivity(new Intent(this, BookingCheckoutActivity.class)
                        .putExtra("item", selected).putExtra("room_id", room.id));
                return;
            }
            Intent checkout = new Intent(this, BookingCheckoutActivity.class);
            checkout.putExtra("item", selected);
            startActivity(checkout);
        });
    }

    private void openTourEditor() {
        if (!item.isTour) return;
        var store = new com.greensteps.mobile.data.local.LocalTourDraftStore(this);
        var draft = store.forTour(item.id);
        if (draft == null) {
            if (editableTour == null) {
                Toast.makeText(this, R.string.edit_tour_wait, Toast.LENGTH_SHORT).show();
                loadFullDetailAndEcoScore();
                return;
            }
            draft = store.create(item.id, editableTour);
        }
        if (draft == null) {
            Toast.makeText(this, "Không lưu được bản nháp trên máy.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent editor = new Intent(this, ScheduleEditorActivity.class);
        editor.putExtra("id", draft.id);
        editor.putExtra("title", draft.name);
        editor.putExtra("local_draft", true);
        editor.putExtra("source_tour_id", item.id);
        startActivity(editor);
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private void showTour(TourDetail tour) {
        if (isDestroyed() || isFinishing()) return;
        editableTour = tour;
        if(item.isTour){item.pilotDepartures=tour.pilotDepartures;item.bookingEnabled=tour.bookingEnabled;}
        setupMap(tour);
        if (Boolean.FALSE.equals(tour.bookingEnabled)) {
            binding.btnBookNow.setEnabled(false);
            binding.btnBookNow.setText(R.string.tour_paused);
        }
        java.util.List<String> photos = tour.photos();
        binding.photos.removeAllViews();
        binding.gallery.setVisibility(photos.size() > 1 ? android.view.View.VISIBLE : android.view.View.GONE);
        if (photos.size() > 1) {
            for (int i = 0; i < photos.size(); i++) {
                int index = i;
                android.widget.ImageView thumb = new android.widget.ImageView(this);
                android.widget.LinearLayout.LayoutParams size = new android.widget.LinearLayout.LayoutParams(dp(96),dp(70));
                size.setMarginEnd(dp(8));
                thumb.setLayoutParams(size);
                thumb.setContentDescription(getString(R.string.photo_number, i + 1, photos.size()));
                thumb.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                thumb.setOnClickListener(v -> choosePhoto(photos, index));
                binding.photos.addView(thumb);
                Glide.with(thumb).load(photos.get(i)).transform(new CenterCrop(),new RoundedCorners(dp(4)))
                        .error(R.drawable.bg_image_placeholder).into(thumb);
            }
            int initialPhoto = photos.indexOf(item.getDisplayImage());
            choosePhoto(photos,Math.max(0,initialPhoto));
            android.view.GestureDetector gestures = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onFling(android.view.MotionEvent a, android.view.MotionEvent b, float vx, float vy) {
                    if (a == null || Math.abs(vx) < Math.abs(vy) || Math.abs(b.getX()-a.getX()) < dp(32)) return false;
                    int current = (Integer)binding.ivHero.getTag(R.id.photos);
                    int next = current + (vx < 0 ? 1 : -1);
                    if (next >= 0 && next < photos.size()) choosePhoto(photos,next);
                    return true;
                }
            });
            binding.ivHero.setOnTouchListener((v,event) -> {
                boolean swipe = gestures.onTouchEvent(event);
                if (swipe) {
                    android.view.MotionEvent cancel = android.view.MotionEvent.obtain(event);
                    cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
                    v.onTouchEvent(cancel);
                    cancel.recycle();
                }
                return swipe;
            });
        }
        binding.timeline.removeAllViews();
        binding.seeSchedule.setVisibility(android.view.View.GONE);
        var schedule = tour.schedule();
        if (schedule.isEmpty()) return;
        binding.timeline.setVisibility(android.view.View.VISIBLE);
        binding.seeSchedule.setVisibility(android.view.View.VISIBLE);
        binding.seeSchedule.setOnClickListener(v -> jumpTo(binding.timeline));
        line(getString(R.string.tour_schedule), 20, true);
        if (!android.text.TextUtils.isEmpty(tour.editorialItineraryNotice)) line(tour.editorialItineraryNotice, 13, false);
        for (var day : schedule.entrySet()) {
            android.widget.TextView header = line("", 15, true);
            header.setMinHeight(dp(48));
            header.setGravity(android.view.Gravity.CENTER_VERTICAL);
            header.setBackgroundResource(android.R.color.transparent);
            header.setPaddingRelative(0,dp(4),0,dp(4));
            android.widget.LinearLayout stops = new android.widget.LinearLayout(this);
            stops.setOrientation(android.widget.LinearLayout.VERTICAL);
            binding.timeline.addView(stops);
            for (String title : day.getValue()) {
                android.widget.TextView row = new android.widget.TextView(this);
                android.widget.LinearLayout stop = new android.widget.LinearLayout(this);
                java.util.regex.Matcher time = java.util.regex.Pattern.compile("^([0-9]{1,2}:[0-9]{2})[ \t–-]+(.+)$").matcher(title);
                if (time.matches()) {
                    android.widget.TextView clock = new android.widget.TextView(this);
                    clock.setText(time.group(1));
                    clock.setTextSize(14);
                    clock.setTypeface(clock.getTypeface(),android.graphics.Typeface.BOLD);
                    clock.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.gs_primary));
                    clock.setPaddingRelative(dp(10),dp(10),dp(4),dp(10));
                    stop.addView(clock);
                    row.setText(time.group(2));
                } else row.setText(title);
                row.setTextColor(androidx.core.content.ContextCompat.getColor(this,R.color.gs_text_primary));
                row.setTextSize(14);
                row.setPaddingRelative(dp(12),dp(10),dp(8),dp(10));
                stop.addView(row);
                stops.addView(stop);
            }
            header.setOnClickListener(v -> {
                boolean open = stops.getVisibility() != android.view.View.VISIBLE;
                stops.setVisibility(open ? android.view.View.VISIBLE : android.view.View.GONE);
                if (open) Motion.rise(stops);
                header.setText(getString(open ? R.string.day_open : R.string.day_closed, day.getKey(),day.getValue().size()));
            });
            stops.setVisibility(android.view.View.GONE);
            header.setText(getString(R.string.day_closed,day.getKey(),day.getValue().size()));
            if (day.getKey().equals(schedule.keySet().iterator().next())) {
                stops.setVisibility(android.view.View.VISIBLE);
                header.setText(getString(R.string.day_open,day.getKey(),day.getValue().size()));
            }
        }
    }

    private android.widget.TextView line(String title, int sp, boolean strong) {
        android.widget.TextView label = new android.widget.TextView(this);
        label.setText(title);
        label.setTextSize(sp);
        label.setTextColor(androidx.core.content.ContextCompat.getColor(this,strong ? R.color.gs_primary : R.color.gs_text_secondary));
        if (strong) label.setTypeface(label.getTypeface(), android.graphics.Typeface.BOLD);
        label.setPadding(0,dp(6),0,dp(10));
        binding.timeline.addView(label);
        return label;
    }

    private void choosePhoto(java.util.List<String> photos, int index) {
        binding.photoIndex.setVisibility(android.view.View.VISIBLE);
        binding.photoIndex.setText(getString(R.string.cover_position,index+1,photos.size()));
        for (int i=0; i<photos.size(); i++) {
            android.view.View thumbnail = binding.photos.getChildAt(i);
            thumbnail.setSelected(i == index);
            thumbnail.setAlpha(i == index ? 1f : .62f);
        }
        String url = photos.get(index);
        if (index != 0 || !url.equals(item.getDisplayImage()) || binding.ivHero.getTag(R.id.photos) != null) {
            Glide.with(this).load(url).centerCrop().transition(Motion.photoFade())
                    .placeholder(R.drawable.bg_image_placeholder).error(R.drawable.bg_image_placeholder).into(binding.ivHero);
        }
        binding.ivHero.setTag(R.id.photos,index);
        binding.gallery.smoothScrollTo(Math.max(0,binding.photos.getChildAt(index).getLeft() - dp(80)),0);
        PhotoViewer.attach(binding.ivHero,photos,index);
    }

    private void showDetailRetry() {
        if (isDestroyed() || isFinishing()) return;
        com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),"Chưa tải được mô tả đầy đủ.",
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                .setAction("Thử lại",v -> loadFullDetailAndEcoScore()).show();
    }

    private void loadFullDetailAndEcoScore() {
        String targetType = item.isTour ? "tour" : "service";
        if (item.isTour) {
            ApiClient.get(this).tourDetail(item.id).enqueue(new Callback<>() {
                @Override
                public void onResponse(@NonNull Call<TourDetail> call, @NonNull Response<TourDetail> response) {
                    if (isDestroyed() || isFinishing()) return;
                    if (response.isSuccessful() && response.body() != null) {
                        showDescription(response.body());
                        showTour(response.body());
                    } else showDetailRetry();
                }

                @Override
                public void onFailure(@NonNull Call<TourDetail> call, @NonNull Throwable t) { showDetailRetry(); }
            });
        } else {
            ApiClient.get(this).getServiceById(item.id).enqueue(new Callback<>() {
                @Override
                public void onResponse(@NonNull Call<CatalogItem> call, @NonNull Response<CatalogItem> response) {
                    if (isDestroyed() || isFinishing()) return;
                    if (response.isSuccessful() && response.body() != null) {
                        detailService = response.body();
                        showDescription(detailService);
                        showServiceInfo(detailService);
                        setupMap(detailService);
                    } else showDetailRetry();
                }

                @Override
                public void onFailure(@NonNull Call<CatalogItem> call, @NonNull Throwable t) { showDetailRetry(); }
            });
        }

        ApiClient.get(this).getEcoScore(targetType, item.id).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.EcoScoreResponse> call,
                                   @NonNull Response<com.greensteps.mobile.data.model.FullApiModels.EcoScoreResponse> response) {
                if (response.isSuccessful() && response.body() != null && response.body().score != null) {
                    binding.tvDetailBadge.setVisibility(android.view.View.VISIBLE);
                    binding.tvDetailBadge.setText("Điểm xanh • " + Math.round(response.body().score) + " điểm");
                }
            }

            @Override
            public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.FullApiModels.EcoScoreResponse> call, @NonNull Throwable t) {}
        });
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("selectedRoomId", selectedRoomId);
    }

    private void showServiceInfo(CatalogItem service) {
        if (service == null || service.isTour || item.isTour) return;
        LinearLayout panel = binding.serviceInfoPanel;
        panel.removeAllViews();
        roomRows = null;
        ServiceInfo info = service.currentData;
        boolean lodging = service.isLodging() || item.isLodging();
        if (lodging) {
            detailHeading(panel, "Chọn phòng");
            detailText(panel, "Giá và số phòng theo danh mục. Tình trạng trống được xác nhận theo ngày ở bước báo giá.", false);
            java.util.TreeSet<String> amenities = new java.util.TreeSet<>();
            if (info != null) for (ServiceInfo.Room room : info.roomList()) {
                if (room != null && room.amenities != null) for (String amenity : room.amenities)
                    if (amenity != null && !amenity.trim().isEmpty()) amenities.add(amenity);
            }
            if (!amenities.isEmpty()) {
                java.util.List<String> choices = new java.util.ArrayList<>();
                choices.add("Tất cả tiện nghi");
                choices.addAll(amenities);
                Spinner filter = new Spinner(this);
                filter.setContentDescription("Lọc phòng theo tiện nghi");
                ArrayAdapter<String> options = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, choices);
                options.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                filter.setAdapter(options);
                panel.addView(filter, new LinearLayout.LayoutParams(-1, dp(48)));
                int index = choices.indexOf(roomAmenityFilter);
                filter.setSelection(Math.max(0, index));
                filter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View row, int position, long id) {
                        if (filter.getParent() != panel) return;
                        roomAmenityFilter = position == 0 ? "" : choices.get(position);
                        if (roomRows != null) renderRooms(service);
                    }
                    @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                });
            } else roomAmenityFilter = "";
            roomRows = new LinearLayout(this);
            roomRows.setOrientation(LinearLayout.VERTICAL);
            panel.addView(roomRows, new LinearLayout.LayoutParams(-1, -2));
            renderRooms(service);
        } else {
            binding.btnBookNow.setEnabled(item.canBook() && service.canBook());
            if (!item.canBook() || !service.canBook()) binding.btnBookNow.setText("Tạm ngừng đặt");
        }
        if (info != null) {
            String address = !android.text.TextUtils.isEmpty(info.address) ? info.address : service.address;
            if (!android.text.TextUtils.isEmpty(address)) {
                detailHeading(panel, "Địa chỉ");
                detailText(panel, address, false);
                if (!android.text.TextUtils.isEmpty(info.areaDescription)) detailText(panel, info.areaDescription, false);
            }
            if (info.popularAmenities != null && !info.popularAmenities.isEmpty()) {
                detailHeading(panel, "Tiện nghi nổi bật");
                for (var amenity : info.popularAmenities) detailBullet(panel, ServiceInfo.amenityLabel(amenity));
            }
            if (info.amenityGroups != null && !info.amenityGroups.isEmpty()) {
                detailHeading(panel, "Tiện nghi và dịch vụ");
                for (var group : info.amenityGroups) {
                    if (group == null) continue;
                    detailText(panel, group.name, true);
                    if (group.items != null) for (var amenity : group.items) detailBullet(panel, ServiceInfo.amenityLabel(amenity));
                }
            }
            if (info.greenFeatures != null && !info.greenFeatures.isEmpty()) {
                detailHeading(panel, "Trải nghiệm xanh");
                for (var feature : info.greenFeatures) if (feature != null) {
                    detailText(panel, feature.title, true);
                    detailText(panel, feature.description, false);
                }
            }
            if ((info.policyGroups != null && !info.policyGroups.isEmpty()) || (info.policies != null && !info.policies.isEmpty()) || (info.policy != null && info.policy.isJsonPrimitive() && info.policy.getAsJsonPrimitive().isString())) {
                detailHeading(panel, "Chính sách của cơ sở");
                if (info.policyGroups != null) for (var group : info.policyGroups) {
                    if (group == null) continue;
                    detailText(panel, group.title, true);
                    if (group.lines != null) for (String policy : group.lines) detailBullet(panel, policy);
                }
                if (info.policies != null) for (String policy : info.policies) detailBullet(panel, policy);
                if (info.policy != null && info.policy.isJsonPrimitive() && info.policy.getAsJsonPrimitive().isString()) detailBullet(panel, info.policy.getAsString());
            }
            if ((info.nearbyGroups != null && !info.nearbyGroups.isEmpty()) || (info.nearby != null && !info.nearby.isEmpty())) {
                detailHeading(panel, "Điểm đến lân cận");
                if (info.nearbyGroups != null) for (var group : info.nearbyGroups) {
                    if (group == null) continue;
                    detailText(panel, group.name, true);
                    if (group.items != null) for (var place : group.items) {
                        if (place == null || android.text.TextUtils.isEmpty(place.name)) continue;
                        StringBuilder label = new StringBuilder(place.name);
                        if (!android.text.TextUtils.isEmpty(place.distance)) label.append(" · ").append(place.distance);
                        else if (place.distanceKm != null && Double.isFinite(place.distanceKm) && place.distanceKm >= 0)
                            label.append(" · ").append(String.format(Locale.forLanguageTag("vi-VN"), "%.1f km", place.distanceKm));
                        if (place.travelMinutes != null && place.travelMinutes > 0 && Double.isFinite(place.travelMinutes))
                            label.append(" · ").append(Math.round(place.travelMinutes)).append(" phút");
                        if ("straight_line".equals(place.distanceBasis)) label.append(" (đường chim bay)");
                        var link = detailText(panel, label + "  ›", false);
                        if (link != null) {
                            link.setTextColor(getColor(R.color.gs_primary));
                            link.setMinHeight(dp(42));
                            link.setGravity(android.view.Gravity.CENTER_VERTICAL);
                            link.setOnClickListener(v -> {
                                String query = !android.text.TextUtils.isEmpty(place.mapQuery) ? place.mapQuery
                                        : place.name + " " + FormatUtils.safeText(service.destination,"");
                                startActivity(new Intent(this, InteractiveMapActivity.class).putExtra("placeSearch", query));
                            });
                        }
                    }
                }
                if (info.nearby != null) for (String place : info.nearby) detailBullet(panel, place);
            }
            if (!android.text.TextUtils.isEmpty(info.contactPhone)) detailText(panel,"Liên hệ: " + info.contactPhone,false);
            if (!android.text.TextUtils.isEmpty(info.sourceCheckedAt))
                detailText(panel,"Nguồn dữ liệu được đối chiếu: " + info.sourceCheckedAt,false);
        }
        panel.setVisibility(panel.getChildCount() > 0 ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    private void renderRooms(CatalogItem service) {
        if (roomRows == null) return;
        roomRows.removeAllViews();
        ServiceInfo info = service.currentData;
        List<ServiceInfo.Room> rooms = info == null ? java.util.Collections.emptyList() : info.roomList();
        ServiceInfo.Room selected = service.roomById(selectedRoomId);
        if (selected == null || !selected.bookable()) selectedRoomId = null;
        Long minPrice = null;
        int shown = 0;
        for (ServiceInfo.Room room : rooms) {
            if (room == null) continue;
            if (room.bookable() && (minPrice == null || room.nightlyPrice() < minPrice)) minPrice = room.nightlyPrice();
            if (!roomAmenityFilter.isEmpty() && (room.amenities == null || !room.amenities.contains(roomAmenityFilter))) continue;
            shown++;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(0, dp(16), 0, dp(14));
            card.setBackgroundResource(android.R.color.transparent);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(9);
            roomRows.addView(card, lp);
            if (room.images != null && !room.images.isEmpty() && room.images.get(0) != null) {
                android.widget.ImageView image = new android.widget.ImageView(this);
                image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                card.addView(image,new LinearLayout.LayoutParams(-1,dp(124)));
                Glide.with(this).load(com.greensteps.mobile.config.AppConfig.resolveImageUrl(room.images.get(0)))
                        .centerCrop().placeholder(R.drawable.bg_image_placeholder).error(R.drawable.bg_image_placeholder).into(image);
            }
            detailText(card, FormatUtils.safeText(room.name,"Loại phòng"), true);
            String meta = room.capacity() > 0 ? room.capacity() + " khách/phòng" : "Chưa rõ sức chứa";
            if (room.area != null && room.area.isJsonPrimitive() && room.area.getAsJsonPrimitive().isNumber())
                meta += " · " + room.area.getAsString() + " m²";
            if (!android.text.TextUtils.isEmpty(room.beds)) meta += " · " + room.beds;
            detailText(card, meta, false);
            if (room.nightlyPrice() != null) detailText(card, FormatUtils.money(room.nightlyPrice()) + " / đêm", true);
            else detailText(card, "Chưa xác nhận giá phòng", false);
            if (room.available() > 0) detailText(card,"Số phòng công bố: " + room.available(),false);
            else detailText(card,"Chưa có số lượng phòng để đặt",false);
            if (room.amenities != null) for (String amenity : room.amenities) detailBullet(card,amenity);
            if (room.policies != null) for (String policy : room.policies) detailBullet(card,policy);
            var choose = new com.google.android.material.button.MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            boolean current = room.id != null && room.id.equals(selectedRoomId);
            choose.setText(current ? "Đã chọn" : room.bookable() ? "Chọn phòng" : "Chưa mở đặt phòng");
            choose.setEnabled(!current && room.bookable() && service.canBook() && item.canBook());
            card.addView(choose,new LinearLayout.LayoutParams(-1, -2));
            choose.setOnClickListener(v -> {
                selectedRoomId = room.id;
                renderRooms(service);
            });
        }
        if (shown == 0) detailText(roomRows, rooms.isEmpty() ? "Chưa có dữ liệu phòng được cơ sở xác nhận."
                : "Không có loại phòng khớp tiện nghi đã chọn.",false);
        selected = service.roomById(selectedRoomId);
        boolean canSelect = minPrice != null && service.canBook() && item.canBook();
        binding.btnBookNow.setEnabled(canSelect);
        binding.btnBookNow.setText(!canSelect ? "Chưa mở đặt phòng" : selected == null ? "Chọn phòng" : "Đặt phòng");
        binding.detailPriceLabel.setText(selected == null ? "Giá từ / đêm" : "Giá phòng / đêm");
        Long nightly = selected == null ? minPrice : selected.nightlyPrice();
        binding.tvDetailPrice.setText(nightly == null ? "Liên hệ" : FormatUtils.money(nightly));
    }

    private void detailHeading(LinearLayout panel, String heading) {
        var title = detailText(panel, heading, true);
        if (title != null) {
            title.setTextSize(20);
            title.setPadding(0,dp(24),0,dp(8));
        }
    }

    private android.widget.TextView detailText(LinearLayout panel, String value, boolean strong) {
        if (value == null || value.trim().isEmpty()) return null;
        android.widget.TextView text = new android.widget.TextView(this);
        text.setText(value);
        text.setTextSize(strong ? 16 : 14f);
        text.setTextColor(getColor(strong ? R.color.gs_text_primary : R.color.gs_text_secondary));
        if (strong) text.setTypeface(text.getTypeface(), android.graphics.Typeface.BOLD);
        text.setPadding(0,dp(4),0,dp(4));
        text.setLineSpacing(dp(2),1f);
        panel.addView(text,new LinearLayout.LayoutParams(-1,-2));
        return text;
    }
    private void detailBullet(LinearLayout panel, String value) {
        if (value != null && !value.trim().isEmpty()) detailText(panel,"• " + value,false);
    }

    private boolean expanded;
    private void showDescription(CatalogItem detail) {
        if (isDestroyed() || isFinishing()) return;
        binding.tvDetailDesc.setText(buildFullDescription(detail));
        binding.tvDetailDesc.setEllipsize(android.text.TextUtils.TruncateAt.END);
        binding.tvDetailDesc.setMaxLines(expanded ? Integer.MAX_VALUE : 6);
        binding.tvDetailDesc.post(() -> {
            android.text.Layout lines = binding.tvDetailDesc.getLayout();
            if (lines == null || lines.getLineCount() == 0) return;
            binding.expandInfo.setVisibility(expanded || lines.getEllipsisCount(lines.getLineCount()-1) > 0
                    ? android.view.View.VISIBLE : android.view.View.GONE);
        });
        binding.expandInfo.setOnClickListener(v -> {
            expanded = !expanded;
            binding.tvDetailDesc.setMaxLines(expanded ? Integer.MAX_VALUE : 6);
            binding.expandInfo.setText(expanded ? "Thu gọn" : "Xem thêm");
        });
    }

    private String buildFullDescription(CatalogItem it) {
        StringBuilder sb = new StringBuilder();
        sb.append(FormatUtils.safeText(it.description,
                "Chưa có mô tả chi tiết."));
        if (it.highlights != null && !it.highlights.isEmpty()) {
            sb.append("\n\nĐiểm nổi bật:");
            for (String h : it.highlights) {
                sb.append("\n• ").append(h);
            }
        }
        return sb.toString();
    }

    private void refreshFavorite() {
        if (item.id == null) return;
        if (!sessionManager.isLoggedIn()) {
            setFavorite(new com.greensteps.mobile.data.local.GuestFavorites(this).contains(item));
            return;
        }
        binding.btnFavorite.setEnabled(false);
        FavoriteCatalog.load(this, list -> {
            if (isDestroyed()) return;
            binding.btnFavorite.setEnabled(true);
            if (list == null) return;
            String type = item.isTour ? "tour" : "service";
            boolean saved = false;
            for (CustomerModels.FavoriteItem entry : list)
                if (type.equals(entry.type) && item.id.equals(entry.targetId)) saved = true;
            setFavorite(saved);
        });
    }

    private void setFavorite(boolean saved) {
        isFavorite = saved;
        binding.btnFavorite.setContentDescription(saved ? "Bỏ yêu thích" : "Lưu vào yêu thích");
        binding.btnFavorite.setImageResource(saved ? R.drawable.ic_favorite_filled : R.drawable.ic_favorite_border);
    }

    private Runnable afterLogin;
    private final androidx.activity.result.ActivityResultLauncher<Intent> login =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                Runnable next = afterLogin;
                afterLogin = null;
                if (next != null && result.getResultCode() == RESULT_OK && sessionManager.isLoggedIn()) next.run();
            });

    private void toggleFavorite() {
        if (!sessionManager.isLoggedIn()) {
            var store = new com.greensteps.mobile.data.local.GuestFavorites(this);
            boolean remove = store.contains(item);
            boolean ok = remove ? store.remove(com.greensteps.mobile.data.local.GuestFavorites.typeOf(item),item.id) : store.save(item);
            if (ok) { setFavorite(!remove); Motion.acknowledge(binding.btnFavorite); }
            else Toast.makeText(this,"Chưa cập nhật được yêu thích.",Toast.LENGTH_SHORT).show();
            return;
        }
        if (item.id == null) return;
        String type = item.isTour ? "tour" : "service";
        Map<String, Object> body = new HashMap<>();
        body.put("title", item.getDisplayTitle());
        body.put("destination", item.destination != null ? item.destination : "");
        Call<BookingModels.BasicResponse> request = isFavorite
                ? ApiClient.get(this).removeFavorite(type, item.id)
                : ApiClient.get(this).saveFavorite(type, item.id, body);
        binding.btnFavorite.setEnabled(false);
        request.enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                             @NonNull Response<BookingModels.BasicResponse> response) {
                binding.btnFavorite.setEnabled(true);
                if (response.isSuccessful() && response.body() != null && response.body().success) {
                    setFavorite(!isFavorite);
                    Motion.acknowledge(binding.btnFavorite);
                } else {
                    Toast.makeText(ServiceDetailActivity.this, "Không cập nhật được mục yêu thích.", Toast.LENGTH_SHORT).show();
                }
            }
            @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
                binding.btnFavorite.setEnabled(true);
                Toast.makeText(ServiceDetailActivity.this, "Kiểm tra kết nối và thử lại.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private int reviewVersion;
    private int reviewFilter, reviewOrder;
    private List<CustomerModels.ReviewItem> loadedReviews = java.util.Collections.emptyList();
    private void renderFilteredReviews() {
        var visible = new java.util.ArrayList<>(loadedReviews);
        if (reviewFilter > 0) visible.removeIf(r -> r.rating == null || r.rating != reviewFilter);
        switch (reviewOrder) {
            case 1 -> visible.sort(java.util.Comparator.comparingInt((CustomerModels.ReviewItem r) -> r.likesCount).reversed());
            case 2 -> visible.sort(java.util.Comparator.comparingInt((CustomerModels.ReviewItem r) -> r.rating == null ? 0 : r.rating).reversed());
            default -> visible.sort(java.util.Comparator.comparing((CustomerModels.ReviewItem r) -> r.createdAt == null ? "" : r.createdAt).reversed());
        }
        binding.reviewRows.removeAllViews();
        addReviews(visible,0);
    }
    private void loadReviews() {
        int version = ++reviewVersion;
        binding.reviewRows.setMinimumHeight(0);
        binding.reviewFilters.removeAllViews();
        binding.btnReviewSort.setVisibility(android.view.View.GONE);
        reviewFilter=0;
        binding.tvReviewsSummary.setOnClickListener(null);
        binding.tvReviewsSummary.setText(R.string.ui_tv_reviews_summary);
        binding.reviewRows.removeAllViews();
        Call<List<CustomerModels.ReviewItem>> call = item.isTour
                ? ApiClient.get(this).getTourReviews(item.id)
                : ApiClient.get(this).getServiceReviews(item.id);
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<CustomerModels.ReviewItem>> call,
                                   @NonNull Response<List<CustomerModels.ReviewItem>> response) {
                if (version != reviewVersion || isDestroyed() || isFinishing()) return;
                if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                    List<CustomerModels.ReviewItem> reviews = new java.util.ArrayList<>(response.body());
                    reviews.removeIf(r -> r == null || (r.getBody().trim().isEmpty()
                            && (r.rating == null || r.rating < 1 || r.rating > 5)));
                    showReviewSummary(reviews);
                } else if (response.isSuccessful()) {
                    binding.tvReviewsSummary.setText("Chưa có đánh giá nào. Hãy là người đầu tiên chia sẻ trải nghiệm.");
                } else retryReviews();
            }

            @Override
            public void onFailure(@NonNull Call<List<CustomerModels.ReviewItem>> call, @NonNull Throwable t) {
                if (version == reviewVersion && !isDestroyed() && !isFinishing()) retryReviews();
            }
        });
    }

    private void jumpTo(android.view.View target) {
        android.graphics.Rect area = new android.graphics.Rect();
        target.getDrawingRect(area);
        binding.detailScroll.offsetDescendantRectToMyCoords(target, area);
        int y = Math.max(0, area.top - Math.max(dp(56), binding.miniHeader.getHeight()) - dp(6));
        if (Motion.enabled()) binding.detailScroll.smoothScrollTo(0,y);
        else binding.detailScroll.scrollTo(0,y);
    }

    private void retryReviews() {
        binding.tvReviewsSummary.setText("Không tải được đánh giá. Chạm để thử lại.");
        binding.tvReviewsSummary.setMinHeight(dp(48));
        binding.tvReviewsSummary.setOnClickListener(v -> loadReviews());
    }

    private void showReviewSummary(List<CustomerModels.ReviewItem> reviews) {
        loadedReviews = reviews;
        binding.btnReviewSort.setVisibility(reviews.size() > 1 ? android.view.View.VISIBLE : android.view.View.GONE);
        String[] labels={"Mới nhất","Nhiều lượt thích","Điểm cao nhất"};
        binding.btnReviewSort.setText("Sắp xếp: "+labels[reviewOrder]);
        binding.btnReviewSort.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Sắp xếp đánh giá").setSingleChoiceItems(labels,reviewOrder,(dialog,index)->{
                reviewOrder=index; binding.btnReviewSort.setText("Sắp xếp: "+labels[index]);
                renderFilteredReviews(); dialog.dismiss();
            }).setNegativeButton("Hủy",null).show());
        ReviewStats stats = new ReviewStats(reviews);
        if (stats.rated() > 0) {
            String average = "★ " + stats.average() + "/5";
            binding.detailRating.setText(average + " · " + stats.rated() + " lượt  ›");
            binding.detailRating.setContentDescription("Điểm từ " + stats.rated() + " lượt chấm, " + average + ", xem nhận xét");
            binding.detailRating.setOnClickListener(v -> jumpTo((android.view.View) binding.btnWriteReview.getParent()));
            binding.detailRating.setVisibility(android.view.View.VISIBLE);
            String summary = average + " từ " + stats.rated() + " lượt chấm công khai";
            if (item.rating != null && item.rating > 0 && item.rating <= 5)
                summary += String.format(Locale.forLanguageTag("vi-VN"), "\nĐiểm trên danh mục  %.1f/5", item.rating);
            binding.tvReviewsSummary.setText(summary);
        } else binding.tvReviewsSummary.setText(reviews.isEmpty() ? "Chưa có đánh giá." : reviews.size() + " nhận xét");
        if (stats.canFilter(reviews.size())) {
            for (int index : new int[]{0,5,4,3,2,1}) {
                if (index > 0 && (stats.count(index) == 0 || stats.count(index) == reviews.size())) continue;
                var chip = new com.google.android.material.chip.Chip(this);
                chip.setId(android.view.View.generateViewId());
                chip.setCheckable(true);
                chip.setText(index == 0 ? "Tất cả" : index + " ★ (" + stats.count(index) + ")");
                chip.setContentDescription(index == 0 ? "Tất cả nhận xét" : index + " sao, " + stats.count(index) + " nhận xét");
                binding.reviewFilters.addView(chip);
                chip.setChecked(index == 0);
                chip.setOnCheckedChangeListener((button, checked) -> {
                    if (!checked) return;
                    var visible = new java.util.ArrayList<>(reviews);
                    if (index > 0) visible.removeIf(r -> r.rating == null || r.rating != index);
                    // Reserve only the portion already visible so short results don't move the controls.
                    var area = new android.graphics.Rect();
                    binding.reviewRows.getDrawingRect(area);
                    binding.detailScroll.offsetDescendantRectToMyCoords(binding.reviewRows, area);
                    int remaining = binding.detailScroll.getScrollY() + binding.detailScroll.getHeight() - area.top;
                    binding.reviewRows.setMinimumHeight(index == 0 ? 0 : Math.max(0, remaining));
                    reviewFilter=index;
                    renderFilteredReviews();
                    Motion.rise(binding.reviewRows);
                });
            }
        }
        renderFilteredReviews();
    }

    private void addReviews(List<CustomerModels.ReviewItem> reviews, int start) {
        int end = Math.min(start + 5, reviews.size());
        for (int i = start; i < end; i++) {
            var review = reviews.get(i);
            var row = new android.widget.LinearLayout(this);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            var body = new android.widget.TextView(this);
            var message = new android.text.SpannableStringBuilder(review.getAuthor());
            message.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),0,message.length(),33);
            if (review.rating != null && review.rating > 0 && review.rating <= 5) {
                int offset = message.length();
                message.append("   ★ ").append(String.valueOf(review.rating)).append("/5");
                message.setSpan(new android.text.style.ForegroundColorSpan(getColor(R.color.gs_primary)),offset,message.length(),33);
            }
            if (!review.getBody().trim().isEmpty()) message.append("\n").append(review.getBody().trim());
            body.setText(message);
            body.setTextSize(15);
            body.setLineSpacing(dp(4),1);
            body.setTextColor(getColor(R.color.gs_text_primary));
            body.setPadding(dp(10),dp(14),dp(6),dp(14));
            row.addView(body,new android.widget.LinearLayout.LayoutParams(0,-2,1));
            if (review.id != null && !review.id.trim().isEmpty()) {
                var report = new android.widget.TextView(this);
                report.setText("Báo cáo");
                report.setContentDescription("Báo cáo đánh giá của " + review.getAuthor());
                report.setTextSize(13);
                report.setGravity(android.view.Gravity.CENTER);
                report.setMinHeight(dp(48));
                report.setMinWidth(dp(74));
                report.setTextColor(getColor(R.color.gs_text_secondary));
                report.setOnClickListener(v -> confirmReport(review));
                row.addView(report);
            }
            if (i > 0) { android.view.View rule = new android.view.View(this); rule.setBackgroundColor(getColor(R.color.gs_border_hairline)); binding.reviewRows.addView(rule,new LinearLayout.LayoutParams(-1,dp(1))); }
            binding.reviewRows.addView(row);
            if (review.id != null && !review.id.trim().isEmpty()) {
                var actions = new LinearLayout(this);
                var like = new android.widget.Button(this);
                like.setText("Thích ("+review.likesCount+")");
                like.setAllCaps(false);
                var liked = getSharedPreferences("liked_reviews",MODE_PRIVATE);
                like.setEnabled(!liked.getBoolean(review.id,false));
                like.setOnClickListener(v -> {
                    like.setEnabled(false);
                    ApiClient.get(this).likeReview(review.id).enqueue(new Callback<>() {
                        @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> c,@NonNull Response<BookingModels.BasicResponse> r) {
                            if (r.isSuccessful()) { liked.edit().putBoolean(review.id,true).apply(); loadReviews(); }
                            else like.setEnabled(true);
                        }
                        @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> c,@NonNull Throwable t) {
                            Toast.makeText(ServiceDetailActivity.this,"Chưa xác nhận lượt thích. Tải lại đánh giá.",Toast.LENGTH_SHORT).show();
                        }
                    });
                });
                var replyButton = new android.widget.Button(this);
                replyButton.setText("Trả lời"); replyButton.setAllCaps(false);
                replyButton.setOnClickListener(v -> openReviewReply(review));
                actions.addView(like,new LinearLayout.LayoutParams(0,-2,1));
                actions.addView(replyButton,new LinearLayout.LayoutParams(0,-2,1));
                binding.reviewRows.addView(actions);
            }
            showReviewReplies(review.replies,1);
        }
        if (end < reviews.size()) {
            var more = new android.widget.TextView(this);
            more.setText("Xem thêm đánh giá  ↓");
            more.setGravity(android.view.Gravity.CENTER);
            more.setMinHeight(dp(48));
            more.setTextColor(getColor(R.color.gs_primary));
            more.setOnClickListener(v -> {
                binding.reviewRows.removeView(v);
                addReviews(reviews,end);
            });
            binding.reviewRows.addView(more);
        }
    }

    private void showReviewReplies(List<CustomerModels.ReviewItem> replies,int depth) {
        if (replies==null || depth>10) return;
        for(var reply:replies) {
            if(reply==null) continue;
            var label=new android.widget.TextView(this);
            label.setText(reply.getAuthor()+": "+reply.getBody());
            label.setTextColor(getColor(R.color.gs_text_secondary));
            label.setPadding(dp(12+Math.min(4,depth)*12),dp(6),dp(12),dp(6));
            binding.reviewRows.addView(label);
            showReviewReplies(reply.replies,depth+1);
        }
    }

    private void openReviewReply(CustomerModels.ReviewItem review) {
        if(!sessionManager.isLoggedIn()){
            afterLogin=()->openReviewReply(review);
            login.launch(new Intent(this,AuthActivity.class)); return;
        }
        EditText input = new EditText(this);
        input.setHint("Nội dung phản hồi");
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Trả lời "+review.getAuthor())
            .setView(input).setNegativeButton("Hủy",null).setPositiveButton("Gửi",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String message=input.getText().toString().trim();
            if(message.isEmpty() || message.length()>5000){input.setError("Nhập 1–5.000 ký tự.");return;}
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            var request=new CustomerModels.PostReviewRequest(item.isTour?item.id:null,item.isTour?null:item.id,0,message);
            request.parentCommentId=review.id;
            Call<BookingModels.BasicResponse> call=item.isTour?ApiClient.get(this).postTourReview(request):ApiClient.get(this).postServiceReview(request);
            call.enqueue(new Callback<>() {
                @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> c,@NonNull Response<BookingModels.BasicResponse> result) {
                    if(isFinishing())return;
                    if(result.isSuccessful()){dialog.dismiss();loadReviews();}
                    else {dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);input.setError("Không gửi được phản hồi.");}
                }
                @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> c,@NonNull Throwable t){
                    if(!isFinishing()) input.setError("Chưa xác nhận phản hồi. Tải lại trước khi thử lại.");
                }
            });
        }));
        dialog.show();
    }

    private void confirmReport(CustomerModels.ReviewItem review) {
        if (review.id == null) {
            Toast.makeText(this, "Không tìm thấy mã đánh giá.", Toast.LENGTH_SHORT).show();
            return;
        }
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Báo cáo đánh giá là spam?")
                .setMessage(review.getBody())
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Báo cáo", (dialog, which) -> ApiClient.get(this).reportReview(
                        review.id, new com.greensteps.mobile.data.model.FullApiModels.ReportContentRequest("review", review.id, "spam", ""))
                        .enqueue(new Callback<>() {
                            @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                    @NonNull Response<BookingModels.BasicResponse> response) {
                                Toast.makeText(ServiceDetailActivity.this, response.isSuccessful()
                                        ? "Đã gửi báo cáo." : "Chưa gửi được báo cáo.", Toast.LENGTH_SHORT).show();
                            }
                            @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable error) {
                                Toast.makeText(ServiceDetailActivity.this, "Kiểm tra kết nối và thử lại.", Toast.LENGTH_SHORT).show();
                            }
                        })).show();
    }

    private void openWriteReviewDialog() {
        if (!sessionManager.isLoggedIn()) {
            afterLogin = this::openWriteReviewDialog;
            login.launch(new Intent(this, AuthActivity.class));
            return;
        }
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        com.greensteps.mobile.databinding.BottomSheetReviewBinding sb =
                com.greensteps.mobile.databinding.BottomSheetReviewBinding.inflate(getLayoutInflater());
        sheet.setContentView(sb.getRoot());

        sb.btnSubmitReview.setOnClickListener(v -> {
            int rating = Math.round(sb.rating.getRating());
            if (rating < 1) {
                Toast.makeText(this, "Chọn số sao trước khi gửi.", Toast.LENGTH_SHORT).show();
                return;
            }
            String comment = sb.etReviewComment.getText() == null ? "" : sb.etReviewComment.getText().toString().trim();
            if (comment.isEmpty()) { sb.etReviewComment.setError("Nhập nhận xét của bạn"); return; }
            if (comment.length() > 5000) { sb.etReviewComment.setError("Nhận xét tối đa 5.000 ký tự."); return; }
            sb.btnSubmitReview.setEnabled(false);

            CustomerModels.PostReviewRequest req = item.isTour
                    ? new CustomerModels.PostReviewRequest(item.id, null, rating, comment)
                    : new CustomerModels.PostReviewRequest(null, item.id, rating, comment);
            Call<BookingModels.BasicResponse> call = item.isTour
                    ? ApiClient.get(this).postTourReview(req)
                    : ApiClient.get(this).postServiceReview(req);
            call.enqueue(new Callback<>() {
                @Override
                public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                    if (isFinishing() || isDestroyed()) return;
                    if (response.isSuccessful()) sheet.dismiss();
                    else sb.btnSubmitReview.setEnabled(true);
                    Toast.makeText(ServiceDetailActivity.this,
                            response.isSuccessful() ? "Đã gửi đánh giá!" : "Không gửi được đánh giá.", Toast.LENGTH_SHORT).show();
                    if (response.isSuccessful()) loadReviews();
                }

                @Override
                public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
                    sb.btnSubmitReview.setEnabled(true);
                    sb.etReviewComment.setError("Chưa xác nhận được. Kiểm tra danh sách trước khi gửi lại.");
                }
            });
        });
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        sheet.show();
    }

    private void setupMap(CatalogItem item) {
        pendingDetailMap = item;
        // Do not start the map SDK while the hero/shared-element transition is running.
        binding.mapView.post(this::showDetailMapWhenVisible);
    }

    private void showDetailMapWhenVisible() {
        if (pendingDetailMap == null || isFinishing() || isDestroyed()) return;
        android.graphics.Rect visible = new android.graphics.Rect();
        if (!binding.mapView.getGlobalVisibleRect(visible) || visible.height() < dp(32)) return;
        CatalogItem requested = pendingDetailMap;
        pendingDetailMap = null;
        renderDetailMap(requested);
    }

    private void renderDetailMap(CatalogItem item) {
        if (googleMaps == null) {
            binding.mapView.setTileSource(EsriTileSource.create());
            binding.mapView.setMultiTouchControls(true);
            googleMaps = new GoogleMapsRenderer(this, binding.mapView, 4, 0, 0);
        }
        binding.mapView.getOverlays().clear();
        googleMaps.clear();
        List<GoogleMapsRenderer.Pin> pins = new java.util.ArrayList<>();
        GeoPoint point = validPoint(item.actualLatitude(), item.actualLongitude());
        if (point != null) pins.add(new GoogleMapsRenderer.Pin(point, item.getDisplayTitle(), null, null));
        if (item instanceof TourDetail) {
            var days = ((TourDetail)item).data;
            if (days != null && days.isJsonArray()) for (var day : days.getAsJsonArray()) {
                if (!day.isJsonArray()) continue;
                for (var activity : day.getAsJsonArray()) {
                    if (!activity.isJsonObject()) continue;
                    try {
                        var object = activity.getAsJsonObject();
                        var lat = object.has("lat") ? object.get("lat") : object.get("latitude");
                        var lng = object.has("lng") ? object.get("lng") : object.get("longitude");
                        GeoPoint stop = validPoint(lat == null || lat.isJsonNull() ? null : lat.getAsDouble(),
                                lng == null || lng.isJsonNull() ? null : lng.getAsDouble());
                        if (stop == null) continue;
                        var title = object.has("name") ? object.get("name") : object.get("title");
                        String label = title == null || title.isJsonNull() ? item.getDisplayTitle() : title.getAsString();
                        pins.add(new GoogleMapsRenderer.Pin(stop, label, null, null));
                    } catch (RuntimeException ignored) {}
                }
            }
        }
        boolean exact = !pins.isEmpty();
        if (!exact) {
            point = resolveDestinationPoint(item.destination);
            if (point != null) pins.add(new GoogleMapsRenderer.Pin(point,
                    getString(R.string.area_hint,item.destination), null, null));
        }
        android.view.View parent = (android.view.View) binding.mapView.getParent();
        if (pins.isEmpty()) {
            binding.mapTitle.setVisibility(android.view.View.GONE);
            parent.setVisibility(android.view.View.GONE);
            return;
        }
        binding.mapTitle.setVisibility(android.view.View.VISIBLE);
        parent.setVisibility(android.view.View.VISIBLE);
        binding.mapTitle.setText(exact ? "Vị trí và điểm đến" : getString(R.string.area_hint,item.destination));
        List<GeoPoint> points = new java.util.ArrayList<>();
        for (GoogleMapsRenderer.Pin pin : pins) {
            Marker marker = new Marker(binding.mapView);
            marker.setPosition(pin.point);
            marker.setTitle(pin.title);
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            binding.mapView.getOverlays().add(marker);
            points.add(pin.point);
        }
        var center = points.get(0);
        float zoom = exact ? 15f : 12.5f;
        binding.mapView.getController().setZoom(zoom);
        binding.mapView.getController().setCenter(center);
        googleMaps.initialCamera(center, zoom);
        googleMaps.setPins(pins);
        if (points.size() > 1) binding.mapView.post(() -> {
            if (isDestroyed()) return;
            var bounds = org.osmdroid.util.BoundingBox.fromGeoPoints(points);
            if (bounds.getLatNorth() > bounds.getLatSouth() && bounds.getLonEast() > bounds.getLonWest()) {
                binding.mapView.zoomToBoundingBox(bounds, false, 24, 16.3, null);
                googleMaps.bounds(points, 24, false, 16.3f);
            }
        });
        googleMaps.start();
        binding.mapView.invalidate();
    }

    private GeoPoint validPoint(Double lat, Double lng) {
        if (lat == null || lng == null || !Double.isFinite(lat) || !Double.isFinite(lng)
                || Math.abs(lat) > 90 || Math.abs(lng) > 180 || (lat == 0 && lng == 0)) return null;
        return new GeoPoint(lat, lng);
    }

    private GeoPoint resolveDestinationPoint(String destination) {
        String d = destination == null ? "" : destination.toLowerCase(Locale.ROOT);
        if (d.contains("đà lạt") || d.contains("da lat")) return new GeoPoint(11.9404, 108.4583);
        if (d.contains("hội an") || d.contains("hoi an")) return new GeoPoint(15.8801, 108.3380);
        if (d.contains("đà nẵng") || d.contains("da nang")) return new GeoPoint(16.0544, 108.2022);
        if (d.contains("phú yên") || d.contains("phu yen")) return new GeoPoint(13.0955, 109.3209);
        if (d.contains("hà nội") || d.contains("ha noi")) return new GeoPoint(21.0285, 105.8542);
        if (d.contains("hồ chí minh") || d.contains("sài gòn")) return new GeoPoint(10.8231, 106.6297);
        return null;
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (googleMaps != null) googleMaps.lowMemory();
    }

    @Override
    protected void onResume() {
        super.onResume();
        binding.mapView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        binding.mapView.onPause();
    }
}
