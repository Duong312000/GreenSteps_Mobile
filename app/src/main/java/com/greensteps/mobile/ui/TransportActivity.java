package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityTransportBinding;
import com.greensteps.mobile.databinding.ItemTransportCardBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class TransportActivity extends AppCompatActivity {

    private ActivityTransportBinding binding;
    private final List<FullApiModels.TransportItem> transportItems = new ArrayList<>();
    private final List<FullApiModels.TransportBookingItem> bookingItems = new ArrayList<>();
    private TransportPilotUi pilotUi;
    private final List<com.greensteps.mobile.data.network.TransportPilotApi.Order> pilotOrders=new ArrayList<>();
    private boolean pilotOrdersFresh;
    private int mode = 0; // 0=trips, 1=rentals, 2=my bookings
    private RecyclerView.Adapter<VH> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTransportBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());
        if(com.greensteps.mobile.BuildConfig.PILOT_CHECKOUT)pilotUi=new TransportPilotUi(this,getIntent().getBooleanExtra("guest_mode",false));

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemTransportCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                if(mode==2&&pilotUi!=null){
                    var o=pilotOrders.get(position);
                    holder.b.tvTransportTitle.setText(o.details==null?"Đơn xe":o.details.name);
                    holder.b.tvTransportSubtitle.setText(RidePlan.display(o.serviceStart)+" • "+(pilotOrdersFresh?"":"Bản lưu • ")+TransportPilotUi.status(o));
                    holder.b.tvTransportPrice.setText(o.pricing==null?"":FormatUtils.formatVnd(o.pricing.total));
                    Glide.with(holder.itemView).clear(holder.b.ivTransportThumb);
                    holder.b.ivTransportThumb.setVisibility(View.GONE);
                    holder.b.btnTransportAction.setVisibility(View.VISIBLE);
                    holder.b.btnTransportAction.setText("Xem đơn");
                    holder.b.btnTransportAction.setOnClickListener(v->pilotUi.open(o,TransportActivity.this::loadMyBookings));
                    holder.itemView.setOnClickListener(v->pilotUi.open(o,TransportActivity.this::loadMyBookings));
                } else if (mode == 2) {
                    FullApiModels.TransportBookingItem b = bookingItems.get(position);
                    holder.b.tvTransportTitle.setText(FormatUtils.safeText(b.title, "Vé xe #" + b.id));
                    holder.b.tvTransportSubtitle.setText(RidePlan.display(b.date) + " · " + RidePlan.status(b.status));
                    holder.b.tvTransportPrice.setText(b.amount != null ? FormatUtils.formatVnd(b.amount) : "Đã đặt");
                    Glide.with(holder.itemView).clear(holder.b.ivTransportThumb);
                    holder.b.ivTransportThumb.setVisibility(View.GONE);
                    holder.b.btnTransportAction.setVisibility(b.can_cancel && b.id != null ? View.VISIBLE : View.GONE);
                    holder.b.btnTransportAction.setText("Hủy vé");
                    holder.b.btnTransportAction.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(TransportActivity.this)
                            .setTitle("Hủy vé xe này?").setMessage(b.title)
                            .setNegativeButton("Giữ vé", null).setPositiveButton("Hủy vé", (dialog, which) -> cancelBooking(b.id)).show());
                    holder.itemView.setOnClickListener(null);
                } else {
                    FullApiModels.TransportItem t = transportItems.get(position);
                    holder.b.tvTransportTitle.setText(t.getDisplayTitle());
                    holder.b.tvTransportSubtitle.setText(t.getDisplaySubtitle());
                    holder.b.tvTransportPrice.setText(FormatUtils.formatVnd(t.getPriceValue()) + (mode == 1 ? " / ngày" : " / vé"));
                    holder.b.btnTransportAction.setVisibility(View.GONE);
                    String img = t.getDisplayImage();
                    String area = t.getDisplaySubtitle();
                    int landscape = area == null ? 0 : area.contains("Đà Lạt") ? R.drawable.gs_dalat :
                            area.contains("Hội An") ? R.drawable.gs_hoian : area.contains("Đà Nẵng") ? R.drawable.gs_danang :
                            area.contains("Phú Yên") ? R.drawable.gs_coast : 0;
                    holder.b.ivTransportThumb.setVisibility(View.VISIBLE);
                    holder.b.ivTransportThumb.setContentDescription(img.isEmpty() ? "Minh họa khu vực " + area : t.getDisplayTitle());
                    Glide.with(TransportActivity.this)
                            .load(img.isEmpty() ? Integer.valueOf(landscape == 0 ? R.drawable.gs_horizon : landscape) : (Object) img)
                            .placeholder(R.color.gs_surface_subtle)
                            .error(R.drawable.gs_horizon)
                            .centerCrop()
                            .transition(Motion.photoFade()).into(holder.b.ivTransportThumb);
                    holder.itemView.setOnClickListener(v -> {
                        Intent i = new Intent(TransportActivity.this, TransportDetailActivity.class);
                        i.putExtra("image", img);
                    i.putExtra("id", t.getId());
                        i.putExtra("kind", mode == 0 ? "trip" : "rental");
                        i.putExtra("title", t.getDisplayTitle());
                        i.putExtra("price", t.getPriceValue());
                        i.putExtra("changeBookingId",getIntent().getStringExtra("changeBookingId"));i.putExtra("changeCapability",getIntent().getStringExtra("changeCapability"));i.putExtra("guest_mode",getIntent().getBooleanExtra("guest_mode",false));
                        startActivity(i);
                    });
                }
            }

            @Override
            public int getItemCount() {
                return mode == 2 ? (pilotUi!=null?pilotOrders.size():bookingItems.size()) : transportItems.size();
            }
        };

        binding.rvTransport.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.rvTransport.setAdapter(adapter);

        binding.cgTransport.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chipTrips) {
                mode = 0;
                loadTrips();
            } else if (id == R.id.chipRentals) {
                mode = 1;
                loadRentals();
            } else {
                mode = 2;
                loadMyBookings();
            }
        });

        if (getIntent().getBooleanExtra("orders",false)) binding.cgTransport.check(R.id.chipMyTransportBookings);
        else if("trip".equals(getIntent().getStringExtra("changeKind")))binding.cgTransport.check(R.id.chipTrips);
        else binding.cgTransport.check(R.id.chipRentals);
    }

    private int requestVersion;
    private String areaFilter;
    private final androidx.activity.result.ActivityResultLauncher<Intent> login = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (mode == 2) loadMyBookings();
            });

    private void showRentals(List<FullApiModels.TransportItem> list) {
        java.util.LinkedHashSet<String> areas = new java.util.LinkedHashSet<>();
        areas.add(null);
        for (FullApiModels.TransportItem item : list)
            if (item.pickupLocation != null && !item.pickupLocation.trim().isEmpty()) areas.add(item.pickupLocation);
        if (!areas.contains(areaFilter)) areaFilter = null;
        binding.areas.removeAllViews();
        for (String area : areas) {
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(this);
            chip.setId(View.generateViewId());
            chip.setText(area == null ? "Tất cả" : area);
            chip.setCheckable(true);
            binding.areas.addView(chip);
            chip.setChecked(java.util.Objects.equals(area,areaFilter));
            chip.setOnClickListener(v -> {
                areaFilter = area;
                applyArea(list);
            });
        }
        binding.areaScroll.setVisibility(areas.size() > 2 ? View.VISIBLE : View.GONE);
        applyArea(list);
    }

    private void applyArea(List<FullApiModels.TransportItem> list) {
        transportItems.clear();
        for (FullApiModels.TransportItem item : list)
            if (areaFilter == null || areaFilter.equals(item.pickupLocation)) transportItems.add(item);
        if (areaFilter == null) java.util.Collections.sort(transportItems, (a,b) ->
                String.valueOf(a.pickupLocation).compareToIgnoreCase(String.valueOf(b.pickupLocation)));
        adapter.notifyDataSetChanged();
        binding.rvTransport.scrollToPosition(0);
    }

    private void loadTrips() {
        int version = ++requestVersion;
        binding.areaScroll.setVisibility(View.GONE);
        binding.tvTransportEmpty.setOnClickListener(null);
        transportItems.clear();
        bookingItems.clear();
        adapter.notifyDataSetChanged();
        ListFeedback.loading(binding.tvTransportEmpty, binding.pbTransport);
        binding.tvTransportEmpty.setVisibility(View.GONE);
        ApiClient.get(this).getTransportTrips().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.TransportListResponse> call,
                                   @NonNull Response<FullApiModels.TransportListResponse> response) {
                if (version != requestVersion) return;
                binding.pbTransport.setVisibility(View.GONE);
                transportItems.clear();
                if (!(response.isSuccessful() && response.body() != null)) {
                    ListFeedback.retry(binding.tvTransportEmpty, binding.pbTransport, "chuyến xe", TransportActivity.this::loadTrips);
                    return;
                }
                {
                    List<FullApiModels.TransportItem> list = response.body().trips != null
                            ? response.body().trips : response.body().data;
                    if (list != null) transportItems.addAll(list);
                }
                adapter.notifyDataSetChanged();
                binding.tvTransportEmpty.setText("Chưa có chuyến theo tuyến. Chạm để xem xe thuê →");
                binding.tvTransportEmpty.setOnClickListener(v -> binding.cgTransport.check(R.id.chipRentals));
                binding.tvTransportEmpty.setVisibility(transportItems.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.TransportListResponse> call, @NonNull Throwable t) {
                if (version != requestVersion) return;
                ListFeedback.retry(binding.tvTransportEmpty, binding.pbTransport, "chuyến xe", TransportActivity.this::loadTrips);
            }
        });
    }

    private void loadRentals() {
        int version = ++requestVersion;
        binding.areaScroll.setVisibility(View.GONE);
        binding.tvTransportEmpty.setOnClickListener(null);
        transportItems.clear();
        bookingItems.clear();
        adapter.notifyDataSetChanged();
        ListFeedback.loading(binding.tvTransportEmpty, binding.pbTransport);
        binding.tvTransportEmpty.setVisibility(View.GONE);
        ApiClient.get(this).getTransportRentals().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.TransportListResponse> call,
                                   @NonNull Response<FullApiModels.TransportListResponse> response) {
                if (version != requestVersion) return;
                binding.pbTransport.setVisibility(View.GONE);
                transportItems.clear();
                if (!(response.isSuccessful() && response.body() != null)) {
                    ListFeedback.retry(binding.tvTransportEmpty, binding.pbTransport, "xe cho thuê", TransportActivity.this::loadRentals);
                    return;
                }
                {
                    List<FullApiModels.TransportItem> list = response.body().rentals != null
                            ? response.body().rentals : response.body().data;
                    if (list != null) showRentals(list);
                }
                binding.tvTransportEmpty.setText("Chưa có xe thuê khả dụng.");
                binding.tvTransportEmpty.setVisibility(transportItems.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.TransportListResponse> call, @NonNull Throwable t) {
                if (version != requestVersion) return;
                ListFeedback.retry(binding.tvTransportEmpty, binding.pbTransport, "xe cho thuê", TransportActivity.this::loadRentals);
            }
        });
    }

    private void loadMyBookings() {
        int version = ++requestVersion;
        binding.areaScroll.setVisibility(View.GONE);
        binding.tvTransportEmpty.setOnClickListener(null);
        transportItems.clear();
        bookingItems.clear();
        adapter.notifyDataSetChanged();
        ListFeedback.loading(binding.tvTransportEmpty, binding.pbTransport);
        binding.tvTransportEmpty.setVisibility(View.GONE);
        if(pilotUi!=null){
            pilotOrders.clear();adapter.notifyDataSetChanged();
            pilotUi.orders((rows,fresh)->{if(version!=requestVersion)return;binding.pbTransport.setVisibility(View.GONE);pilotOrders.clear();pilotOrders.addAll(rows);pilotOrdersFresh=fresh;adapter.notifyDataSetChanged();binding.tvTransportEmpty.setText("Chưa có đơn xe đã lưu.");binding.tvTransportEmpty.setVisibility(rows.isEmpty()?View.VISIBLE:View.GONE);});return;
        }
        if (!new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn()) {
            binding.pbTransport.setVisibility(View.GONE);
            binding.tvTransportEmpty.setText("Đăng nhập để xem vé và đơn thuê xe  →");
            binding.tvTransportEmpty.setVisibility(View.VISIBLE);
            binding.tvTransportEmpty.setOnClickListener(v -> login.launch(new Intent(this,AuthActivity.class)));
            return;
        }
        ApiClient.get(this).getMyTransportBookings().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<FullApiModels.TransportBookingsResponse> call,
                                   @NonNull Response<FullApiModels.TransportBookingsResponse> response) {
                if (version != requestVersion) return;
                binding.pbTransport.setVisibility(View.GONE);
                bookingItems.clear();
                if (!(response.isSuccessful() && response.body() != null)) {
                    ListFeedback.retry(binding.tvTransportEmpty, binding.pbTransport, "vé xe của bạn", TransportActivity.this::loadMyBookings);
                    return;
                }
                {
                    List<FullApiModels.TransportBookingItem> list = response.body().bookings != null
                            ? response.body().bookings : response.body().data;
                    if (list != null) bookingItems.addAll(list);
                }
                adapter.notifyDataSetChanged();
                binding.tvTransportEmpty.setText("Bạn chưa đặt vé xe nào.");
                binding.tvTransportEmpty.setVisibility(bookingItems.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<FullApiModels.TransportBookingsResponse> call, @NonNull Throwable t) {
                if (version != requestVersion) return;
                ListFeedback.retry(binding.tvTransportEmpty, binding.pbTransport, "vé xe của bạn", TransportActivity.this::loadMyBookings);
            }
        });
    }

    private void cancelBooking(String id) {
        if (id == null) return;
        ApiClient.get(this).cancelTransportBooking(id).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                Toast.makeText(TransportActivity.this,
                        response.isSuccessful() ? "Đã hủy vé xe." : "Không hủy được vé.", Toast.LENGTH_SHORT).show();
                if (response.isSuccessful() && mode == 2) loadMyBookings();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { Toast.makeText(TransportActivity.this, "Chưa rõ kết quả hủy. Hãy tải lại đơn xe.", Toast.LENGTH_LONG).show(); }
        });
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemTransportCardBinding b;

        VH(ItemTransportCardBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
