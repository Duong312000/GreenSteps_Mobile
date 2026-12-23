package com.greensteps.mobile.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.databinding.ItemBookingBinding;
import com.greensteps.mobile.domain.BookingStateMachine;
import com.greensteps.mobile.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;

public class BookingAdapter extends RecyclerView.Adapter<BookingAdapter.VH> {

    public interface OnBookingActionListener {
        void onResumeSepay(BookingModels.BookingItem item);

        default void onOpenDetail(BookingModels.BookingItem item) {}
    }

    private final List<BookingModels.BookingItem> items = new ArrayList<>();
    private final OnBookingActionListener listener;

    public BookingAdapter(OnBookingActionListener listener) {
        this.listener = listener;
    }

    public void submitList(List<BookingModels.BookingItem> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(ItemBookingBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        BookingModels.BookingItem b = items.get(position);
        BookingStateMachine.State state = BookingStateMachine.fromBackend(b.status, b.paymentStatus, null);

        holder.binding.ticketId.setText(holder.itemView.getResources().getString(com.greensteps.mobile.R.string.ticket_id,b.id == null ? "—" : b.id));
        holder.binding.tvBookingStatus.setText(b.displayStatus());
        holder.binding.tvBookingDate.setText(FormatUtils.safeText(b.bookingDate, ""));
        holder.binding.tvBookingTitle.setText(b.getDisplayTitle());
        holder.binding.tvBookingAmount.setText(b.value == null ? "Chưa có giá" : FormatUtils.money(b.value));

        if (b.editable() && state == BookingStateMachine.State.PENDING && "sepay".equalsIgnoreCase(b.paymentMethod)) {
            holder.binding.btnBookingAction.setText("Tiếp tục thanh toán");
            holder.binding.btnBookingAction.setVisibility(View.VISIBLE);
            holder.binding.btnBookingAction.setOnClickListener(v -> {
                if (listener != null) listener.onResumeSepay(b);
            });
        } else if (b.editable()) {
            holder.binding.btnBookingAction.setText("Quản lý đơn");
            holder.binding.btnBookingAction.setVisibility(View.VISIBLE);
            holder.binding.btnBookingAction.setOnClickListener(v -> {
                if (listener != null) listener.onOpenDetail(b);
            });
        } else {
            holder.binding.btnBookingAction.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onOpenDetail(b);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemBookingBinding binding;

        VH(ItemBookingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
