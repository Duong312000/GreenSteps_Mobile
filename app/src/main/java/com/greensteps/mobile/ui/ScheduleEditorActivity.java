package com.greensteps.mobile.ui;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.ItemTouchHelper;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityScheduleEditorBinding;
import com.greensteps.mobile.databinding.BottomSheetAddStopBinding;
import com.greensteps.mobile.databinding.ItemScheduleStopBinding;
import com.greensteps.mobile.util.EsriTileSource;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;
import com.greensteps.mobile.util.MapMarkerHelper;

import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ScheduleEditorActivity extends AppCompatActivity {

    static class StopItem {
        int dayNumber = 1;
        String day = "Ngày 1";
        String time = "09:00";
        String title = "Điểm tham quan";
        String location = "Điểm đến xanh";
        final Map<String, Object> metadata = new HashMap<>();
        double cost = 0;
        Double carbon;
        Double lat;
        Double lng;
    }

    private ActivityScheduleEditorBinding binding;
    private String itineraryId;
    private String currentTitle = "Lịch trình du lịch";
    private String currentDestination = "Đà Lạt";
    private int totalDays = 1;
    private boolean mapMode = false;
    private boolean loaded;
    private boolean saving;
    private boolean dirty;
    private int routeVersion;
    private int detailVersion;
    private boolean returningFromWeb;
    private boolean paid;
    private int locatingStopIndex = -1;
    private String activeMapCategory = "all";

    private final List<StopItem> stops = new ArrayList<>();
    private final List<FullApiModels.MapPlaceItem> popularPlaces = new ArrayList<>();
    private final List<FullApiModels.MapPlaceItem> searchPins = new ArrayList<>();
    private RecyclerView.Adapter<StopVH> stopAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().setUserAgentValue(getPackageName());

        binding = ActivityScheduleEditorBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        itineraryId = getIntent().getStringExtra("id");
        String title = getIntent().getStringExtra("title");
        if (title != null && !title.isEmpty()) currentTitle = title;
        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvSchedTitle.setText(currentTitle);

        // Use Esri World Street Map (no OSM block / no API key watermark)
        binding.mapSchedule.setTileSource(EsriTileSource.create());
        binding.mapSchedule.setMultiTouchControls(true);
        binding.mapSchedule.getController().setZoom(13.0);
        binding.mapSchedule.getController().setCenter(new GeoPoint(11.9404, 108.4583));

        setupMapOverlayControls();

        stopAdapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public StopVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new StopVH(ItemScheduleStopBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull StopVH holder, int position) {
                StopItem s = stops.get(position);
                holder.b.tvStopIndex.setText(String.valueOf(position + 1));
                holder.b.tvStopTimeDay.setText(FormatUtils.safeText(s.day, "Ngày 1")
                        + (s.time != null && !s.time.isEmpty() ? " • " + s.time : ""));
                holder.b.tvStopTitle.setText(FormatUtils.safeText(s.title, "Hoạt động #" + (position + 1)));
                holder.b.tvStopMeta.setText(FormatUtils.safeText(s.location, "Điểm đến xanh")
                        + " • " + FormatUtils.formatVnd(s.cost));
                holder.b.btnStopDelete.setOnClickListener(v -> removeStopAndSave(holder.getBindingAdapterPosition()));
                holder.itemView.setOnClickListener(v -> {
                    int current = holder.getBindingAdapterPosition();
                    if (current != RecyclerView.NO_POSITION) openStopActionSheet(current);
                });
            }

            @Override
            public int getItemCount() {
                return stops.size();
            }
        };

        binding.rvScheduleStops.setLayoutManager(new LinearLayoutManager(this));
        binding.rvScheduleStops.setAdapter(stopAdapter);
        binding.rvScheduleStops.setNestedScrollingEnabled(false);
        enableStopDrag();

        binding.btnToggleMapView.setOnClickListener(v -> toggleMapMode(!mapMode));
        binding.btnAddStop.setOnClickListener(v -> openAddStopSheet());

        binding.btnCloneSched.setOnClickListener(v -> {
            if (itineraryId == null) return;
            ApiClient.get(this).cloneItinerary(itineraryId).enqueue(new ToastCallback("Đã nhân bản lịch trình!"));
        });

        binding.btnJoinSched.setOnClickListener(v -> {
            if (itineraryId == null) return;
            ApiClient.get(this).joinItinerary(itineraryId).enqueue(new ToastCallback("Đã tham gia lịch trình!"));
        });

        binding.btnInviteCollab.setOnClickListener(v -> {
            if (itineraryId == null) return;
            String email = binding.etInviteEmail.getText() == null ? "" : binding.etInviteEmail.getText().toString().trim();
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) { binding.etInviteEmail.setError("Kiểm tra lại email người được mời."); return; }
            ApiClient.get(this).inviteCollaborator(itineraryId, new FullApiModels.InviteRequest(email))
                    .enqueue(new ToastCallback("Đã gửi lời mời cộng tác!"));
        });

        binding.btnPayScheduleWallet.setEnabled(false);
        binding.btnAddStop.setEnabled(false);
        binding.btnPayScheduleWallet.setOnClickListener(v -> {
            if (dirty || saving || !loaded || itineraryId == null) return;
            new AlertDialog.Builder(this).setTitle("Mở lịch trình trên GreenSteps?")
                    .setMessage("Chi phí trong ứng dụng là dự kiến. Xem dịch vụ, số tiền cần trả và trạng thái cọc trên trang GreenSteps. Bạn có thể cần đăng nhập lại.")
                    .setNegativeButton("Ở lại",null)
                    .setPositiveButton("Mở trang web", (d,w) -> {
                        android.net.Uri url = android.net.Uri.parse("https://greensteps-livid.vercel.app/schedule")
                                .buildUpon().appendPath(itineraryId).build();
                        try {
                            returningFromWeb = true;
                            startActivity(new Intent(Intent.ACTION_VIEW, url));
                        } catch (android.content.ActivityNotFoundException ex) {
                            returningFromWeb = false;
                            Toast.makeText(this,"Không tìm thấy trình duyệt.",Toast.LENGTH_LONG).show();
                        }
                    }).show();
        });
        loadDetail();
        loadPopularMapPlaces();
    }

    private void setupMapOverlayControls() {
        binding.btnMapSearch.setOnClickListener(v -> runMapHybridSearch());
        binding.etMapSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runMapHybridSearch();
                return true;
            }
            return false;
        });

        binding.btnClearSearchPins.setOnClickListener(v -> {
            searchPins.clear();
            binding.etMapSearch.setText("");
            binding.btnClearSearchPins.setVisibility(View.GONE);
            renderScheduleMarkersOnMap();
        });

        binding.btnCancelLocate.setOnClickListener(v -> {
            locatingStopIndex = -1;
            binding.bannerLocateMode.setVisibility(View.GONE);
        });

        binding.chipGroupMapCat.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipMapAttraction) activeMapCategory = "attraction";
            else if (id == R.id.chipMapDining) activeMapCategory = "dining";
            else if (id == R.id.chipMapCafe) activeMapCategory = "cafe";
            else if (id == R.id.chipMapLodging) activeMapCategory = "lodging";
            else if (id == R.id.chipMapTransport) activeMapCategory = "transport";
            else activeMapCategory = "all";
            renderScheduleMarkersOnMap();
        });
    }

    private void loadPopularMapPlaces() {
        ApiClient.get(this).getPopularPlaces().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                   @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    List<FullApiModels.MapPlaceItem> list = response.body().places != null
                            ? response.body().places : response.body().data;
                    if (list != null) {
                        popularPlaces.clear();
                        popularPlaces.addAll(list);
                        if (mapMode) renderScheduleMarkersOnMap();
                    }
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) { if (mapMode && !isDestroyed()) Toast.makeText(ScheduleEditorActivity.this,"Chưa tải được địa điểm gợi ý.", Toast.LENGTH_SHORT).show(); }
        });
    }

    private void runMapHybridSearch() {
        String q = binding.etMapSearch.getText() == null ? "" : binding.etMapSearch.getText().toString().trim();
        if (q.isEmpty()) {
            Toast.makeText(this, "Nhập từ khóa địa điểm hoặc đối tác xanh.", Toast.LENGTH_SHORT).show();
            return;
        }
        ApiClient.get(this).searchMapPlaces(q).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                   @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                List<FullApiModels.MapPlaceItem> hits = null;
                if (response.isSuccessful() && response.body() != null) {
                    hits = response.body().places != null ? response.body().places : response.body().data;
                }
                searchPins.clear();
                if (hits != null && !hits.isEmpty()) {
                    searchPins.addAll(hits);
                    binding.btnClearSearchPins.setText("Xóa kết quả tìm kiếm (" + searchPins.size() + " Pin)");
                    binding.btnClearSearchPins.setVisibility(View.VISIBLE);
                    FullApiModels.MapPlaceItem first = searchPins.get(0);
                    if (first.lat != null && first.lng != null) {
                        binding.mapSchedule.getController().animateTo(new GeoPoint(first.lat, first.lng));
                    }
                    renderScheduleMarkersOnMap();
                } else {
                    Toast.makeText(ScheduleEditorActivity.this, "Không tìm thấy địa điểm phù hợp.", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) {
                Toast.makeText(ScheduleEditorActivity.this, "Lỗi tìm kiếm bản đồ.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    /**
     * Web Parity Group 7: Mobile Activity Action Sheet
     * (Edit Time, Relocate on Map, Move Up/Down, Directions to Next Stop, Delete)
     */
    private void openStopActionSheet(int position) {
        if (position < 0 || position >= stops.size()) return;
        StopItem s = stops.get(position);

        List<String> actions = new ArrayList<>();
        actions.add("Xem trên bản đồ");
        actions.add("Định vị lại tọa độ trên bản đồ");
        if (position < stops.size() - 1) actions.add("Chỉ đường & Đặt xe đến điểm tiếp theo");
        actions.add("Đổi khung giờ (" + s.time + ")");
        if (position > 0 && stops.get(position - 1).dayNumber == s.dayNumber) actions.add("Đẩy lên trên");
        if (position < stops.size() - 1 && stops.get(position + 1).dayNumber == s.dayNumber) actions.add("Đẩy xuống dưới");
        actions.add("Xóa khỏi lịch trình");

        new AlertDialog.Builder(this)
                .setTitle(s.day + " • " + s.title)
                .setItems(actions.toArray(new String[0]), (dialog, which) -> {
                    String chosen = actions.get(which);
                    if (chosen.equals("Xem trên bản đồ")) {
                        toggleMapMode(true);
                        if (s.lat != null && s.lng != null) {
                            binding.mapSchedule.getController().animateTo(new GeoPoint(s.lat, s.lng));
                        }
                    } else if (chosen.equals("Định vị lại tọa độ trên bản đồ")) {
                        locatingStopIndex = position;
                        binding.bannerLocateMode.setVisibility(View.VISIBLE);
                        toggleMapMode(true);
                        Toast.makeText(this, "Chạm lên bản đồ để ghim tọa độ mới", Toast.LENGTH_SHORT).show();
                    } else if (chosen.startsWith("Chỉ đường")) {
                        openLegDirectionsDialog(position, position + 1);
                    } else if (chosen.startsWith("Đổi khung giờ")) {
                        openEditStopTimeDialog(position);
                    } else if (chosen.equals("Đẩy lên trên")) {
                        Collections.swap(stops, position, position - 1);
                        persistStopsToServer("Đã cập nhật thứ tự điểm dừng.");
                    } else if (chosen.equals("Đẩy xuống dưới")) {
                        Collections.swap(stops, position, position + 1);
                        persistStopsToServer("Đã cập nhật thứ tự điểm dừng.");
                    } else if (chosen.equals("Xóa khỏi lịch trình")) {
                        removeStopAndSave(position);
                    }
                })
                .show();
    }

    private void openEditStopTimeDialog(int position) {
        StopItem s = stops.get(position);
        pickTime(s.time, value -> {
            s.time = value;
            persistStopsToServer("Đã cập nhật giờ: " + value);
        });
    }

    private void pickTime(String old, java.util.function.Consumer<String> onTime) {
        int hour = 9, minute = 0;
        if (old != null && old.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) {
            hour = Integer.parseInt(old.substring(0,2));
            minute = Integer.parseInt(old.substring(3));
        }
        new android.app.TimePickerDialog(this, (picker,h,m) ->
                onTime.accept(String.format(java.util.Locale.ROOT,"%02d:%02d",h,m)), hour,minute,true).show();
    }

    /**
     * Web Parity Group 1: Google Maps Place Details BottomSheet (calls GET maps/places/details/{placeId})
     */
    private void openPlaceDetailSheet(FullApiModels.MapPlaceItem place, boolean isActivityStop) {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView tvName = new TextView(this);
        tvName.setText(place.getDisplayName());
        tvName.setTextSize(17);
        tvName.setTextColor(Color.parseColor("#222222"));
        tvName.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(tvName);

        TextView tvMeta = new TextView(this);
        String ratingStr = place.rating != null ? String.format(Locale.US, "%.1f ★", place.rating) : "Chưa có đánh giá";
        tvMeta.setText(ratingStr + " • " + FormatUtils.safeText(place.hours, "Chưa rõ giờ mở cửa")
                + "\n" + FormatUtils.safeText(place.address, currentDestination));
        tvMeta.setTextSize(13);
        tvMeta.setTextColor(Color.parseColor("#6B7280"));
        tvMeta.setPadding(0, 8, 0, 14);
        root.addView(tvMeta);

        if (place.placeId != null && !place.placeId.isEmpty()) {
            ApiClient.get(this).getMapPlaceDetails(place.placeId).enqueue(new Callback<>() {
                @Override
                public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                       @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                    if (response.isSuccessful() && response.body() != null && response.body().place != null) {
                        FullApiModels.MapPlaceItem det = response.body().place;
                        tvMeta.setText((det.rating != null ? det.rating + " ★" : ratingStr)
                                + " • " + FormatUtils.safeText(det.hours, "Chưa rõ giờ mở cửa")
                                + "\n" + FormatUtils.safeText(det.address, currentDestination));
                    }
                }

                @Override
                public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) { if (!isDestroyed()) Toast.makeText(ScheduleEditorActivity.this,"Không tải được thông tin địa điểm.",Toast.LENGTH_SHORT).show(); }
            });
        }

        if (!isActivityStop) {
            MaterialButton btnAdd = new MaterialButton(this);
            btnAdd.setText("+ Thêm vào lịch trình");
            btnAdd.setOnClickListener(v -> {
                StopItem st = new StopItem();
                st.dayNumber = 1;
                st.day = "Ngày 1";
                st.time = "15:00";
                st.title = place.getDisplayName();
                st.location = FormatUtils.safeText(place.address, currentDestination);
                st.lat = place.lat;
                st.lng = place.lng;
                stops.add(st);
                sheet.dismiss();
                persistStopsToServer("Đã thêm \"" + st.title + "\" vào lịch trình!");
            });
            root.addView(btnAdd);
        }

        MaterialButton btnGmaps = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnGmaps.setText("Mở trên Google Maps");
        btnGmaps.setOnClickListener(v -> {
            if (place.lat != null && place.lng != null) {
                Uri uri = Uri.parse("geo:" + place.lat + "," + place.lng + "?q=" + Uri.encode(place.getDisplayName()));
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            }
        });
        root.addView(btnGmaps);

        MaterialButton btnShare = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnShare.setText("Chia sẻ địa điểm");
        btnShare.setOnClickListener(v -> {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, place.getDisplayName() + " — " + FormatUtils.safeText(place.address, currentDestination));
            startActivity(Intent.createChooser(share, "Chia sẻ địa điểm"));
        });
        root.addView(btnShare);

        sheet.setContentView(root);
        sheet.show();
    }

    /**
     * Web Parity Group 2: Leg Directions & Pre-Booking Dialog (POST maps/routes + Google Maps Navigation + Transport)
     */
    private void openLegDirectionsDialog(int fromIdx, int toIdx) {
        if (fromIdx < 0 || toIdx >= stops.size()) return;
        StopItem a = stops.get(fromIdx);
        StopItem b = stops.get(toIdx);

        if (a.lat == null || a.lng == null || b.lat == null || b.lng == null) {
            Toast.makeText(this, "Hãy ghim cả hai điểm trên bản đồ trước khi xem đường đi.", Toast.LENGTH_LONG).show();
            return;
        }
        double lat1 = a.lat;
        double lng1 = a.lng;
        double lat2 = b.lat;
        double lng2 = b.lng;

        List<FullApiModels.LatLngPoint> pts = new ArrayList<>();
        pts.add(new FullApiModels.LatLngPoint(lat1, lng1));
        pts.add(new FullApiModels.LatLngPoint(lat2, lng2));

        ApiClient.get(this).computeMapRoute(new FullApiModels.RouteRequest(pts.get(0), pts.get(1), new ArrayList<>(), "DRIVING"))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<FullApiModels.RouteResponse> call,
                                           @NonNull Response<FullApiModels.RouteResponse> response) {
                        String summary = "Chưa có dữ liệu về quãng đường và thời gian di chuyển.";
                        if (response.isSuccessful() && response.body() != null) {
                            FullApiModels.RouteResponse r = response.body();
                            String dTxt = r.distanceText != null ? r.distanceText : String.format(Locale.US, "%.1f km", r.distanceKm);
                            String tTxt = r.durationText != null ? r.durationText : String.format(Locale.US, "%.0f phút", r.durationMin);
                            summary = "Lộ trình tối ưu: " + dTxt + " • " + tTxt;
                        }
                        showLegDialogUI(a, b, lat2, lng2, summary);
                    }

                    @Override
                    public void onFailure(@NonNull Call<FullApiModels.RouteResponse> call, @NonNull Throwable t) {
                        showLegDialogUI(a, b, lat2, lng2, "Chưa có dữ liệu về quãng đường và thời gian di chuyển.");
                    }
                });
    }

    private void showLegDialogUI(StopItem a, StopItem b, double destLat, double destLng, String summary) {
        new AlertDialog.Builder(this)
                .setTitle("Chỉ đường & Đặt xe chặng")
                .setMessage("Từ: " + a.title + "\nĐến: " + b.title + "\n\n" + summary)
                .setPositiveButton("Mở GPS Google Maps", (d, w) -> {
                    Uri nav = Uri.parse("google.navigation:q=" + destLat + "," + destLng);
                    Intent i = new Intent(Intent.ACTION_VIEW, nav);
                    startActivity(i);
                })
                .setNeutralButton("Đặt xe điện chặng này", (d, w) ->
                        startActivity(new Intent(this, TransportActivity.class)))
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void openAddStopSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        BottomSheetAddStopBinding b = BottomSheetAddStopBinding.inflate(getLayoutInflater());
        sheet.setContentView(b.getRoot());

        b.etStopDay.setText("1");
        b.etStopTime.setFocusable(false);
        b.etStopTime.setText("09:00");
        b.etStopTime.setOnClickListener(v -> pickTime(b.etStopTime.getText().toString(), b.etStopTime::setText));
        b.btnSaveNewStop.setOnClickListener(v -> {
            String name = b.etStopName.getText() == null ? "" : b.etStopName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập tên điểm dừng.", Toast.LENGTH_SHORT).show();
                return;
            }
            String dayText = b.etStopDay.getText().toString().trim();
            if (!dayText.matches("[1-9][0-9]{0,2}")) { b.etStopDay.setError("Nhập ngày hợp lệ."); return; }
            int dayNum = Integer.parseInt(dayText);
            String time = b.etStopTime.getText() == null ? "09:00" : b.etStopTime.getText().toString().trim();
            String amount = b.etStopCost.getText().toString().trim();
            if (!amount.isEmpty() && !amount.matches("[0-9]{1,12}")) {
                b.etStopCost.setError("Nhập chi phí bằng đồng, không có dấu phân cách.");
                return;
            }
            double cost = amount.isEmpty() ? 0 : Double.parseDouble(amount);

            StopItem item = new StopItem();
            item.dayNumber = dayNum;
            item.day = "Ngày " + dayNum;
            item.time = time.isEmpty() ? "09:00" : time;
            item.title = name;
            item.location = currentDestination;
            item.cost = cost;
            stops.add(item);
            if (dayNum > totalDays) totalDays = dayNum;

            sheet.dismiss();
            persistStopsToServer("Đã thêm điểm dừng vào lịch trình!");
        });

        sheet.show();
    }

    private void enableStopDrag() {
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            private boolean changed;

            @Override public boolean onMove(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder source,
                                            @NonNull RecyclerView.ViewHolder target) {
                int from = source.getBindingAdapterPosition();
                int to = target.getBindingAdapterPosition();
                if (from < 0 || to < 0 || from == to || from >= stops.size() || to >= stops.size()) return false;
                if (stops.get(from).dayNumber != stops.get(to).dayNumber) return false;
                stops.add(to, stops.remove(from));
                stopAdapter.notifyItemMoved(from, to);
                changed = true;
                return true;
            }

            @Override public void onSelectedChanged(RecyclerView.ViewHolder holder, int state) {
                super.onSelectedChanged(holder, state);
                if (state == ItemTouchHelper.ACTION_STATE_DRAG && holder != null) {
                    holder.itemView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    if (Motion.enabled()) holder.itemView.animate().scaleX(.97f).scaleY(.97f).setDuration(120).start();
                }
            }

            @Override public void clearView(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder holder) {
                super.clearView(list, holder);
                holder.itemView.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                if (changed && !isFinishing() && !isDestroyed()) {
                    changed = false;
                    list.post(() -> persistStopsToServer("Đã lưu thứ tự điểm dừng."));
                }
            }

            @Override public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {}
        }).attachToRecyclerView(binding.rvScheduleStops);
    }

    private void removeStopAndSave(int position) {
        if (position < 0 || position >= stops.size()) return;
        StopItem selected = stops.get(position);
        new AlertDialog.Builder(this)
                .setTitle("Xóa điểm dừng?")
                .setMessage(selected.title)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", (dialog, which) -> {
                    if (stops.remove(selected)) persistStopsToServer("Đã xóa điểm dừng khỏi lịch trình.");
                }).show();
    }

    private void persistStopsToServer(String successMsg) {
        double totalCost = 0;
        double totalCarbon = 0;
        int maxDay = Math.max(1, totalDays);
        for (StopItem s : stops) {
            totalCost += s.cost;
            if (s.carbon != null) totalCarbon += s.carbon;
            if (s.dayNumber > maxDay) maxDay = s.dayNumber;
        }

        stops.sort(java.util.Comparator.comparingInt(stop -> stop.dayNumber));
        List<List<Map<String, Object>>> daysData = new ArrayList<>();
        for (int i = 0; i < maxDay; i++) daysData.add(new ArrayList<>());
        for (StopItem s : stops) {
            int idx = Math.max(0, Math.min(maxDay - 1, s.dayNumber - 1));
            Map<String, Object> act = new HashMap<>(s.metadata);
            act.put("title", s.title);
            act.put("name", s.title);
            act.put("time", s.time);
            act.put("cost", s.cost);
            if (s.carbon != null) act.put("carbon", s.carbon);
            act.put("address", s.location);
            if (s.lat != null && s.lng != null) {
                act.put("lat", s.lat);
                act.put("lng", s.lng);
            }
            daysData.get(idx).add(act);
        }

        refreshSummaryAndList(totalCost, totalCarbon);

        if (itineraryId == null) return;
        FullApiModels.SaveItineraryRequest req = new FullApiModels.SaveItineraryRequest(
                itineraryId, currentTitle, currentDestination, maxDay, totalCost, totalCarbon, daysData);
        dirty = true;
        binding.btnPayScheduleWallet.setEnabled(false);
        if (saving || !loaded) return;
        saving = true;
        dirty = false;
        ApiClient.get(this).saveItinerary(req).enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                             @NonNull Response<BookingModels.BasicResponse> response) {
                finishSave(response.isSuccessful() && response.body() != null && response.body().success);
            }
            @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable error) {
                finishSave(false);
            }
            private void finishSave(boolean ok) {
                if (isDestroyed()) return;
                saving = false;
                if (ok && dirty) { persistStopsToServer("Đã lưu các thay đổi."); return; }
                dirty = !ok;
                binding.btnPayScheduleWallet.setEnabled(ok && !paid);
                if (ok) Toast.makeText(ScheduleEditorActivity.this,successMsg,Toast.LENGTH_SHORT).show();
                else com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),
                        "Chưa lưu được thay đổi.",com.google.android.material.snackbar.Snackbar.LENGTH_INDEFINITE)
                        .setAction("Thử lại",v -> persistStopsToServer("Đã lưu lịch trình.")).show();
            }
        });
    }

    private void refreshSummaryAndList(double cost, double carbon) {
        binding.tvSchedMetrics.setText("Chi phí dự kiến: " + FormatUtils.formatVnd(cost));
        binding.tvBottomTotalCost.setText(FormatUtils.money(cost));
        boolean complete = !stops.isEmpty();
        for (StopItem stop : stops) if (stop.carbon == null) complete = false;
        binding.tvBottomCarbon.setText(complete ? String.format(Locale.getDefault(), "%.1f kg CO₂", carbon) : "Chưa đủ dữ liệu CO₂");
        binding.tvSchedActivities.setText("Số hoạt động: " + stops.size()
                + " điểm dừng (" + FormatUtils.safeText(currentDestination, "Đa điểm") + ")");
        stopAdapter.notifyDataSetChanged();
        if (mapMode) renderScheduleMarkersOnMap();
    }

    private void toggleMapMode(boolean showMap) {
        mapMode = showMap;
        binding.panelMapContainer.setVisibility(showMap ? View.VISIBLE : View.GONE);
        binding.panelScheduleList.setVisibility(showMap ? View.GONE : View.VISIBLE);
        binding.btnToggleMapView.setText(showMap ? "Xem lịch trình" : "Xem bản đồ");
        if (showMap) {
            renderScheduleMarkersOnMap();
        }
    }

    private void loadDetail() {
        if (itineraryId == null) return;
        int version = ++detailVersion;
        binding.tvSchedMetrics.setText("Đang tải lịch trình…");
        ApiClient.get(this).getItineraryDetail(itineraryId).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.ItineraryDetailResponse> call,
                                   @NonNull Response<FullApiModels.ItineraryDetailResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    if (version != detailVersion || isDestroyed() || saving || dirty) return;
                    FullApiModels.ItineraryDetailResponse d = response.body();
                    if (d.id == null) { loadFailed(); return; }
                    loaded = true;
                    paid = "deposited".equals(d.status) || "completed".equals(d.status);
                    binding.btnAddStop.setEnabled(true);
                    binding.btnPayScheduleWallet.setEnabled(!paid);
                    if (paid) binding.btnPayScheduleWallet.setText("Đã đặt cọc");
                    currentTitle = d.getDisplayTitle();
                    if (d.destination != null && !d.destination.isEmpty()) currentDestination = d.destination;
                    binding.tvSchedTitle.setText(currentTitle);
                    try {
                        if (d.days != null) totalDays = Math.max(1, Integer.parseInt(d.days.replaceAll("[^0-9]", "")));
                    } catch (Exception ignored) {}

                    double cost = d.totalCost != null ? d.totalCost : 0;
                    double carbon = d.totalCarbon != null ? d.totalCarbon : 0;

                    stops.clear();
                    if (d.daysData != null && !d.daysData.isEmpty()) {
                        for (int dayIdx = 0; dayIdx < d.daysData.size(); dayIdx++) {
                            List<JsonElement> dayList = d.daysData.get(dayIdx);
                            if (dayList == null) continue;
                            for (JsonElement el : dayList) {
                                addStopFromJson(el, dayIdx + 1);
                            }
                        }
                    } else if (d.activities != null) {
                        for (JsonElement el : d.activities) {
                            addStopFromJson(el, 1);
                        }
                    }
                    refreshSummaryAndList(cost, carbon);
                } else loadFailed();
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.ItineraryDetailResponse> call, @NonNull Throwable t) { loadFailed(); }
            private void loadFailed() {
                if (isDestroyed() || version != detailVersion) return;
                binding.tvSchedMetrics.setText("Chưa tải được lịch trình. Chạm để thử lại.");
                binding.tvSchedMetrics.setOnClickListener(v -> { if (!dirty && !saving) loadDetail(); });
            }
        });
    }

    private void addStopFromJson(JsonElement el, int defaultDay) {
        if (el == null || !el.isJsonObject()) return;
        JsonObject obj = el.getAsJsonObject();
        StopItem item = new StopItem();
        for (String key : new String[]{"id","type","is_shared","is_partner","description","icon","img","provider","source"})
            if (obj.has(key)) item.metadata.put(key, obj.get(key));
        item.dayNumber = defaultDay;
        if (obj.has("day") && !obj.get("day").isJsonNull()) {
            try { item.dayNumber = Math.max(1, obj.get("day").getAsInt()); } catch (Exception ignored) {}
        }
        item.day = "Ngày " + item.dayNumber;
        item.time = obj.has("time") && !obj.get("time").isJsonNull() ? obj.get("time").getAsString() : "09:00";
        if (obj.has("name") && !obj.get("name").isJsonNull()) item.title = obj.get("name").getAsString();
        else if (obj.has("title") && !obj.get("title").isJsonNull()) item.title = obj.get("title").getAsString();
        if (obj.has("address") && !obj.get("address").isJsonNull()) item.location = obj.get("address").getAsString();
        else if (obj.has("destination") && !obj.get("destination").isJsonNull()) item.location = obj.get("destination").getAsString();
        else item.location = currentDestination;
        if (obj.has("cost") && !obj.get("cost").isJsonNull()) {
            try { item.cost = obj.get("cost").getAsDouble(); } catch (Exception ignored) {}
        }
        if (obj.has("carbon") && !obj.get("carbon").isJsonNull()) {
            try { item.carbon = obj.get("carbon").getAsDouble(); } catch (Exception ignored) {}
        }
        if (obj.has("lat") && !obj.get("lat").isJsonNull() && obj.has("lng") && !obj.get("lng").isJsonNull()) {
            try {
                item.lat = obj.get("lat").getAsDouble();
                item.lng = obj.get("lng").getAsDouble();
            } catch (Exception ignored) {}
        }
        stops.add(item);
    }

    private void renderScheduleMarkersOnMap() {
        int version = ++routeVersion;
        binding.mapSchedule.getOverlays().clear();

        // Click-to-locate overlay (Group 5)
        binding.mapSchedule.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                if (locatingStopIndex >= 0 && locatingStopIndex < stops.size()) {
                    StopItem target = stops.get(locatingStopIndex);
                    target.lat = p.getLatitude();
                    target.lng = p.getLongitude();
                    locatingStopIndex = -1;
                    binding.bannerLocateMode.setVisibility(View.GONE);
                    persistStopsToServer("Đã cập nhật tọa độ mới cho " + target.title);
                    return true;
                }
                return false;
            }

            @Override
            public boolean longPressHelper(GeoPoint p) {
                return false;
            }
        }));

        List<FullApiModels.LatLngPoint> routePts = new ArrayList<>();
        GeoPoint firstPoint = null;
        int idx = 1;
        for (StopItem s : stops) {
            if (s.lat == null || s.lng == null) {
                idx++;
                continue;
            }
            GeoPoint gp = new GeoPoint(s.lat, s.lng);
            if (firstPoint == null) firstPoint = gp;
            routePts.add(new FullApiModels.LatLngPoint(s.lat, s.lng));

            Marker m = new Marker(binding.mapSchedule);
            m.setPosition(gp);
            m.setTitle(s.title);
            m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            m.setIcon(MapMarkerHelper.createNumberedPin(this, idx++, s.title));
            m.setOnMarkerClickListener((marker, mapView) -> {
                FullApiModels.MapPlaceItem fake = new FullApiModels.MapPlaceItem();
                fake.title = s.title;
                fake.address = s.location;
                fake.lat = s.lat;
                fake.lng = s.lng;
                fake.hours = "Khung giờ: " + s.time;
                openPlaceDetailSheet(fake, true);
                return true;
            });
            binding.mapSchedule.getOverlays().add(m);
        }

        // Render Explore & Search pins from Backend /api/maps/*
        List<FullApiModels.MapPlaceItem> extraPins = new ArrayList<>(searchPins);
        for (FullApiModels.MapPlaceItem pp : popularPlaces) {
            if ("all".equals(activeMapCategory)
                    || (pp.getDisplayName().toLowerCase(Locale.ROOT).contains(activeMapCategory))) {
                extraPins.add(pp);
            }
        }
        int eIdx = 1;
        for (FullApiModels.MapPlaceItem pl : extraPins) {
            if (pl.lat == null || pl.lng == null) continue;
            Marker em = new Marker(binding.mapSchedule);
            em.setPosition(new GeoPoint(pl.lat, pl.lng));
            em.setTitle(pl.getDisplayName());
            em.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            em.setIcon(MapMarkerHelper.createNumberedPin(this, eIdx++, pl.getDisplayName()));
            em.setOnMarkerClickListener((marker, mapView) -> {
                openPlaceDetailSheet(pl, false);
                return true;
            });
            binding.mapSchedule.getOverlays().add(em);
        }

        if (firstPoint != null && searchPins.isEmpty()) {
            binding.mapSchedule.getController().animateTo(firstPoint);
        }

        if (routePts.size() >= 2) {
            FullApiModels.LatLngPoint origin = routePts.get(0);
            FullApiModels.LatLngPoint dest = routePts.get(routePts.size() - 1);
            List<FullApiModels.LatLngPoint> wp = routePts.size() > 2 ? routePts.subList(1, routePts.size() - 1) : new ArrayList<>();
            ApiClient.get(this).computeMapRoute(new FullApiModels.RouteRequest(origin, dest, wp, "DRIVING"))
                    .enqueue(new Callback<>() {
                        @Override
                        public void onResponse(@NonNull Call<FullApiModels.RouteResponse> call,
                                               @NonNull Response<FullApiModels.RouteResponse> response) {
                            if (isDestroyed() || version != routeVersion) return;
                            List<GeoPoint> linePts = new ArrayList<>();
                            if (response.isSuccessful() && response.body() != null && response.body().getBestPath() != null) {
                                for (FullApiModels.LatLngPoint p : response.body().getBestPath()) {
                                    linePts.add(new GeoPoint(p.lat, p.lng));
                                }
                            }
                            if (linePts.size() < 2) {
                                Toast.makeText(ScheduleEditorActivity.this,"Không có dữ liệu tuyến đường.",Toast.LENGTH_SHORT).show();
                                return;
                            }
                            Polyline line = new Polyline();
                            line.setPoints(linePts);
                            line.getOutlinePaint().setColor(Color.parseColor("#055E44"));
                            line.getOutlinePaint().setStrokeWidth(7f);
                            binding.mapSchedule.getOverlays().add(line);
                            binding.mapSchedule.invalidate();
                        }

                        @Override
                        public void onFailure(@NonNull Call<FullApiModels.RouteResponse> call, @NonNull Throwable t) { if (version == routeVersion && !isDestroyed()) Toast.makeText(ScheduleEditorActivity.this,"Không tải được tuyến đường.",Toast.LENGTH_SHORT).show(); }
                    });
        }
        binding.mapSchedule.invalidate();
    }

    @Override
    protected void onResume() {
        super.onResume();
        binding.mapSchedule.onResume();
        if (returningFromWeb) { returningFromWeb = false; loadDetail(); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        binding.mapSchedule.onPause();
    }

    static class StopVH extends RecyclerView.ViewHolder {
        final ItemScheduleStopBinding b;
        StopVH(ItemScheduleStopBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }

    private class ToastCallback implements Callback<BookingModels.BasicResponse> {
        private final String okMsg;

        ToastCallback(String okMsg) {
            this.okMsg = okMsg;
        }

        @Override
        public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
            Toast.makeText(ScheduleEditorActivity.this,
                    response.isSuccessful() ? okMsg : "Thao tác chưa thành công.", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
            Toast.makeText(ScheduleEditorActivity.this, "Lỗi kết nối máy chủ.", Toast.LENGTH_SHORT).show();
        }
    }
}
