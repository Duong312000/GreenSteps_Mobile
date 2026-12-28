package com.greensteps.mobile.ui;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.appcompat.widget.PopupMenu;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.greensteps.mobile.R;
import com.greensteps.mobile.config.AppConfig;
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
        holder.binding.tvItinTitle.setText(FormatUtils.safeText(item.title, "L\u1ecbch tr\u00ecnh GreenSteps"));
        String dest = FormatUtils.safeText(item.destination, "Ch\u01b0a ch\u1ecdn \u0111i\u1ec3m \u0111\u1ebfn");
        String days = FormatUtils.safeText(item.days, "T\u00f9y ch\u1ec9nh");
        if (days.matches("[0-9]+")) days += " ng\u00e0y";
        holder.binding.tvItinMeta.setText(dest + " \u00b7 " + days);
        holder.binding.tvItinState.setText(item.localOnly ? "B\u1ea3n nh\u00e1p tr\u00ean m\u00e1y" : "L\u1ecbch tr\u00ecnh tr\u1ef1c tuy\u1ebfn");

        Glide.with(holder.itemView).clear(holder.binding.tripCover);
        holder.binding.tripCover.setImageDrawable(null);
        String imageUrl = AppConfig.resolveImageUrl(item.imageUrl);
        if (!imageUrl.isEmpty()) {
            Glide.with(holder.itemView).load(imageUrl).centerCrop().transition(Motion.photoFade())
                    .into(holder.binding.tripCover);
        }

        holder.binding.btnMoreItin.setOnClickListener(v -> {
            if (deleteListener == null) return;
            PopupMenu menu = new PopupMenu(v.getContext(), v);
            android.view.MenuItem open = menu.getMenu().add("M\u1edf l\u1ecbch tr\u00ecnh");
            android.view.MenuItem delete = menu.getMenu().add(R.string.ui_btn_delete_itin);
            menu.setOnMenuItemClickListener(action -> {
                if (action == open) deleteListener.onOpenDetail(item);
                else if (action == delete) deleteListener.onDelete(item);
                return true;
            });
            menu.show();
        });
        holder.itemView.setOnClickListener(v -> {
            if (deleteListener != null) deleteListener.onOpenDetail(item);
        });
    }

    @Override
    public void onViewRecycled(@NonNull VH holder) {
        Glide.with(holder.itemView).clear(holder.binding.tripCover);
        holder.binding.tripCover.setImageDrawable(null);
        super.onViewRecycled(holder);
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