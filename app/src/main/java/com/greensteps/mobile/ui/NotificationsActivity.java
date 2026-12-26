package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityNotificationsBinding;
import com.greensteps.mobile.databinding.ItemNotificationBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class NotificationsActivity extends AppCompatActivity {

    private ActivityNotificationsBinding binding;
    private SessionManager sessionManager;
    private final List<FullApiModels.NotificationItem> items = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityNotificationsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        com.greensteps.mobile.util.InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        sessionManager = new SessionManager(this);
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnReadAll.setOnClickListener(v -> markAllRead());
        binding.btnClearAll.setOnClickListener(v -> confirmDelete(null));

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemNotificationBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                FullApiModels.NotificationItem n = items.get(position);
                holder.b.tvNotifTitle.setText(FormatUtils.safeText(n.title, "Thông báo GreenSteps"));
                holder.b.tvNotifBody.setText(FormatUtils.safeText(n.message, ""));
                holder.b.tvNotifStatus.setText(n.read ? "Đã đọc" : "Chưa đọc");
                holder.b.btnDeleteNotification.setOnClickListener(v -> confirmDelete(n));
                holder.itemView.setOnClickListener(v -> {
                    if (!n.read && n.id != null) {
                        markOneRead(n);
                    }
                    openNotification(n);
                });
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };

        binding.rvNotifications.setLayoutManager(new LinearLayoutManager(this));
        binding.rvNotifications.setAdapter(adapter);
    }

    @Override protected void onResume() {
        super.onResume();
        loadNotifications();
    }

    private void openNotification(FullApiModels.NotificationItem n) {
        android.net.Uri link = android.net.Uri.parse(n.link == null ? "" : n.link);
        String booking = link.isHierarchical() ? link.getQueryParameter("bookingId") : null;
        String post = link.isHierarchical() ? link.getQueryParameter("postId") : null;
        if (booking == null && "booking".equals(n.type)) booking = n.referenceId;
        if (post == null && "post".equals(n.type)) post = n.referenceId;
        if (booking != null && !booking.isEmpty()) {
            startActivity(new android.content.Intent(this, BookingDetailActivity.class).putExtra("bookingId",booking));
        } else if (post != null && !post.isEmpty()) {
            startActivity(new android.content.Intent(this, CommunityPostDetailActivity.class)
                    .putExtra("postId",post).putExtra("title",n.title));
        } else {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(FormatUtils.safeText(n.title,"Thông báo"))
                    .setMessage(FormatUtils.safeText(n.message,"Không có nội dung bổ sung."))
                    .setPositiveButton("Đóng",null).show();
        }
    }

    private void loadNotifications() {
        String uid = sessionManager.getUserId();
        if (uid == null || uid.isEmpty()) {
            binding.btnReadAll.setVisibility(View.GONE);
            binding.btnClearAll.setVisibility(View.GONE);
            items.clear();
            adapter.notifyDataSetChanged();
            binding.tvNotifEmpty.setText("Đăng nhập để xem thông báo →");
            binding.tvNotifEmpty.setOnClickListener(v -> startActivity(new android.content.Intent(this, AuthActivity.class)));
            binding.tvNotifEmpty.setVisibility(View.VISIBLE);
            return;
        }
        binding.btnReadAll.setVisibility(View.VISIBLE);
        binding.btnClearAll.setVisibility(View.VISIBLE);
        binding.tvNotifEmpty.setVisibility(View.GONE);
        binding.pbNotif.setVisibility(View.VISIBLE);
        ApiClient.get(this).getUserNotifications(uid).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<List<FullApiModels.NotificationItem>> call,
                                   @NonNull Response<List<FullApiModels.NotificationItem>> response) {
                binding.pbNotif.setVisibility(View.GONE);
                items.clear();
                if (response.isSuccessful() && response.body() != null) {
                    items.addAll(response.body());
                    binding.tvNotifEmpty.setText("Bạn chưa có thông báo.");
                } else binding.tvNotifEmpty.setText("Không tải được thông báo. Chạm để thử lại.");
                binding.tvNotifEmpty.setOnClickListener(v -> loadNotifications());
                adapter.notifyDataSetChanged();
                binding.tvNotifEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<List<FullApiModels.NotificationItem>> call, @NonNull Throwable t) {
                binding.pbNotif.setVisibility(View.GONE);
                binding.tvNotifEmpty.setText("Không tải được hộp thư. Chạm để thử lại.");
                binding.tvNotifEmpty.setOnClickListener(v -> loadNotifications());
                binding.tvNotifEmpty.setVisibility(View.VISIBLE);
            }
        });
    }

    private void markOneRead(FullApiModels.NotificationItem n) {
        ApiClient.get(this).markNotificationRead(n.id).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                if (response.isSuccessful()) {
                    n.read = true;
                    adapter.notifyDataSetChanged();
                }
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { android.widget.Toast.makeText(NotificationsActivity.this, "Không cập nhật được trạng thái đã đọc.", android.widget.Toast.LENGTH_SHORT).show(); }
        });
    }

    private void confirmDelete(FullApiModels.NotificationItem item) {
        String uid = sessionManager.getUserId();
        if (uid == null || uid.isEmpty() || (item == null && items.isEmpty())) return;
        if (item != null && (item.id == null || item.id.isEmpty())) return;
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(item == null ? "Xóa tất cả thông báo?" : "Xóa thông báo?")
                .setMessage("Thao tác này không thể hoàn tác.")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", (d,w) -> {
                    Call<BookingModels.BasicResponse> request = item == null
                            ? ApiClient.get(this).clearNotifications(uid)
                            : ApiClient.get(this).deleteNotification(item.id);
                    request.enqueue(new Callback<>() {
                        @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> call,
                                @NonNull Response<BookingModels.BasicResponse> response) {
                            if (isFinishing()) return;
                            if (response.isSuccessful()) loadNotifications();
                            else showDeleteFailure();
                        }
                        @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) {
                            if (!isFinishing()) showDeleteFailure();
                        }
                    });
                }).show();
    }

    private void showDeleteFailure() {
        android.widget.Toast.makeText(this, "Không xóa được thông báo. Vui lòng thử lại.", android.widget.Toast.LENGTH_SHORT).show();
    }

    private void markAllRead() {
        String uid = sessionManager.getUserId();
        if (uid == null || uid.isEmpty()) return;
        ApiClient.get(this).markAllNotificationsRead(uid).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                if (response.isSuccessful()) {
                    for (FullApiModels.NotificationItem n : items) n.read = true;
                    adapter.notifyDataSetChanged();
                }
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { android.widget.Toast.makeText(NotificationsActivity.this, "Không cập nhật được trạng thái đã đọc.", android.widget.Toast.LENGTH_SHORT).show(); }
        });
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemNotificationBinding b;

        VH(ItemNotificationBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
