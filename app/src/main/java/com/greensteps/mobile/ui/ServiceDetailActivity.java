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
import com.greensteps.mobile.data.model.TourDetail;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityServiceDetailBinding;
import com.greensteps.mobile.util.FormatUtils;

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
            int height = binding.ivHero.getHeight();
            if (height <= 0) return;
            if (Motion.enabled()) binding.ivHero.setTranslationY(Math.min(height,y) * .25f);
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
            String label = String.format(Locale.getDefault(), "★ %.1f / 5", item.rating);
            if (item.reviewsCount != null && item.reviewsCount > 0) label += "   ·   " + item.reviewsCount + " đánh giá";
            binding.detailRating.setText(label);
            binding.detailRating.setVisibility(android.view.View.VISIBLE);
        }
        if (Boolean.FALSE.equals(item.bookingEnabled)) {
            binding.btnBookNow.setText("Tạm ngừng đặt");
            binding.btnBookNow.setEnabled(false);
        }
        showDescription(item);
        binding.cancelPolicy.setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Hủy và hoàn tiền")
                .setMessage("Đơn có cọc tạm giữ được hoàn cọc về ví khi hủy trước ít nhất 3 ngày. Hủy muộn sẽ mất cọc. Yêu cầu hoàn tiền riêng cần được xét duyệt.")
                .setPositiveButton("Đóng",null).setNeutralButton("Trợ giúp",(d,w) -> startActivity(new Intent(this, HelpCenterActivity.class))).show());
        binding.tvDetailPrice.setText(FormatUtils.formatVnd(item.getPriceValue()));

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

        binding.btnBookNow.setOnClickListener(v -> {
            if (!sessionManager.isLoggedIn()) {
                afterLogin = () -> binding.btnBookNow.performClick();
                login.launch(new Intent(this, AuthActivity.class));
                return;
            }
            Intent checkout = new Intent(this, BookingCheckoutActivity.class);
            checkout.putExtra("item", item);
            startActivity(checkout);
        });
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private void showTour(TourDetail tour) {
        if (isDestroyed() || isFinishing()) return;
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
                android.widget.LinearLayout.LayoutParams size = new android.widget.LinearLayout.LayoutParams(dp(80),dp(60));
                size.setMarginEnd(dp(8));
                thumb.setLayoutParams(size);
                thumb.setContentDescription(getString(R.string.photo_number, i + 1, photos.size()));
                thumb.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
                thumb.setOnClickListener(v -> choosePhoto(photos, index));
                binding.photos.addView(thumb);
                Glide.with(thumb).load(photos.get(i)).transform(new CenterCrop(),new RoundedCorners(dp(10)))
                        .error(R.drawable.bg_image_placeholder).into(thumb);
            }
            choosePhoto(photos,0);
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
        var schedule = tour.schedule();
        if (schedule.isEmpty()) return;
        binding.timeline.setVisibility(android.view.View.VISIBLE);
        line(getString(R.string.tour_schedule), 20, true);
        if (!android.text.TextUtils.isEmpty(tour.editorialItineraryNotice)) line(tour.editorialItineraryNotice, 13, false);
        for (var day : schedule.entrySet()) {
            android.widget.TextView header = line("", 15, true);
            header.setMinHeight(dp(48));
            header.setGravity(android.view.Gravity.CENTER_VERTICAL);
            header.setBackgroundResource(R.drawable.gs_mist);
            header.setPaddingRelative(dp(12),0,dp(12),0);
            android.widget.LinearLayout stops = new android.widget.LinearLayout(this);
            stops.setOrientation(android.widget.LinearLayout.VERTICAL);
            binding.timeline.addView(stops);
            for (String title : day.getValue()) {
                android.widget.TextView row = new android.widget.TextView(this);
                row.setText(getString(R.string.tour_stop, title));
                row.setTextColor(androidx.core.content.ContextCompat.getColor(this,R.color.gs_text_primary));
                row.setTextSize(14);
                row.setPaddingRelative(dp(12),dp(10),dp(8),dp(10));
                stops.addView(row);
            }
            header.setOnClickListener(v -> {
                boolean open = stops.getVisibility() != android.view.View.VISIBLE;
                stops.setVisibility(open ? android.view.View.VISIBLE : android.view.View.GONE);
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
        PhotoViewer.attach(binding.ivHero,url);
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
                        showDescription(response.body());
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
        if (!sessionManager.isLoggedIn() || item.id == null) return;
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
            afterLogin = this::toggleFavorite;
            login.launch(new Intent(this, AuthActivity.class));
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

    private void loadReviews() {
        Call<List<CustomerModels.ReviewItem>> call = item.isTour
                ? ApiClient.get(this).getTourReviews(item.id)
                : ApiClient.get(this).getServiceReviews(item.id);
        call.enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<CustomerModels.ReviewItem>> call,
                                   @NonNull Response<List<CustomerModels.ReviewItem>> response) {
                if (response.isSuccessful() && response.body() != null && !response.body().isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    int limit = Math.min(5, response.body().size());
                    for (int i = 0; i < limit; i++) {
                        CustomerModels.ReviewItem r = response.body().get(i);
                        sb.append(r.getAuthor());
                        if (r.rating != null && r.rating >= 1 && r.rating <= 5) sb.append(" (").append(r.rating).append("/5)");
                        sb.append(": ").append(r.getBody());
                        if (i < limit - 1) sb.append("\n\n");
                    }
                    binding.tvReviewsSummary.setText(sb.toString());
                    List<CustomerModels.ReviewItem> reviews = response.body().subList(0, limit);
                    binding.tvReviewsSummary.setOnLongClickListener(v -> {
                        String[] labels = new String[reviews.size()];
                        for (int j = 0; j < labels.length; j++) {
                            CustomerModels.ReviewItem row = reviews.get(j);
                            labels[j] = row.getAuthor() + " • " + row.getBody();
                        }
                        new com.google.android.material.dialog.MaterialAlertDialogBuilder(ServiceDetailActivity.this)
                                .setTitle("Chọn đánh giá cần báo cáo")
                                .setItems(labels, (dialog, which) -> confirmReport(reviews.get(which)))
                                .setNegativeButton("Hủy", null).show();
                        return true;
                    });
                } else {
                    binding.tvReviewsSummary.setText("Chưa có đánh giá nào. Hãy là người đầu tiên chia sẻ trải nghiệm.");
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<CustomerModels.ReviewItem>> call, @NonNull Throwable t) {
                binding.tvReviewsSummary.setText("Không tải được đánh giá lúc này.");
            }
        });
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
                    if (response.isSuccessful()) sheet.dismiss();
                    else sb.btnSubmitReview.setEnabled(true);
                    Toast.makeText(ServiceDetailActivity.this,
                            response.isSuccessful() ? "Đã gửi đánh giá!" : "Không gửi được đánh giá.", Toast.LENGTH_SHORT).show();
                    if (response.isSuccessful()) loadReviews();
                }

                @Override
                public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
                    sb.btnSubmitReview.setEnabled(true);
                }
            });
        });
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        sheet.show();
    }

    private void setupMap(CatalogItem item) {
        binding.mapView.setTileSource(EsriTileSource.create());
        binding.mapView.setMultiTouchControls(true);

        GeoPoint point = resolveDestinationPoint(item.destination);
        if (point == null) {
            binding.mapTitle.setVisibility(android.view.View.GONE);
            ((android.view.View) binding.mapView.getParent()).setVisibility(android.view.View.GONE);
            return;
        }
        binding.mapView.getController().setZoom(12.5);
        binding.mapView.getController().setCenter(point);

        binding.mapTitle.setText(getString(R.string.area_hint,item.destination));
        Marker marker = new Marker(binding.mapView);
        marker.setPosition(point);
        marker.setTitle(getString(R.string.area_hint,item.destination));
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        binding.mapView.getOverlays().add(marker);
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
