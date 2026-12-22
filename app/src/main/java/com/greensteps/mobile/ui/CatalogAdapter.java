package com.greensteps.mobile.ui;

import android.view.LayoutInflater;
import android.content.Context;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.network.ApiClient;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.databinding.ItemCatalogBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;

public class CatalogAdapter extends RecyclerView.Adapter<CatalogAdapter.VH> {

    public interface OnItemClickListener {
        void onItemClick(CatalogItem item);
    }

    private final List<CatalogItem> items = new ArrayList<>();
    private final OnItemClickListener listener;

    public CatalogAdapter(OnItemClickListener listener) {
        this.listener = listener;
    }

    private final java.util.Set<String> saved = new java.util.HashSet<>();
    private final java.util.Set<String> pending = new java.util.HashSet<>();
    private int favoriteVersion;

    private String key(CatalogItem item) {
        return (item.isTour ? "tour:" : "service:") + item.id;
    }

    void refreshFavorites(Context context) {
        int version = ++favoriteVersion;
        if (!new SessionManager(context).isLoggedIn()) {
            saved.clear();
            return;
        }
        FavoriteCatalog.load(context, list -> {
            if (version != favoriteVersion || list == null) return;
            saved.clear();
            for (var item : list) saved.add(item.type + ":" + item.targetId);
            notifyDataSetChanged();
        });
    }

    private void toggle(Context context, CatalogItem item) {
        if (!new SessionManager(context).isLoggedIn()) {
            context.startActivity(new android.content.Intent(context,AuthActivity.class));
            return;
        }
        String key = key(item);
        if (!pending.add(key)) return;
        String type = item.isTour ? "tour" : "service";
        boolean remove = saved.contains(key);
        var api = ApiClient.get(context);
        Call<BookingModels.BasicResponse> request = remove ? api.removeFavorite(type,item.id)
                : api.saveFavorite(type,item.id,java.util.Collections.singletonMap("title", item.getDisplayTitle()));
        request.enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                finish(response.isSuccessful() && response.body() != null && response.body().success);
            }
            @Override public void onFailure(@NonNull Call<BookingModels.BasicResponse> call,@NonNull Throwable t) { finish(false); }
            private void finish(boolean ok) {
                pending.remove(key);
                if (ok) {
                    favoriteVersion++;
                    if (remove) saved.remove(key); else saved.add(key);
                } else android.widget.Toast.makeText(context,"Chưa cập nhật được yêu thích.",android.widget.Toast.LENGTH_SHORT).show();
                int index = items.indexOf(item);
                if (index >= 0) notifyItemChanged(index);
            }
        });
    }

    public void submitList(List<CatalogItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCatalogBinding binding = ItemCatalogBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        CatalogItem item = items.get(position);
        boolean active = saved.contains(key(item));
        holder.binding.heart.setVisibility(item.id == null ? android.view.View.GONE : android.view.View.VISIBLE);
        holder.binding.heart.setImageResource(active ? R.drawable.ic_favorite_filled : R.drawable.ic_favorite_border);
        holder.binding.heart.setContentDescription((active ? "Bỏ lưu " : "Lưu ") + item.getDisplayTitle());
        holder.binding.heart.setOnClickListener(v -> toggle(v.getContext(), item));
        holder.binding.tvTitle.setText(item.getDisplayTitle());
        holder.binding.tvMeta.setText(item.getMetaLine());
        String badge = item.getGstcBadgeText();
        holder.binding.tvBadgeGstc.setText(badge);
        holder.binding.tvBadgeGstc.setContentDescription(badge);
        holder.binding.tvBadgeGstc.setVisibility(android.text.TextUtils.isEmpty(badge)
                ? android.view.View.GONE : android.view.View.VISIBLE);
        holder.binding.tvPrice.setText(FormatUtils.formatVnd(item.getPriceValue()));

        holder.binding.tvRating.setVisibility(item.rating == null || item.rating <= 0 || item.rating > 5 ? android.view.View.GONE : android.view.View.VISIBLE);
        if (item.rating != null) holder.binding.tvRating.setText(String.format(java.util.Locale.US, "%.1f", item.rating));
        holder.binding.tvRating.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_star, 0, 0, 0);
        holder.binding.tvRating.setCompoundDrawablePadding(6);

        Glide.with(holder.itemView.getContext())
                .load(item.getDisplayImage())
                .centerCrop()
                .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(200))
                .placeholder(R.color.gs_surface_subtle)
                .error(R.drawable.ic_brand_leaf)
                .into(holder.binding.ivThumb);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemCatalogBinding binding;

        VH(ItemCatalogBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
