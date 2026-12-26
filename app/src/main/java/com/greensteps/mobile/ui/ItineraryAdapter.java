package com.greensteps.mobile.ui;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.databinding.ItemItineraryBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;

public class ItineraryAdapter extends RecyclerView.Adapter<ItineraryAdapter.VH> {
    public interface OnDeleteListener {
        void onDelete(ItineraryModels.ItineraryItem item);
        void onOpenDetail(ItineraryModels.ItineraryItem item);
    }

    private final List<ItineraryModels.ItineraryItem> items = new ArrayList<>();
    private final OnDeleteListener deleteListener;

    public ItineraryAdapter(OnDeleteListener deleteListener) {
        this.deleteListener = deleteListener;
    }

    public void submitList(List<ItineraryModels.ItineraryItem> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(ItemItineraryBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        ItineraryModels.ItineraryItem item = items.get(position);
        holder.binding.tvItinTitle.setText(FormatUtils.safeText(item.title, "Lịch trình GreenSteps"));
        String dest = FormatUtils.safeText(item.destination, "Việt Nam");
        String days = FormatUtils.safeText(item.days, "Tùy chỉnh");
        int photo = DestinationCarouselAdapter.photo(dest);
        holder.binding.tripCover.setVisibility(photo == 0 ? android.view.View.GONE : android.view.View.VISIBLE);
        if (photo != 0) com.bumptech.glide.Glide.with(holder.itemView).load(photo).centerCrop().transition(Motion.photoFade()).into(holder.binding.tripCover);
        if (days.matches("[0-9]+")) days += " ngày";
        holder.binding.tvItinMeta.setText(dest + " • " + days + (item.localOnly ? "\nBản nháp trên máy" : ""));
        holder.binding.btnDeleteItin.setOnClickListener(v -> {
            if (deleteListener != null) deleteListener.onDelete(item);
        });
        holder.itemView.setOnClickListener(v -> {
            if (deleteListener != null) deleteListener.onOpenDetail(item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemItineraryBinding binding;

        VH(ItemItineraryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
