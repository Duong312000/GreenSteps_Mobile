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
import com.greensteps.mobile.util.GoogleMapsRenderer;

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
    private String currentStartDate, currentEndDate;
    private int activeDay = 1; // zero means all days
    // The map remains behind the itinerary at every sheet height.
    private boolean mapMode = true;
    private com.google.android.material.bottomsheet.BottomSheetBehavior<LinearLayout> scheduleSheetBehavior;
    private GoogleMapsRenderer googleMaps;
    private boolean loaded;
    private boolean saving;
    private boolean dirty;
    private int routeVersion;
    private int detailVersion;

    private boolean paid;
    private boolean localDraft;
    private String sourceTourId;
    private String itineraryCoverUrl;
    private boolean coverLookupStarted;
    private final Map<String,String> exactStopPhotos=new HashMap<>();
    private final java.util.Set<String> requestedPhotoIds=new java.util.HashSet<>();
    private final com.google.gson.Gson draftGson = new com.google.gson.Gson();
    private Runnable afterCloudLogin;
    private final androidx.activity.result.ActivityResultLauncher<Intent> cloudLogin =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                Runnable next = afterCloudLogin;
                afterCloudLogin = null;
                if (next != null && result.getResultCode() == RESULT_OK
                        && new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()) next.run();
            });
    private final androidx.activity.result.ActivityResultLauncher<String[]> coverPicker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null || !loaded || paid || itineraryId == null) return;
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    getSharedPreferences("greensteps_trip_covers", MODE_PRIVATE).edit().putString(itineraryId,uri.toString()).apply();
                    loadCover();
                    Toast.makeText(this, "Ảnh bìa đã lưu trên thiết bị", Toast.LENGTH_SHORT).show();
                } catch (SecurityException e) {
                    Toast.makeText(this,"Không lưu được quyền đọc ảnh.",Toast.LENGTH_SHORT).show();
                }
            });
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
        localDraft = getIntent().getBooleanExtra("local_draft", false);
        sourceTourId = getIntent().getStringExtra("source_tour_id");
        String title = getIntent().getStringExtra("title");
        if (title != null && !title.isEmpty()) currentTitle = title;
        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvSchedTitle.setText("Chỉnh sửa lịch trình");
        binding.editorCoverTitle.setText(currentTitle);
        binding.btnEditorShare.setOnClickListener(v -> shareItinerary());
        binding.btnEditorCover.setOnClickListener(v -> { if (loaded && !paid) coverPicker.launch(new String[]{"image/*"}); });
        binding.btnEditorInvite.setOnClickListener(v -> openInviteDialog());
        binding.btnEditorSearch.setOnClickListener(v -> {
            if (!loaded || paid) return;
            toggleMapMode(true);
            binding.etMapSearch.requestFocus();
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                    .showSoftInput(binding.etMapSearch,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
        binding.btnAddDay.setVisibility(View.GONE);

        // Use Esri World Street Map (no OSM block / no API key watermark)
        binding.mapSchedule.setTileSource(EsriTileSource.create());
        binding.mapSchedule.setMultiTouchControls(true);
        binding.mapSchedule.getController().setZoom(13.0);
        binding.mapSchedule.getController().setCenter(new GeoPoint(11.9404, 108.4583));
        googleMaps = new GoogleMapsRenderer(this, binding.mapSchedule, 106, 110, 4);
        googleMaps.initialCamera(new GeoPoint(11.9404, 108.4583), 13f);
        googleMaps.setMapClick(this::locateStopAt);

        setupMapOverlayControls();
        setupScheduleSheet();

        stopAdapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public StopVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new StopVH(ItemScheduleStopBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull StopVH holder, int position) {
                int originalPosition = stopIndexAt(position);
                if (originalPosition < 0) return;
                StopItem s = stops.get(originalPosition);
                holder.b.tvStopIndex.setText(String.valueOf(position + 1));
                holder.b.tvStopTimeDay.setText(FormatUtils.safeText(s.time,"09:00"));
                holder.b.tvStopDayLabel.setText(activeDay==0 ? s.day : "");
                holder.b.tvStopDayLabel.setVisibility(activeDay==0 ? View.VISIBLE : View.GONE);
                holder.b.tvStopTimeDay.setContentDescription("Chỉnh giờ " + s.title);
                holder.b.tvStopTimeDay.setOnClickListener(v -> { int idx=stopIndexAt(holder.getBindingAdapterPosition());
                    if(idx>=0 && !paid)openEditStopTimeDialog(idx); });
                holder.b.tvStopTitle.setText(FormatUtils.safeText(s.title, "Hoạt động #" + (position + 1)));
                String rating=meta(s,"rating","rating_score");
                String address=FormatUtils.safeText(s.location, currentDestination);
                holder.b.tvStopMeta.setText((rating.isEmpty()?"":"★ "+rating+" · ")+"⌖ "+address);
                holder.b.tvStopType.setText(stopTypeLabel(s));
                String image=stopPhoto(s);
                com.bumptech.glide.Glide.with(ScheduleEditorActivity.this)
                    .load(image.isEmpty() ? null : image)
                    .placeholder(R.drawable.gs_hills).error(R.drawable.gs_hills).centerCrop().into(holder.b.ivStopPhoto);
                String price=s.cost>0?FormatUtils.money(s.cost):"Chưa có giá";
                holder.b.tvStopPrice.setText(price+(paid?"":"  ✎"));
                holder.b.tvStopPrice.setOnClickListener(v->{ if(!paid)openEditStopCost(s); });
                String note = readNote(s);
                holder.b.tvStopNote.setVisibility(note.isEmpty() ? View.GONE : View.VISIBLE);
                holder.b.tvStopNote.setText(note);
                holder.b.btnStopDelete.setEnabled(true);
                holder.b.btnStopDelete.setOnClickListener(v -> {
                    int idx=stopIndexAt(holder.getBindingAdapterPosition());
                    if(idx>=0)openStopActionSheet(idx);
                });
                holder.itemView.setOnClickListener(v -> {
                    int current = stopIndexAt(holder.getBindingAdapterPosition());
                    if (current != RecyclerView.NO_POSITION) openStopActionSheet(current);
                });
            }

            @Override
            public int getItemCount() {
                return visibleStopIndices().size();
            }
        };

        binding.rvScheduleStops.setLayoutManager(new LinearLayoutManager(this));
        binding.rvScheduleStops.setAdapter(stopAdapter);
        binding.rvScheduleStops.setNestedScrollingEnabled(false);
        enableStopDrag();

        binding.btnToggleMapView.setOnClickListener(v -> {
            boolean showMap = scheduleSheetBehavior.getState() == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
                    || scheduleSheetBehavior.getState() == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED;
            toggleMapMode(showMap);
        });
        binding.btnAddStop.setOnClickListener(v -> openAddStopSheet());
        binding.btnAddDay.setEnabled(false);
        binding.btnSortDay.setEnabled(false);
        installPlanningTools();
        binding.btnAddDay.setOnClickListener(v -> {
            if (!loaded || paid || totalDays >= 30) return;
            activeDay = ++totalDays;
            persistStopsToServer("Đã thêm ngày " + activeDay);
        });
        binding.btnSortDay.setOnClickListener(v -> {
            if (!loaded || paid) return;
            ArrayList<StopItem> sorted = new ArrayList<>();
            List<Integer> indices = visibleStopIndices();
            for (int index : indices) sorted.add(stops.get(index));
            sorted.sort(java.util.Comparator.comparingInt((StopItem s) -> s.dayNumber)
                    .thenComparing(s -> s.time == null ? "99:99" : s.time));
            for (int i=0; i<indices.size(); i++) stops.set(indices.get(i), sorted.get(i));
            persistStopsToServer("Đã sắp xếp hoạt động theo giờ.");
        });

        binding.btnCloneSched.setOnClickListener(v -> {
            if (itineraryId == null) return;
            if (localDraft) {
                var store = new com.greensteps.mobile.data.local.LocalTourDraftStore(this);
                var copy = store.load(itineraryId);
                if (copy == null) return;
                copy.id = "iti_" + java.util.UUID.randomUUID();
                copy.name = copy.name + " (Bản sao)";
                if (store.save(copy)) startActivity(new Intent(this, ScheduleEditorActivity.class)
                        .putExtra("id", copy.id).putExtra("title", copy.name).putExtra("local_draft", true));
                else Toast.makeText(this, "Chưa lưu được bản sao.", Toast.LENGTH_SHORT).show();
                return;
            }
            ApiClient.get(this).cloneItinerary(itineraryId).enqueue(new ToastCallback("Đã nhân bản lịch trình!"));
        });

        binding.btnJoinSched.setOnClickListener(v -> {
            if (itineraryId == null) return;
            withCloudDraft(() -> ApiClient.get(this).joinItinerary(itineraryId).enqueue(new ToastCallback("Đã tham gia lịch trình!")));
        });

        binding.btnInviteCollab.setOnClickListener(v -> {
            if (itineraryId == null) return;
            String email = binding.etInviteEmail.getText() == null ? "" : binding.etInviteEmail.getText().toString().trim();
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) { binding.etInviteEmail.setError("Kiểm tra lại email người được mời."); return; }
            withCloudDraft(() -> ApiClient.get(this).inviteCollaborator(itineraryId, new FullApiModels.InviteRequest(email))
                    .enqueue(new ToastCallback("Đã gửi lời mời cộng tác!")));
        });

        binding.btnPayScheduleWallet.setEnabled(false);
        binding.btnAddStop.setEnabled(false);
        binding.btnPayScheduleWallet.setOnClickListener(v -> {
            if (dirty || saving || !loaded || itineraryId == null) return;
            openDepositPreview();
        });
        loadDetail();
        loadPopularMapPlaces();
    }

    private void openDepositPreview() {
        List<com.greensteps.mobile.data.model.ItineraryCostPreview.Line> lines = new ArrayList<>();
        for (StopItem stop : stops) lines.add(com.greensteps.mobile.data.model.ItineraryCostPreview.from(
                "Ngày " + stop.dayNumber + " · " + stop.title, stop.cost, draftGson.toJsonTree(stop.metadata).getAsJsonObject()));
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(18*getResources().getDisplayMetrics().density); root.setPadding(pad,pad,pad,pad);
        scroll.addView(root);
        TextView trip = new TextView(this); trip.setText(currentTitle + "\n" + currentDestination + " · " + totalDays + " ngày");
        trip.setTextSize(17); trip.setTypeface(null, android.graphics.Typeface.BOLD); root.addView(trip);
        TextView explain = new TextView(this); explain.setText("Dự toán trên máy theo bản web. Chỉ tính điểm dừng và dịch vụ đã có dữ liệu; không phải báo giá thanh toán của máy chủ.");
        explain.setTextSize(13); explain.setPadding(0,pad,0,pad); root.addView(explain);
        LinearLayout controls=new LinearLayout(this); controls.setGravity(android.view.Gravity.CENTER_VERTICAL); root.addView(controls);
        MaterialButton minus=new MaterialButton(this); minus.setText("−"); controls.addView(minus);
        TextView guestLabel=new TextView(this); guestLabel.setGravity(android.view.Gravity.CENTER); guestLabel.setTextSize(16);
        controls.addView(guestLabel,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton plus=new MaterialButton(this); plus.setText("+"); controls.addView(plus);
        LinearLayout detail=new LinearLayout(this); detail.setOrientation(LinearLayout.VERTICAL); root.addView(detail);
        final int[] guests={1};
        Runnable render=()->{
            detail.removeAllViews(); guestLabel.setText(guests[0]+" khách"); minus.setEnabled(guests[0]>1);plus.setEnabled(guests[0]<20);
            for (var line:lines) addPreviewRow(detail,line.title()+"\n"+(line.partner()?"Đối tác theo bản nháp":"Tự túc")+(line.shared()?" · chi phí chung":" · theo khách"),FormatUtils.money(line.cost(guests[0])),false);
            var e=com.greensteps.mobile.data.model.ItineraryCostPreview.calculate(lines,guests[0]);
            addPreviewRow(detail,"Tạm tính",FormatUtils.money(e.subtotal()),false);
            addPreviewRow(detail,"Ưu đãi dự kiến",FormatUtils.money(e.discount()),false);
            addPreviewRow(detail,"VAT dự kiến (8%)",FormatUtils.money(e.vat()),false);
            addPreviewRow(detail,"Tổng dự kiến",FormatUtils.money(e.total()),true);
            addPreviewRow(detail,"Cọc ước tính (30% chi phí đối tác)",FormatUtils.money(e.deposit()),true);
            addPreviewRow(detail,"Còn lại dự kiến",FormatUtils.money(e.remaining()),false);
            TextView note=new TextView(this);note.setText("Chưa giữ chỗ hoặc thanh toán. Đăng nhập và đồng bộ lịch trình để nhận báo giá chính thức. Ví GreenSteps hoặc SePay VietQR chỉ thực hiện sau khi bạn xác nhận số tiền máy chủ trả về.");note.setPadding(0,pad,0,0);detail.addView(note);
        };
        minus.setOnClickListener(v->{if(guests[0]>1){guests[0]--;render.run();}});plus.setOnClickListener(v->{if(guests[0]<20){guests[0]++;render.run();}});render.run();
        new AlertDialog.Builder(this).setTitle("Chi phí & đặt cọc").setView(scroll)
                .setNegativeButton("Quay lại",null).setPositiveButton("Báo giá chính thức",(d,w)-> withCloudDraft(()->openNativeCheckout(guests[0]))).show();
    }
    private void addPreviewRow(LinearLayout parent,String label,String value,boolean bold){
        LinearLayout row=new LinearLayout(this); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int h=(int)(10*getResources().getDisplayMetrics().density);row.setPadding(0,h,0,h);
        TextView left=new TextView(this);left.setText(label); row.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        TextView right=new TextView(this);right.setText(value);right.setGravity(android.view.Gravity.END);right.setPadding(h,0,0,0);
        if(bold){left.setTypeface(null,android.graphics.Typeface.BOLD);right.setTypeface(null,android.graphics.Typeface.BOLD);}
        row.addView(right,new LinearLayout.LayoutParams(-2,-2));parent.addView(row);
    }
    private void openNativeCheckout(int guests) {
        if (!new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()) {
            afterCloudLogin=()->openNativeCheckout(guests);
            cloudLogin.launch(new Intent(this,AuthActivity.class)); return;
        }
        if (paid || dirty || saving || !loaded || itineraryId==null || localDraft) return;
        var item=new com.greensteps.mobile.data.model.CatalogItem();
        item.id=itineraryId;item.title=currentTitle;item.destination=currentDestination;item.type="itinerary";item.isTour=true;
        startActivity(new Intent(this,BookingCheckoutActivity.class).putExtra("item",item)
                .putExtra("itinerary_checkout",true).putExtra("initial_guests",guests).putExtra("initial_date",currentStartDate));
    }

    private void withCloudDraft(Runnable action) {
        if (!localDraft) { action.run(); return; }
        if (dirty || saving || !loaded) return;
        if (!new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()) {
            afterCloudLogin = () -> withCloudDraft(action);
            cloudLogin.launch(new Intent(this, AuthActivity.class));
            return;
        }
        new AlertDialog.Builder(this).setTitle("Đồng bộ lịch trình?")
                .setMessage("Lưu bản nháp vào tài khoản để dùng tính năng trực tuyến. Các thay đổi trên máy vẫn được giữ.")
                .setNegativeButton("Hủy",null)
                .setPositiveButton("Đồng bộ", (d,w) -> syncLocalDraft(action)).show();
    }

    private void syncLocalDraft(Runnable action) {
        if (!localDraft || dirty || saving) return;
        var store = new com.greensteps.mobile.data.local.LocalTourDraftStore(this);
        var request = store.load(itineraryId);
        if (request == null) return;
        saving = true;
        binding.btnPayScheduleWallet.setEnabled(false);
        binding.btnAddStop.setEnabled(false);
        binding.btnCloneSched.setEnabled(false);
        binding.btnJoinSched.setEnabled(false);
        binding.btnInviteCollab.setEnabled(false);
        ApiClient.get(this).saveItinerary(request).enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                    @NonNull Response<BookingModels.BasicResponse> response) {
                boolean ok = response.isSuccessful() && response.body() != null && response.body().success;
                if (ok) store.detachTour(sourceTourId, request.id);
                if (isDestroyed() || isFinishing()) return;
                finishSync(ok);
                if (ok) {
                    localDraft = false;
                    if (response.body().itineraryId != null && !response.body().itineraryId.isEmpty())
                        itineraryId = response.body().itineraryId;
                    getIntent().putExtra("local_draft", false).putExtra("id", itineraryId);
                    action.run();
                }
            }
            @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable error) {
                if (!isDestroyed() && !isFinishing()) finishSync(false);
            }
            private void finishSync(boolean ok) {
                saving = false;
                binding.btnPayScheduleWallet.setEnabled(true);
                binding.btnAddStop.setEnabled(true);
                binding.btnCloneSched.setEnabled(true);
                binding.btnJoinSched.setEnabled(true);
                binding.btnInviteCollab.setEnabled(true);
                if (!ok) Toast.makeText(ScheduleEditorActivity.this,
                        "Chưa đồng bộ được. Bản nháp trên máy vẫn còn.", Toast.LENGTH_LONG).show();
            }
        });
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
            mapSearchVersion++;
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
                        if (stopAdapter!=null) stopAdapter.notifyDataSetChanged();
                        if (loaded) loadCover();
                        if (mapMode) renderScheduleMarkersOnMap();
                    }
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) { if (mapMode && !isDestroyed()) Toast.makeText(ScheduleEditorActivity.this,"Chưa tải được địa điểm gợi ý.", Toast.LENGTH_SHORT).show(); }
        });
    }

    private int mapSearchVersion;

    private void runMapHybridSearch() {
        String q = binding.etMapSearch.getText() == null ? "" : binding.etMapSearch.getText().toString().trim();
        if (q.isEmpty()) {
            Toast.makeText(this, "Nhập từ khóa địa điểm hoặc đối tác xanh.", Toast.LENGTH_SHORT).show();
            return;
        }
        int version = ++mapSearchVersion;
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), binding.etMapSearch)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime());
        ApiClient.get(this).searchMapPlaces(q).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> call,
                                   @NonNull Response<FullApiModels.MapPlacesResponse> response) {
                if (version != mapSearchVersion || isDestroyed() || isFinishing()) return;
                List<FullApiModels.MapPlaceItem> hits = null;
                if (response.isSuccessful() && response.body() != null) {
                    hits = response.body().places != null ? response.body().places : response.body().data;
                }
                if (hits == null) {
                    Toast.makeText(ScheduleEditorActivity.this, "Chưa tải được địa điểm. Hãy thử lại.", Toast.LENGTH_SHORT).show();
                    return;
                }
                searchPins.clear();
                for (var hit : hits) if (hit != null && hit.lat != null && hit.lng != null) searchPins.add(hit);
                if (!searchPins.isEmpty()) {
                    binding.btnClearSearchPins.setText("Xóa kết quả tìm kiếm (" + searchPins.size() + " điểm)");
                    binding.btnClearSearchPins.setVisibility(View.VISIBLE);
                    FullApiModels.MapPlaceItem first = searchPins.get(0);
                    if (first.lat != null && first.lng != null) {
                        centerScheduleMap(new GeoPoint(first.lat, first.lng));
                    }
                    renderScheduleMarkersOnMap();
                } else {
                    binding.btnClearSearchPins.setVisibility(View.GONE);
                    renderScheduleMarkersOnMap();
                    Toast.makeText(ScheduleEditorActivity.this, "Không tìm thấy địa điểm phù hợp.", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> call, @NonNull Throwable t) {
                if (version != mapSearchVersion || isDestroyed() || isFinishing()) return;
                Toast.makeText(ScheduleEditorActivity.this, "Lỗi tìm kiếm bản đồ.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    /**
     * Web Parity Group 7: Mobile Activity Action Sheet
     * (Edit Time, Relocate on Map, Move Up/Down, Directions to Next Stop, Delete)
     */
    private List<Integer> visibleStopIndices() {
        List<Integer> indices = new ArrayList<>();
        for (int i=0; i<stops.size(); i++) if (activeDay == 0 || stops.get(i).dayNumber == activeDay) indices.add(i);
        return indices;
    }

    private int stopIndexAt(int position) {
        List<Integer> indices = visibleStopIndices();
        return position < 0 || position >= indices.size() ? RecyclerView.NO_POSITION : indices.get(position);
    }

    private void refreshDayPicker() {
        if (activeDay > totalDays) activeDay = Math.max(1,totalDays);
        binding.daySelectionBar.removeAllViews();
        for (int d=0; d<=totalDays; d++) {
            final int day = d;
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(this);
            chip.setText(day == 0 ? "Tất cả" : "Ngày " + day);
            chip.setCheckable(true);
            chip.setChecked(day == activeDay);
            chip.setMinHeight((int)(48 * getResources().getDisplayMetrics().density));
            var lp = new LinearLayout.LayoutParams(-2,-2);
            lp.setMarginEnd((int)(6 * getResources().getDisplayMetrics().density));
            binding.daySelectionBar.addView(chip,lp);
            chip.setOnClickListener(v -> {
                activeDay = day;
                refreshDayPicker();
                stopAdapter.notifyDataSetChanged();
                if (mapMode) renderScheduleMarkersOnMap();
            });
            if (day > 0 && totalDays > 1 && loaded && !paid) chip.setOnLongClickListener(v -> {
                int count = 0;
                for (StopItem s : stops) if (s.dayNumber == day) count++;
                new AlertDialog.Builder(this).setTitle("Xóa ngày " + day + "?")
                        .setMessage("Xóa ngày này cùng " + count + " điểm dừng, các ngày sau sẽ được đánh số lại.")
                        .setNegativeButton("Hủy",null).setPositiveButton("Xóa ngày",(dialog,which) -> {
                            stops.removeIf(s -> s.dayNumber == day);
                            for (StopItem s : stops) if (s.dayNumber > day) {
                                s.dayNumber--; s.day = "Ngày " + s.dayNumber;
                            }
                            totalDays--;
                            activeDay = Math.max(1, Math.min(day,totalDays));
                            persistStopsToServer("Đã xóa ngày khỏi bản nháp.");
                        }).show();
                return true;
            });
        }
        if(loaded && !paid && totalDays<30) {
            com.google.android.material.chip.Chip add=new com.google.android.material.chip.Chip(this);
            add.setText("+ Thêm ngày"); add.setMinHeight((int)(44*getResources().getDisplayMetrics().density));
            add.setOnClickListener(v -> binding.btnAddDay.performClick());
            binding.daySelectionBar.addView(add,new LinearLayout.LayoutParams(-2,-2));
        }
        String dayName=activeDay==0?"Tất cả các ngày":"Ngày "+activeDay;
        binding.dayHeaderSummary.setText(dayName+" · "+visibleStopIndices().size()+" điểm dừng");
        binding.editorActiveDay.setText(dayName);
        binding.btnAddDay.setEnabled(loaded && !paid && totalDays < 30);
        binding.btnSortDay.setEnabled(loaded && !paid && visibleStopIndices().size() > 1);
        binding.dayEmpty.setVisibility(loaded && visibleStopIndices().isEmpty() ? View.VISIBLE : View.GONE);
    }

    private String readNote(StopItem stop) {
        Object value = stop.metadata.get("note");
        if (value instanceof JsonElement) {
            JsonElement e = (JsonElement)value;
            return e.isJsonPrimitive() ? e.getAsString() : "";
        }
        return value == null ? "" : value.toString();
    }

    private void openEditStopCost(StopItem stop) {
        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(Math.round(stop.cost)));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Chi phí dự kiến (₫)")
                .setView(input).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (!value.matches("[0-9]{1,12}")) { input.setError("Nhập số tiền hợp lệ."); return; }
            stop.cost = Double.parseDouble(value);
            dialog.dismiss();
            persistStopsToServer("Đã cập nhật chi phí.");
        }));
        dialog.show();
    }

    private void openEditStopNote(StopItem stop) {
        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(3);
        input.setText(readNote(stop));
        input.setHint("Ghi chú cho chuyến đi");
        new AlertDialog.Builder(this).setTitle("Ghi chú địa điểm").setView(input)
                .setNegativeButton("Hủy",null).setPositiveButton("Lưu",(d,w) -> {
                    stop.metadata.put("note",input.getText().toString().trim());
                    persistStopsToServer("Đã lưu ghi chú.");
                }).show();
    }

    private void moveStopToDay(StopItem stop) {
        String[] days = new String[totalDays];
        for (int i=0;i<totalDays;i++) days[i] = "Ngày " + (i+1);
        new AlertDialog.Builder(this).setTitle("Chuyển sang ngày")
                .setSingleChoiceItems(days,Math.min(totalDays-1,stop.dayNumber-1),(dialog,which) -> {
                    stop.dayNumber = which+1; stop.day = "Ngày " + stop.dayNumber;
                    activeDay = stop.dayNumber;
                    dialog.dismiss();
                    persistStopsToServer("Đã chuyển điểm sang ngày " + stop.dayNumber);
                }).setNegativeButton("Hủy",null).show();
    }

    private String meta(StopItem stop, String... keys) {
        for(String key:keys) {
            Object value=stop.metadata.get(key);
            if(value instanceof JsonElement) { JsonElement el=(JsonElement)value; if(el.isJsonPrimitive()&&!el.getAsString().trim().isEmpty()) return el.getAsString(); }
            else if(value!=null&&!value.toString().trim().isEmpty()) return value.toString();
        }
        return "";
    }

    private String stopTypeLabel(StopItem stop) {
        return switch(meta(stop,"type","category").toLowerCase(Locale.ROOT)) {
            case "dining","food","restaurant" -> "Ẩm thực";
            case "lodging","hotel","accommodation" -> "Lưu trú";
            case "transport","rental" -> "Di chuyển";
            case "cafe","coffee" -> "Cà phê";
            default -> "Tham quan";
        };
    }

    private String stopPhoto(StopItem stop) {
        String stored=com.greensteps.mobile.util.ItineraryPhotos.stored(draftGson.toJsonTree(stop.metadata).getAsJsonObject());
        if(!stored.isEmpty())return stored;
        String serviceId=meta(stop,"serviceId","service_id","greenServiceId");
        String placeId=meta(stop,"place_id","placeId");
        if(!serviceId.isEmpty() && exactStopPhotos.containsKey("s:"+serviceId))return exactStopPhotos.get("s:"+serviceId);
        if(!placeId.isEmpty() && exactStopPhotos.containsKey("p:"+placeId))return exactStopPhotos.get("p:"+placeId);
        return com.greensteps.mobile.util.ItineraryPhotos.matchingMap(stop.title,currentDestination,stop.lat,stop.lng,
                placeId.isEmpty()?serviceId:placeId,popularPlaces);
    }
    private void loadStoredStopPhotos(){
        for(StopItem stop:stops){
            if(!stopPhoto(stop).isEmpty())continue;
            String sid=meta(stop,"serviceId","service_id","greenServiceId"),pid=meta(stop,"place_id","placeId");
            if(!sid.isEmpty()&&requestedPhotoIds.size()<20&&requestedPhotoIds.add("s:"+sid)){
                ApiClient.get(this).getServiceById(sid).enqueue(new Callback<>(){
                    @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> c,@NonNull Response<com.greensteps.mobile.data.model.CatalogItem> r){
                        if(!isDestroyed()&&r.isSuccessful()&&r.body()!=null&&sid.equals(r.body().id)){String image=com.greensteps.mobile.util.ItineraryPhotos.resolve(r.body().getDisplayImage());if(!image.isEmpty()){exactStopPhotos.put("s:"+sid,image);stopAdapter.notifyDataSetChanged();loadCover();}}
                    }
                    @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> c,@NonNull Throwable t){}
                });
            }else if(!pid.isEmpty()&&requestedPhotoIds.size()<20&&requestedPhotoIds.add("p:"+pid)){
                ApiClient.get(this).getMapPlaceDetails(pid).enqueue(new Callback<>(){
                    @Override public void onResponse(@NonNull Call<FullApiModels.MapPlacesResponse> c,@NonNull Response<FullApiModels.MapPlacesResponse> r){
                        if(!isDestroyed()&&r.isSuccessful()&&r.body()!=null&&r.body().place!=null){
                            var place=r.body().place;
                            if(pid.equals(place.id)||pid.equals(place.placeId)){
                                String image=com.greensteps.mobile.util.ItineraryPhotos.mapImage(place);if(!image.isEmpty()){exactStopPhotos.put("p:"+pid,image);stopAdapter.notifyDataSetChanged();loadCover();}
                            }
                        }
                    }
                    @Override public void onFailure(@NonNull Call<FullApiModels.MapPlacesResponse> c,@NonNull Throwable t){}
                });
            }
        }
    }
    private void loadSourceCover(){
        if(coverLookupStarted||!localDraft||!com.greensteps.mobile.util.ItineraryPhotos.resolve(itineraryCoverUrl).isEmpty())return;
        if(sourceTourId==null||sourceTourId.isEmpty())sourceTourId=new com.greensteps.mobile.data.local.LocalTourDraftStore(this).sourceTourFor(itineraryId);
        if(sourceTourId==null||sourceTourId.isEmpty())return;
        coverLookupStarted=true;
        ApiClient.get(this).getTourById(sourceTourId).enqueue(new Callback<>(){
            @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> c,@NonNull Response<com.greensteps.mobile.data.model.CatalogItem> r){
                if(!isDestroyed()&&r.isSuccessful()&&r.body()!=null&&sourceTourId.equals(r.body().id)){itineraryCoverUrl=r.body().getDisplayImage();loadCover();}
            }
            @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> c,@NonNull Throwable t){}
        });
    }

    private void loadCover() {
        String stored=itineraryId==null?null:getSharedPreferences("greensteps_trip_covers",MODE_PRIVATE).getString(itineraryId,null);
        String dest=java.text.Normalizer.normalize(currentDestination==null?"":currentDestination,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replace('đ','d');
        int fallback=dest.contains("da lat")?R.drawable.gs_dalat:dest.contains("hoi an")?R.drawable.gs_hoian:dest.contains("da nang")?R.drawable.gs_danang:dest.contains("phu yen")?R.drawable.gs_phuyen:R.drawable.gs_coast;
        String actual=com.greensteps.mobile.util.ItineraryPhotos.resolve(itineraryCoverUrl);
        if(actual.isEmpty()) for(StopItem stop:stops) { actual=stopPhoto(stop);if(!actual.isEmpty())break; }
        Object source=stored!=null?Uri.parse(stored):actual.isEmpty()?fallback:actual;
        com.bumptech.glide.Glide.with(this).load(source).placeholder(fallback).error(fallback).centerCrop().into(binding.editorCover);
    }

    private void shareItinerary() {
        if(!loaded)return;
        StringBuilder msg=new StringBuilder(currentTitle).append("\n").append(currentDestination).append(" · ").append(totalDays).append(" ngày");
        int previous=0;
        for(StopItem stop:stops) {
            if(stop.dayNumber!=previous){previous=stop.dayNumber; msg.append("\n\nNgày ").append(previous);}
            msg.append("\n").append(stop.time).append(" · ").append(stop.title);
        }
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,msg.toString());
        startActivity(Intent.createChooser(send,"Chia sẻ lịch trình"));
    }

    private void openInviteDialog(){
        if(!loaded || paid)return;
        EditText input=new EditText(this); input.setHint("Email bạn đồng hành"); input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Mời bạn đồng hành").setView(input)
            .setNegativeButton("Hủy",null).setPositiveButton("Mời",null).create();
        dialog.show(); dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String email=input.getText().toString().trim();
            if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()){input.setError("Email không hợp lệ");return;}
            binding.etInviteEmail.setText(email);dialog.dismiss();binding.btnInviteCollab.performClick();
        });
    }

    private void openStopActionSheet(int position) {
        if (position < 0 || position >= stops.size()) return;
        StopItem s = stops.get(position);

        List<String> actions = new ArrayList<>();
        actions.add("Xem trên bản đồ");
        if(!paid) actions.add("Định vị lại tọa độ trên bản đồ");
        if (position < stops.size() - 1 && stops.get(position+1).dayNumber == s.dayNumber) actions.add("Chỉ đường & Đặt xe đến điểm tiếp theo");
        if(!paid) actions.add("Đổi khung giờ (" + s.time + ")");
        if (!paid) {
            actions.add("Sửa chi phí");
            actions.add("Ghi chú địa điểm");
            if (totalDays > 1) actions.add("Chuyển sang ngày khác");
        }
        if (!paid && position > 0 && stops.get(position - 1).dayNumber == s.dayNumber) actions.add("Đẩy lên trên");
        if (!paid && position < stops.size() - 1 && stops.get(position + 1).dayNumber == s.dayNumber) actions.add("Đẩy xuống dưới");
        if(!paid) actions.add("Xóa khỏi lịch trình");

        BottomSheetDialog sheet=new BottomSheetDialog(this);
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(22,12,22,22);scroll.addView(panel);
        View handle=new View(this); handle.setBackgroundResource(R.drawable.gs_handle);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams((int)(38*getResources().getDisplayMetrics().density),(int)(4*getResources().getDisplayMetrics().density));hp.gravity=android.view.Gravity.CENTER;panel.addView(handle,hp);
        TextView heading=new TextView(this);heading.setText(s.time+" · "+s.title);heading.setTextSize(18);heading.setTypeface(null,android.graphics.Typeface.BOLD);heading.setPadding(10,16,10,12);panel.addView(heading);
        for(String chosen:actions) {
            TextView action=new TextView(this);action.setText(chosen);action.setTextSize(15);action.setMinHeight((int)(48*getResources().getDisplayMetrics().density));action.setGravity(android.view.Gravity.CENTER_VERTICAL);action.setPadding(14,6,12,6);action.setTextColor(getColor(chosen.startsWith("Xóa")?android.R.color.holo_red_dark:R.color.gs_text_primary));panel.addView(action,new LinearLayout.LayoutParams(-1,-2));
            action.setOnClickListener(v -> {sheet.dismiss();
                    if (chosen.equals("Xem trên bản đồ")) {
                        toggleMapMode(true);
                        if (s.lat != null && s.lng != null) {
                            centerScheduleMap(new GeoPoint(s.lat, s.lng));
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
                    } else if (chosen.equals("Sửa chi phí")) {
                        openEditStopCost(s);
                    } else if (chosen.equals("Ghi chú địa điểm")) {
                        openEditStopNote(s);
                    } else if (chosen.equals("Chuyển sang ngày khác")) {
                        moveStopToDay(s);
                    } else if (chosen.equals("Đẩy lên trên")) {
                        Collections.swap(stops, position, position - 1);
                        persistStopsToServer("Đã cập nhật thứ tự điểm dừng.");
                    } else if (chosen.equals("Đẩy xuống dưới")) {
                        Collections.swap(stops, position, position + 1);
                        persistStopsToServer("Đã cập nhật thứ tự điểm dừng.");
                    } else if (chosen.equals("Xóa khỏi lịch trình")) {
                        removeStopAndSave(position);
                    }
            });
        }
        sheet.setContentView(scroll);sheet.show();
    }

    private void openEditStopTimeDialog(int position) {
        if(paid||position<0||position>=stops.size())return;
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
                st.dayNumber = activeDay == 0 ? 1 : activeDay;
                st.day = "Ngày " + st.dayNumber;
                st.time = "15:00";
                st.title = place.getDisplayName();
                st.location = FormatUtils.safeText(place.address, currentDestination);
                st.lat = place.lat;
                st.lng = place.lng;
                String photo=com.greensteps.mobile.util.ItineraryPhotos.mapImage(place);
                if(!photo.isEmpty())st.metadata.put("img",photo);
                if(place.placeId!=null)st.metadata.put("placeId",place.placeId);
                else if(place.id!=null)st.metadata.put("placeId",place.id);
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

        ApiClient.get(this).computeMapRoute(new FullApiModels.RouteRequest(pts.get(0), pts.get(1), new ArrayList<>(), "DRIVE"))
                .enqueue(new Callback<>() {
                    @Override
                    public void onResponse(@NonNull Call<FullApiModels.RouteResponse> call,
                                           @NonNull Response<FullApiModels.RouteResponse> response) {
                        String summary = "Chưa có dữ liệu về quãng đường và thời gian di chuyển.";
                        if (response.isSuccessful() && response.body() != null) {
                            FullApiModels.RouteResponse r = response.body();
                            String dTxt = r.distanceText != null ? r.distanceText : String.format(Locale.US, "%.1f km", r.kilometers());
                            String tTxt = r.durationText != null ? r.durationText : String.format(Locale.US, "%.0f phút", r.minutes());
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

        b.etStopDay.setText(String.valueOf(activeDay == 0 ? 1 : activeDay));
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
            if (dayNum > 30) { b.etStopDay.setError("Tối đa 30 ngày."); return; }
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
            if (activeDay != 0) activeDay = dayNum;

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
                int fromPosition = source.getBindingAdapterPosition();
                int toPosition = target.getBindingAdapterPosition();
                int from = stopIndexAt(fromPosition);
                int to = stopIndexAt(toPosition);
                if (paid || from < 0 || to < 0 || from == to) return false;
                if (stops.get(from).dayNumber != stops.get(to).dayNumber) return false;
                stops.add(to, stops.remove(from));
                stopAdapter.notifyItemMoved(fromPosition, toPosition);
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
        if (paid || position < 0 || position >= stops.size()) return;
        StopItem selected = stops.get(position);
        new AlertDialog.Builder(this)
                .setTitle("Xóa điểm dừng?")
                .setMessage(selected.title)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", (dialog, which) -> {
                    if (stops.remove(selected)) persistStopsToServer("Đã xóa điểm dừng khỏi lịch trình.");
                }).show();
    }

    private void installPlanningTools(){
        LinearLayout row=(LinearLayout)binding.btnSortDay.getParent();
        MaterialButton more=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        more.setText("Công cụ  ⋮");more.setAllCaps(false);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.setMarginStart((int)(8*getResources().getDisplayMetrics().density));row.addView(more,params);
        more.setOnClickListener(v->{
            if(!loaded)return;
            android.widget.PopupMenu menu=new android.widget.PopupMenu(this,more);
            menu.getMenu().add("Ngày đi/về");menu.getMenu().add("Sổ tay & checklist");menu.getMenu().add("Kiểm tra giờ");
            menu.setOnMenuItemClickListener(item->{
                String name=item.getTitle().toString();
                if(name.equals("Ngày đi/về")){if(!paid)editTripDates();else Toast.makeText(this,"Lịch trình đã khóa.",Toast.LENGTH_SHORT).show();}
                else if(name.equals("Sổ tay & checklist")){if(itineraryId!=null)openNotebook();}
                else showTimeConflicts();
                return true;
            });menu.show();
        });
    }

    private void editTripDates(){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(20,8,20,8);
        EditText start=new EditText(this),end=new EditText(this);start.setHint("Ng\u00e0y \u0111i (yyyy-MM-dd)");end.setHint("Ng\u00e0y v\u1ec1 (yyyy-MM-dd)");
        start.setText(dateOnly(currentStartDate));end.setText(dateOnly(currentEndDate));start.setSingleLine(true);end.setSingleLine(true);panel.addView(start);panel.addView(end);
        MaterialButton pickStart=new MaterialButton(this);pickStart.setText("Ch\u1ecdn ng\u00e0y \u0111i");panel.addView(pickStart);pickStart.setOnClickListener(v->chooseTripDate(start));
        MaterialButton pickEnd=new MaterialButton(this);pickEnd.setText("Ch\u1ecdn ng\u00e0y v\u1ec1");panel.addView(pickEnd);pickEnd.setOnClickListener(v->chooseTripDate(end));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Th\u1eddi gian chuy\u1ebfn \u0111i").setView(panel).setNegativeButton("H\u1ee7y",null).setPositiveButton("L\u01b0u",null).create();dialog.show();dialog.getButton(-1).setOnClickListener(v->{
            if(paid||!loaded)return;String a=start.getText().toString().trim(),b=end.getText().toString().trim();int count=SchedulePlanningTools.days(a,b);
            if(count<1){end.setError("Ng\u00e0y h\u1ee3p l\u1ec7, t\u1ed1i \u0111a 30 ng\u00e0y.");return;}
            for(StopItem stop:stops)if(stop.dayNumber>count){end.setError("V\u1eabn c\u00f2n \u0111i\u1ec3m d\u1eebng sau ng\u00e0y "+count+"; h\u00e3y chuy\u1ec3n \u0111i\u1ec3m tr\u01b0\u1edbc.");return;}
            currentStartDate=a;currentEndDate=b;totalDays=count;if(activeDay>count)activeDay=count;dialog.dismiss();persistStopsToServer("\u0110\u00e3 l\u01b0u ng\u00e0y \u0111i/v\u1ec1.");});
    }
    private String dateOnly(String date){return date==null?"":date.length()>=10?date.substring(0,10):date;}
    private void chooseTripDate(EditText field){java.util.Calendar c=SchedulePlanningTools.date(field.getText().toString());if(c==null)c=java.util.Calendar.getInstance();new android.app.DatePickerDialog(this,(v,y,m,d)->field.setText(String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d)),c.get(java.util.Calendar.YEAR),c.get(java.util.Calendar.MONTH),c.get(java.util.Calendar.DAY_OF_MONTH)).show();}
    private void openNotebook(){
        final String key="notes:"+itineraryId;final var prefs=getSharedPreferences("greensteps_trip_notebook",MODE_PRIVATE);final SchedulePlanningTools.Notebook book;
        SchedulePlanningTools.Notebook stored=null;try{stored=draftGson.fromJson(prefs.getString(key,"{}"),SchedulePlanningTools.Notebook.class);}catch(Exception ignored){} book=stored==null?new SchedulePlanningTools.Notebook():stored;if(book.checklist==null)book.checklist=new ArrayList<>();
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(20,10,20,10);scroll.addView(panel);
        TextView local=new TextView(this);local.setText("S\u1ed5 tay v\u00e0 checklist l\u01b0u ri\u00eang tr\u00ean thi\u1ebft b\u1ecb n\u00e0y, kh\u00f4ng \u0111\u1ed3ng b\u1ed9.");panel.addView(local);
        EditText notes=new EditText(this);notes.setMinLines(3);notes.setHint("Ghi ch\u00fa chung chuy\u1ebfn \u0111i");notes.setText(book.note);panel.addView(notes);
        LinearLayout checks=new LinearLayout(this);checks.setOrientation(LinearLayout.VERTICAL);panel.addView(checks);
        Runnable render=()->{checks.removeAllViews();for(var item:book.checklist){LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);android.widget.CheckBox box=new android.widget.CheckBox(this);box.setText(item.text);box.setChecked(item.done);box.setOnCheckedChangeListener((v,checked)->item.done=checked);row.addView(box,new LinearLayout.LayoutParams(0,-2,1));MaterialButton remove=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);remove.setText("X\u00f3a");row.addView(remove);remove.setOnClickListener(v->{book.checklist.remove(item);checks.removeView(row);});checks.addView(row);}};
        EditText entry=new EditText(this);entry.setHint("Th\u00eam vi\u1ec7c c\u1ea7n l\u00e0m");entry.setSingleLine(true);panel.addView(entry);MaterialButton add=new MaterialButton(this);add.setText("+ Th\u00eam");panel.addView(add);add.setOnClickListener(v->{String text=entry.getText().toString().trim();if(!text.isEmpty()&&book.checklist.size()<100){book.checklist.add(new SchedulePlanningTools.Check(text));entry.setText("");render.run();}});render.run();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("S\u1ed5 tay chuy\u1ebfn \u0111i").setView(scroll).setNegativeButton("H\u1ee7y",null).setPositiveButton("L\u01b0u",null).create();dialog.show();dialog.getButton(-1).setOnClickListener(v->{book.note=notes.getText().toString();if(prefs.edit().putString(key,draftGson.toJson(book)).commit()){dialog.dismiss();Toast.makeText(this,"\u0110\u00e3 l\u01b0u tr\u00ean m\u00e1y",Toast.LENGTH_SHORT).show();}else Toast.makeText(this,"Ch\u01b0a l\u01b0u \u0111\u01b0\u1ee3c s\u1ed5 tay",Toast.LENGTH_SHORT).show();});
    }
    private int stopGap(StopItem a,StopItem b){Object type=a.metadata.get("type");String t=type instanceof JsonElement&&((JsonElement)type).isJsonPrimitive()?((JsonElement)type).getAsString():String.valueOf(type);return SchedulePlanningTools.gap(t,a.lat,a.lng,b.lat,b.lng);}
    private void showTimeConflicts(){
        StringBuilder report=new StringBuilder();Map<StopItem,Integer> proposed=new java.util.LinkedHashMap<>();Map<Integer,StopItem> last=new HashMap<>();Map<Integer,Integer> previous=new HashMap<>();boolean possible=true;
        for(StopItem stop:stops){int day=stop.dayNumber;if(activeDay!=0&&day!=activeDay)continue;int actual=SchedulePlanningTools.minutes(stop.time);if(actual<0){possible=false;report.append("Ng\u00e0y ").append(day).append(": gi\u1edd kh\u00f4ng h\u1ee3p l\u1ec7 - ").append(stop.title).append("\n");continue;}StopItem before=last.get(day);if(before!=null){int gap=stopGap(before,stop),beforeActual=SchedulePlanningTools.minutes(before.time);if(actual-beforeActual<gap)report.append("Ng\u00e0y ").append(day).append(": ").append(before.title).append(" > ").append(stop.title).append(" (c\u1ea7n ~").append(gap).append(" ph\u00fat)\n");int adjusted=SchedulePlanningTools.nextTime(previous.get(day),actual,gap);if(adjusted<0){possible=false;}else{if(adjusted!=actual)proposed.put(stop,adjusted);actual=adjusted;}}last.put(day,stop);previous.put(day,actual);}
        if(report.length()==0){new AlertDialog.Builder(this).setTitle("Ki\u1ec3m tra gi\u1edd").setMessage("Kh\u00f4ng ph\u00e1t hi\u1ec7n gi\u1edd ch\u1ed3ng theo \u01b0\u1edbc t\u00ednh.").setPositiveButton("OK",null).show();return;}
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Gi\u1edd c\u00f3 th\u1ec3 b\u1ecb ch\u1ed3ng").setMessage(report+"\nTh\u1eddi gian tham quan v\u00e0 di chuy\u1ec3n l\u00e0 \u01b0\u1edbc t\u00ednh.").setNegativeButton("\u0110\u00f3ng",null);
        if(possible&&!paid&&!proposed.isEmpty())dialog.setPositiveButton("T\u1ef1 \u0111i\u1ec1u ch\u1ec9nh",(d,w)->{if(paid)return;for(var e:proposed.entrySet())e.getKey().time=SchedulePlanningTools.clock(e.getValue());persistStopsToServer("\u0110\u00e3 \u0111i\u1ec1u ch\u1ec9nh gi\u1edd theo \u01b0\u1edbc t\u00ednh.");});dialog.show();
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
            act.put("day", s.dayNumber);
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
        req.imageUrl = itineraryCoverUrl;
        req.startDate = currentStartDate;
        req.endDate = currentEndDate;
        dirty = true;
        binding.btnPayScheduleWallet.setEnabled(false);
        if (localDraft) {
            boolean ok = new com.greensteps.mobile.data.local.LocalTourDraftStore(this).save(req);
            dirty = !ok;
            binding.btnPayScheduleWallet.setEnabled(ok);
            if (ok) Toast.makeText(this, "Đã lưu trên máy", Toast.LENGTH_SHORT).show();
            else com.google.android.material.snackbar.Snackbar.make(binding.getRoot(),
                    "Chưa lưu được bản nháp trên máy.",com.google.android.material.snackbar.Snackbar.LENGTH_INDEFINITE)
                    .setAction("Thử lại",v -> persistStopsToServer("Đã lưu lịch trình.")).show();
            return;
        }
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
        binding.tvSchedActivities.setText(FormatUtils.safeText(currentDestination,"Đa điểm")+" · "+totalDays+" ngày · "+stops.size()+" điểm dừng");
        binding.editorCoverTitle.setText(currentTitle);
        binding.btnEditorCover.setVisibility(paid?View.GONE:View.VISIBLE);
        binding.btnEditorInvite.setVisibility(paid?View.GONE:View.VISIBLE);
        binding.btnAddStop.setEnabled(loaded&&!paid);
        binding.btnEditorSearch.setEnabled(loaded&&!paid);
        loadCover();
        refreshDayPicker();
        stopAdapter.notifyDataSetChanged();
        loadStoredStopPhotos();
        if (mapMode) renderScheduleMarkersOnMap();
    }

    private int sheetDp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void setupScheduleSheet() {
        scheduleSheetBehavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(binding.scheduleSheet);
        scheduleSheetBehavior.setFitToContents(false);
        scheduleSheetBehavior.setHideable(false);
        scheduleSheetBehavior.setSkipCollapsed(false);
        scheduleSheetBehavior.setDraggable(true);
        scheduleSheetBehavior.setExpandedOffset(0);
        scheduleSheetBehavior.setHalfExpandedRatio(.56f);
        scheduleSheetBehavior.setPeekHeight(sheetDp(106));
        binding.panelScheduleList.setNestedScrollingEnabled(true);
        binding.panelMapContainer.setVisibility(View.VISIBLE);
        binding.scheduleSheet.setVisibility(View.VISIBLE);
        Runnable cycle = () -> {
            int state = scheduleSheetBehavior.getState();
            if (state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED)
                scheduleSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);
            else if (state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED)
                scheduleSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
            else scheduleSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED);
        };
        binding.dayHeaderSummary.setOnClickListener(v -> cycle.run());
        binding.scheduleDragHandle.setOnClickListener(v -> cycle.run());
        binding.scheduleDragHandle.setContentDescription("Kéo lên hoặc xuống để đổi chiều cao lịch trình");
        scheduleSheetBehavior.addBottomSheetCallback(new com.google.android.material.bottomsheet.BottomSheetBehavior.BottomSheetCallback() {
            @Override public void onStateChanged(@NonNull View sheet, int state) {
                if(state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED)
                    binding.btnToggleMapView.setText("Xem lịch trình");
                else if(state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
                        || state == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED)
                    binding.btnToggleMapView.setText("Xem bản đồ");
                updateSheetMapPadding();
            }
            @Override public void onSlide(@NonNull View sheet, float slideOffset) {
                updateSheetMapPadding();
            }
        });
        binding.editorDayHeader.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (b-t>0) scheduleSheetBehavior.setPeekHeight(b-t+sheetDp(4));
        });
        binding.editorMapSheet.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            scheduleSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HALF_EXPANDED);
            googleMaps.start();
            updateSheetMapPadding();
        });
    }

    private void updateSheetMapPadding() {
        if (googleMaps == null || binding.editorMapSheet.getHeight() <= 0) return;
        int height=binding.editorMapSheet.getHeight();
        int exposed=Math.max(0,binding.scheduleSheet.getTop());
        int covered=Math.max(0,height-exposed);
        // Reduce visible map controls/camera region to the exposed portion. Never pass
        // a negative or zero usable viewport to Google Maps when the sheet is expanded.
        int top=Math.min(sheetDp(106),Math.max(0,exposed-sheetDp(90)));
        int bottom=Math.min(covered,Math.max(0,height-top-sheetDp(70)));
        googleMaps.setPaddingPx(top,bottom);
    }

    private void toggleMapMode(boolean showMap) {
        if(scheduleSheetBehavior==null)return;
        scheduleSheetBehavior.setState(showMap
                ? com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED
                : com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        if(showMap) googleMaps.start();
    }

    private void loadDetail() {
        if (itineraryId == null) return;
        if (localDraft) {
            var draft = new com.greensteps.mobile.data.local.LocalTourDraftStore(this).load(itineraryId);
            if (draft == null) {
                binding.tvSchedMetrics.setText("Không tìm thấy bản nháp trên máy.");
                return;
            }
            loaded = true;
            currentTitle = draft.name;
            itineraryCoverUrl=draft.imageUrl;
            loadSourceCover();
            currentDestination = draft.destination;
            totalDays = Math.max(1, draft.days);
            currentStartDate = draft.startDate; currentEndDate = draft.endDate;
            binding.tvSchedTitle.setText("Chỉnh sửa lịch trình");
            binding.btnAddStop.setEnabled(true);
            binding.btnPayScheduleWallet.setEnabled(true);
            stops.clear();
            if (draft.daysData != null) for (int day = 0; day < draft.daysData.size(); day++) {
                var rows = draft.daysData.get(day);
                if (rows != null) for (var row : rows) addStopFromJson(draftGson.toJsonTree(row), day + 1);
            }
            refreshSummaryAndList(draft.totalCost, draft.totalCarbon);
            return;
        }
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
                    itineraryCoverUrl=d.imageUrl;
                    currentStartDate = d.startDate; currentEndDate = d.endDate;
                    if (d.destination != null && !d.destination.isEmpty()) currentDestination = d.destination;
                    binding.tvSchedTitle.setText("Chỉnh sửa lịch trình");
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
        if (localDraft) {
            for (var entry : obj.entrySet()) item.metadata.put(entry.getKey(), entry.getValue());
        } else for (String key : new String[]{"id","type","is_shared","is_partner","isShared","isPartner","description","icon","img","image","image_url","imageUrl","photoUrl","photo_url","thumbnail","photos","images","gallery","serviceId","service_id","greenServiceId","placeId","place_id","rating","reviews","provider","source","note"})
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

    private void centerScheduleMap(GeoPoint point) {
        binding.mapSchedule.getController().animateTo(point);
        googleMaps.center(point, Motion.enabled());
    }

    private boolean locateStopAt(GeoPoint point) {
        if (locatingStopIndex < 0 || locatingStopIndex >= stops.size()) return false;
        StopItem target = stops.get(locatingStopIndex);
        target.lat = point.getLatitude();
        target.lng = point.getLongitude();
        locatingStopIndex = -1;
        binding.bannerLocateMode.setVisibility(View.GONE);
        persistStopsToServer("Đã cập nhật tọa độ mới cho " + target.title);
        return true;
    }

    private void renderScheduleMarkersOnMap() {
        int version = ++routeVersion;
        binding.mapSchedule.getOverlays().clear();
        List<GoogleMapsRenderer.Pin> nativePins = new ArrayList<>();
        googleMaps.clear();

        // Click-to-locate overlay (Group 5)
        binding.mapSchedule.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                return locateStopAt(p);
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
            if (activeDay != 0 && s.dayNumber != activeDay) continue;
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
            var stopIcon = MapMarkerHelper.createNumberedPin(this, idx++, s.title);
            m.setIcon(stopIcon);
            Runnable showStop = () -> {
                if (locateStopAt(gp)) return;
                FullApiModels.MapPlaceItem fake = new FullApiModels.MapPlaceItem();
                fake.title = s.title;
                fake.address = s.location;
                fake.lat = s.lat;
                fake.lng = s.lng;
                fake.hours = "Khung giờ: " + s.time;
                openPlaceDetailSheet(fake, true);
            };
            m.setOnMarkerClickListener((marker, mapView) -> { showStop.run(); return true; });
            binding.mapSchedule.getOverlays().add(m);
            nativePins.add(new GoogleMapsRenderer.Pin(gp, s.title, stopIcon, showStop));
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
            var extraIcon = MapMarkerHelper.createNumberedPin(this, eIdx++, pl.getDisplayName());
            em.setIcon(extraIcon);
            var extraPoint = new GeoPoint(pl.lat, pl.lng);
            Runnable showPlace = () -> {
                if (!locateStopAt(extraPoint)) openPlaceDetailSheet(pl, false);
            };
            em.setOnMarkerClickListener((marker, mapView) -> { showPlace.run(); return true; });
            binding.mapSchedule.getOverlays().add(em);
            nativePins.add(new GoogleMapsRenderer.Pin(extraPoint, pl.getDisplayName(), extraIcon, showPlace));
        }

        googleMaps.setPins(nativePins);
        if (firstPoint != null && searchPins.isEmpty()) centerScheduleMap(firstPoint);

        if (routePts.size() >= 2) {
            FullApiModels.LatLngPoint origin = routePts.get(0);
            FullApiModels.LatLngPoint dest = routePts.get(routePts.size() - 1);
            List<FullApiModels.LatLngPoint> wp = routePts.size() > 2 ? routePts.subList(1, routePts.size() - 1) : new ArrayList<>();
            ApiClient.get(this).computeMapRoute(new FullApiModels.RouteRequest(origin, dest, wp, "DRIVE"))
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
                            googleMaps.setRoute(linePts, Color.parseColor("#055E44"), 7f);
                            binding.mapSchedule.invalidate();
                        }

                        @Override
                        public void onFailure(@NonNull Call<FullApiModels.RouteResponse> call, @NonNull Throwable t) { if (version == routeVersion && !isDestroyed()) Toast.makeText(ScheduleEditorActivity.this,"Không tải được tuyến đường.",Toast.LENGTH_SHORT).show(); }
                    });
        }
        binding.mapSchedule.invalidate();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (googleMaps != null) googleMaps.lowMemory();
    }

    @Override
    protected void onResume() {
        super.onResume();
        binding.mapSchedule.onResume();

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
