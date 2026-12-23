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
    private int mode = 0; // 0=trips, 1=rentals, 2=my bookings
    private RecyclerView.Adapter<VH> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTransportBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemTransportCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                if (mode == 2) {
                    FullApiModels.TransportBookingItem b = bookingItems.get(position);
                    holder.b.tvTransportTitle.setText(FormatUtils.safeText(b.title, "Vé xe #" + b.id));
                    holder.b.tvTransportSubtitle.setText(FormatUtils.safeText(b.date, "") + " • " + FormatUtils.safeText(b.status, "pending"));
                    holder.b.tvTransportPrice.setText(b.amount != null ? FormatUtils.formatVnd(b.amount) : "Đã đặt");
                    Glide.with(holder.itemView).clear(holder.b.ivTransportThumb);
                    holder.b.ivTransportThumb.setVisibility(View.GONE);
                    holder.b.btnTransportAction.setVisibility(View.VISIBLE);
                    holder.b.btnTransportAction.setText("Hủy vé");
                    holder.b.btnTransportAction.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(TransportActivity.this)
                            .setTitle("Hủy vé xe này?").setMessage(b.title)
                            .setNegativeButton("Giữ vé", null).setPositiveButton("Hủy vé", (dialog, which) -> cancelBooking(b.id)).show());
                    holder.itemView.setOnClickListener(null);
                } else {
                    FullApiModels.TransportItem t = transportItems.get(position);
                    holder.b.tvTransportTitle.setText(t.getDisplayTitle());
                    holder.b.tvTransportSubtitle.setText(t.getDisplaySubtitle());
                    holder.b.tvTransportPrice.setText(FormatUtils.formatVnd(t.getPriceValue()));
                    holder.b.btnTransportAction.setVisibility(View.GONE);
                    String img = t.getDisplayImage();
                    holder.b.ivTransportThumb.setVisibility(img.isEmpty() ? View.GONE : View.VISIBLE);
                    Glide.with(TransportActivity.this)
                            .load(img.isEmpty() ? null : img)
                            .placeholder(R.color.gs_surface_subtle)
                            .error(R.color.gs_surface_subtle)
                            .centerCrop()
                            .transition(Motion.photoFade()).into(holder.b.ivTransportThumb);
                    holder.itemView.setOnClickListener(v -> {
                        Intent i = new Intent(TransportActivity.this, TransportDetailActivity.class);
                        i.putExtra("image", img);
                    i.putExtra("id", t.getId());
                        i.putExtra("kind", mode == 0 ? "trip" : "rental");
                        i.putExtra("title", t.getDisplayTitle());
                        i.putExtra("price", t.getPriceValue());
                        startActivity(i);
                    });
                }
            }

            @Override
            public int getItemCount() {
                return mode == 2 ? bookingItems.size() : transportItems.size();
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
        else loadTrips();
    }

    private int requestVersion;

    private void loadTrips() {
        int version = ++requestVersion;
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
                binding.tvTransportEmpty.setText("Chưa có chuyến xe xanh khả dụng.");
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
                    if (list != null) transportItems.addAll(list);
                }
                adapter.notifyDataSetChanged();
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
        transportItems.clear();
        bookingItems.clear();
        adapter.notifyDataSetChanged();
        ListFeedback.loading(binding.tvTransportEmpty, binding.pbTransport);
        binding.tvTransportEmpty.setVisibility(View.GONE);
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
