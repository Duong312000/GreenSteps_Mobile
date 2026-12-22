package com.greensteps.mobile.ui;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.databinding.ItemDestinationCardBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;

public class DestinationCarouselAdapter extends RecyclerView.Adapter<DestinationCarouselAdapter.VH> {

    public interface OnDestinationClickListener {
        void onDestinationClick(FullApiModels.GeographyItem item);
    }

    private final List<FullApiModels.GeographyItem> items = new ArrayList<>();
    private final OnDestinationClickListener listener;

    public DestinationCarouselAdapter(OnDestinationClickListener listener) {
        this.listener = listener;
    }

    static int photo(String name) {
        switch (name) {
            case "Đà Lạt": return R.drawable.gs_dalat;
            case "Hội An": return R.drawable.gs_hoian;
            case "Đà Nẵng": return R.drawable.gs_danang;
            case "Phú Yên": return R.drawable.gs_phuyen;
            default: return 0;
        }
    }

    public void submitList(List<FullApiModels.GeographyItem> newItems) {
        items.clear();
        if (newItems != null) {
            {
            for (FullApiModels.GeographyItem item : newItems) {
                if (item.name != null && (photo(item.name) != 0 || !item.getDisplayImage().isEmpty())) {
                    items.add(item);
                }
            }
            java.util.Collections.sort(items, (a, b) -> Boolean.compare(photo(a.name) == 0, photo(b.name) == 0));
        }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemDestinationCardBinding binding = ItemDestinationCardBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        FullApiModels.GeographyItem item = items.get(position);
        holder.binding.tvDestName.setText(FormatUtils.safeText(item.name, "Điểm đến xanh"));
        String region = item.province != null && !item.province.isEmpty()
                ? item.province
                : FormatUtils.safeText(item.region, "Việt Nam");
        holder.binding.tvDestRegion.setText(region);

        int local = photo(item.name);
        String url = item.getDisplayImage();
        Object source = url.isEmpty() ? Integer.valueOf(local) : url;
        Glide.with(holder.itemView)
                .load(source)
                .placeholder(R.color.gs_surface_subtle)
                .error(local == 0 ? R.color.gs_primary : local)
                .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(200))
                .centerCrop()
                .into(holder.binding.ivDestImage);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onDestinationClick(item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemDestinationCardBinding binding;

        VH(ItemDestinationCardBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
