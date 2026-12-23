package com.greensteps.mobile.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.FragmentBookingsBinding;
import com.greensteps.mobile.util.NetworkMonitorReceiver;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BookingsFragment extends Fragment {

    private FragmentBookingsBinding binding;
    private BookingAdapter adapter;
    private SessionManager sessionManager;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentBookingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        sessionManager = new SessionManager(requireContext());
        adapter = new BookingAdapter(new BookingAdapter.OnBookingActionListener() {
            @Override
            public void onResumeSepay(BookingModels.BookingItem item) {
                Intent i = new Intent(requireContext(), SepayPaymentActivity.class);
                i.putExtra("bookingId", item.id);
                startActivity(i);
            }

            @Override public void onOpenDetail(BookingModels.BookingItem item) {
                Intent i = new Intent(requireContext(), BookingDetailActivity.class);
                i.putExtra("bookingId", item.id);
                startActivity(i);
            }
        });

        binding.rvBookings.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvBookings.setAdapter(adapter);
        new androidx.recyclerview.widget.ItemTouchHelper(new androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
                0, androidx.recyclerview.widget.ItemTouchHelper.START) {
            @Override public boolean onMove(@NonNull androidx.recyclerview.widget.RecyclerView list,
                    @NonNull androidx.recyclerview.widget.RecyclerView.ViewHolder a, @NonNull androidx.recyclerview.widget.RecyclerView.ViewHolder b) {
                return false;
            }
            @Override public void onSwiped(@NonNull androidx.recyclerview.widget.RecyclerView.ViewHolder row, int direction) {
                int position = row.getBindingAdapterPosition();
                if (binding == null || position < 0 || row.getBindingAdapter() != adapter) return;
                adapter.notifyItemChanged(position);
                if (isResumed()) row.itemView.performClick();
            }
            private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override public void onChildDraw(@NonNull android.graphics.Canvas canvas, @NonNull androidx.recyclerview.widget.RecyclerView list,
                    @NonNull androidx.recyclerview.widget.RecyclerView.ViewHolder row, float x, float y, int action, boolean active) {
                if (x < 0 && binding != null) {
                    paint.setColor(0xff073d32);
                    android.view.View card = row.itemView;
                    float density = list.getResources().getDisplayMetrics().density;
                    canvas.drawRoundRect(card.getLeft(),card.getTop(),card.getRight(),card.getBottom(),16*density,16*density,paint);
                    paint.setColor(0xffffdc73);
                    paint.setTextAlign(android.graphics.Paint.Align.RIGHT);
                    paint.setTextSize(15*list.getResources().getDisplayMetrics().scaledDensity);
                    canvas.drawText(list.getContext().getString(com.greensteps.mobile.R.string.swipe_booking), card.getRight()-16*density,card.getTop()+card.getHeight()/2f,paint);
                }
                super.onChildDraw(canvas,list,row,x,y,action,active);
            }
        }).attachToRecyclerView(binding.rvBookings);
        binding.busOrders.setOnClickListener(v -> startActivity(new Intent(requireContext(),TransportActivity.class).putExtra("orders",true)));
        binding.statusFilter.setOnClickListener(v -> showFilter(true));
        binding.serviceFilter.setOnClickListener(v -> showFilter(false));
        binding.swipeBookings.setOnRefreshListener(this::loadBookings);
    }

    @Override public void onResume() {
        super.onResume();
        loadBookings();
    }

    private final List<BookingModels.BookingItem> allOrders = new ArrayList<>();
    private String status = "";
    private int type;
    private int version;

    private void showFilter(boolean byStatus) {
        List<String> options = new ArrayList<>();
        if (byStatus) {
            options.add("Mọi trạng thái");
            for (BookingModels.BookingItem order : allOrders)
                if (!options.contains(order.displayStatus())) options.add(order.displayStatus());
        } else {
            java.util.Collections.addAll(options, "Tất cả","Tour","Dịch vụ");
        }
        new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle(byStatus ? "Trạng thái đơn" : "Loại dịch vụ")
                .setItems(options.toArray(new String[0]), (d,i) -> {
                    if (byStatus) {
                        status = i == 0 ? "" : options.get(i);
                        binding.statusFilter.setText(options.get(i));
                    } else {
                        type = i;
                        binding.serviceFilter.setText(options.get(i));
                    }
                    renderOrders();
                }).show();
    }

    private void renderOrders() {
        List<BookingModels.BookingItem> selected = new ArrayList<>();
        for (BookingModels.BookingItem b : allOrders) {
            if (!status.isEmpty() && !status.equals(b.displayStatus())) continue;
            if (type == 1 && !"tour".equals(b.type) || type == 2 && !"service".equals(b.type)) continue;
            selected.add(b);
        }
        adapter.submitList(selected);
        binding.tvBookingsEmpty.setText(allOrders.isEmpty() ? "Bạn chưa có đơn đặt chỗ." : "Không có đơn phù hợp với bộ lọc.");
        binding.tvBookingsEmpty.setVisibility(selected.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void loadBookings() {
        int request = ++version;
        allOrders.clear();
        adapter.submitList(new ArrayList<>());
        if (!sessionManager.isLoggedIn()) {
            binding.swipeBookings.setRefreshing(false);
            binding.tvBookingsEmpty.setText("Đăng nhập để xem danh sách chuyến đi và vé của bạn.");
            binding.tvBookingsEmpty.setVisibility(View.VISIBLE);
            return;
        }
        if (!NetworkMonitorReceiver.isConnected(requireContext())) {
            binding.swipeBookings.setRefreshing(false);
            binding.tvBookingsEmpty.setText("Cần kết nối mạng để tải danh sách đơn đặt chỗ.");
            binding.tvBookingsEmpty.setVisibility(View.VISIBLE);
            return;
        }

        ApiClient.get(requireContext()).getBookings().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<BookingModels.BookingItem>> call,
                                   @NonNull Response<List<BookingModels.BookingItem>> response) {
                if (binding == null || request != version) return;
                binding.swipeBookings.setRefreshing(false);
                if (response.isSuccessful() && response.body() != null) {
                    List<BookingModels.BookingItem> list = response.body();
                    allOrders.addAll(list);
                    renderOrders();
                } else {
                    binding.tvBookingsEmpty.setText("Không tải được đơn. Kéo xuống để thử lại.");
                    binding.tvBookingsEmpty.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<BookingModels.BookingItem>> call, @NonNull Throwable t) {
                if (binding == null || request != version) return;
                binding.swipeBookings.setRefreshing(false);
                binding.tvBookingsEmpty.setText("Không tải được dữ liệu đơn đặt chỗ.");
                binding.tvBookingsEmpty.setVisibility(View.VISIBLE);
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
