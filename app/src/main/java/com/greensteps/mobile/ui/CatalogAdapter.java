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
import com.greensteps.mobile.databinding.ItemCatalogCompactBinding;
import com.greensteps.mobile.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;

public class CatalogAdapter extends RecyclerView.Adapter<CatalogAdapter.VH> {

    public interface OnItemClickListener {
        void onItemClick(CatalogItem item, android.widget.ImageView photo);
    }

    private final List<CatalogItem> items = new ArrayList<>();
    private final OnItemClickListener listener;
    private boolean compact;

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
            for (var favorite : new com.greensteps.mobile.data.local.GuestFavorites(context).list())
                saved.add(favorite.type + ":" + favorite.targetId);
            notifyItemRangeChanged(0, items.size(), "sync");
            return;
        }
        FavoriteCatalog.load(context, list -> {
            if (version != favoriteVersion || list == null) return;
            saved.clear();
            for (var item : list) saved.add(item.type + ":" + item.targetId);
            notifyItemRangeChanged(0, items.size(), "sync");
        });
    }

    private void toggle(Context context, CatalogItem item) {
        if (!new SessionManager(context).isLoggedIn()) {
            var store = new com.greensteps.mobile.data.local.GuestFavorites(context);
            String key = key(item);
            boolean remove = store.contains(item);
            boolean ok = remove ? store.remove(com.greensteps.mobile.data.local.GuestFavorites.typeOf(item),item.id) : store.save(item);
            if (ok) {
                favoriteVersion++;
                if (remove) saved.remove(key); else saved.add(key);
                refreshHeart(key,"success");
            } else android.widget.Toast.makeText(context,"Chưa cập nhật được yêu thích.",android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        String key = key(item);
        if (!pending.add(key)) return;
        refreshHeart(key, "pending");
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
                    if (remove) saved.remove(key); else {
                        saved.add(key);
                        EnvironmentTheme theme=EnvironmentVisuals.resolveItem(context,item);
                        EnvironmentVisuals.recordInterest(context,theme,4,true);
                        EnvironmentVisuals.activateContext(context,theme);
                    }
                } else android.widget.Toast.makeText(context,"Chưa cập nhật được yêu thích.",android.widget.Toast.LENGTH_SHORT).show();
                refreshHeart(key, ok ? "success" : "sync");
            }
        });
    }

    String keyAt(int position){CatalogItem item=itemAt(position);return item!=null&&item.id!=null?key(item):null;}
    int positionOf(String key){if(key!=null)for(int n=0;n<items.size();n++)if(key.equals(keyAt(n)))return n;return -1;}
    CatalogItem itemAt(int position){return position>=0&&position<items.size()?items.get(position):null;}

    public void submitList(List<CatalogItem> newItems) {
        List<CatalogItem> before=new ArrayList<>(items),after=newItems==null?new ArrayList<>():new ArrayList<>(newItems);
        androidx.recyclerview.widget.DiffUtil.DiffResult change=androidx.recyclerview.widget.DiffUtil.calculateDiff(new androidx.recyclerview.widget.DiffUtil.Callback(){
            @Override public int getOldListSize(){return before.size();}
            @Override public int getNewListSize(){return after.size();}
            @Override public boolean areItemsTheSame(int a,int b){return key(before.get(a)).equals(key(after.get(b)));}
            @Override public boolean areContentsTheSame(int a,int b){CatalogItem x=before.get(a),y=after.get(b);return x.getDisplayTitle().equals(y.getDisplayTitle())&&java.util.Objects.equals(x.getDisplayImage(),y.getDisplayImage())&&x.getMetaLine().equals(y.getMetaLine())&&java.util.Objects.equals(x.getGstcBadgeText(),y.getGstcBadgeText())&&Double.compare(x.getPriceValue(),y.getPriceValue())==0&&java.util.Objects.equals(x.rating,y.rating);}
        },true);
        items.clear();items.addAll(after);change.dispatchUpdatesTo(this);
    }
    void setCompact(boolean value){compact=value;}
    @Override public int getItemViewType(int position){return compact?1:0;}
    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if(viewType==1)return new VH(ItemCatalogCompactBinding.inflate(LayoutInflater.from(parent.getContext()),parent,false));
        ItemCatalogBinding binding = ItemCatalogBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        CatalogItem item = items.get(position);
        if(holder.itemView instanceof CinematicActionLayout surface)surface.resetPressSurface();
        holder.boundKey = key(item);
        holder.ivThumb.setTransitionName("catalog:" + key(item));
        bindHeart(holder, item);
        bindContent(holder, item);
    }

    private void refreshHeart(String key, String state) {
        for (int i = 0; i < items.size(); i++)
            if (key.equals(key(items.get(i)))) notifyItemChanged(i, state);
    }

    @Override public void onBindViewHolder(@NonNull VH holder, int position, @NonNull List<Object> changes) {
        if (changes.isEmpty()) {
            onBindViewHolder(holder, position);
            return;
        }
        bindHeart(holder, items.get(position));
        if (changes.contains("success")) Motion.acknowledge(holder.heart);
    }

    private void bindHeart(VH holder, CatalogItem item) {
        boolean busy = pending.contains(key(item));
        holder.heart.setEnabled(!busy);
        holder.heart.setAlpha(busy ? .55f : 1f);
        boolean active = saved.contains(key(item));
        holder.heart.setVisibility(item.id == null ? android.view.View.GONE : android.view.View.VISIBLE);
        holder.heart.setImageResource(active ? R.drawable.ic_favorite_filled : R.drawable.ic_favorite_border);
        holder.heart.setContentDescription((active ? "Bỏ lưu " : "Lưu ") + item.getDisplayTitle());
        holder.heart.setOnClickListener(v -> toggle(v.getContext(), item));
    }

    private void bindContent(VH holder, CatalogItem item) {
        holder.tvTitle.setText(item.getDisplayTitle());
        holder.tvMeta.setText(item.getMetaLine());
        String badge = item.getGstcBadgeText();
        holder.tvBadgeGstc.setText(badge);
        holder.tvBadgeGstc.setContentDescription(badge);
        holder.tvBadgeGstc.setVisibility(android.text.TextUtils.isEmpty(badge)
                ? (compact?android.view.View.GONE:android.view.View.INVISIBLE) : android.view.View.VISIBLE);
        String price=FormatUtils.formatVnd(item.getPriceValue());
        String unit=item.getPriceValue()<=0?"":item.isTour?" / khách":item.isLodging()?" / đêm":"";
        if(item.isLodging()&&item.getPriceValue()>0)price="Từ "+price;
        android.text.SpannableString label=new android.text.SpannableString(price+unit);
        if(!unit.isEmpty())label.setSpan(new android.text.style.RelativeSizeSpan(.76f),price.length(),label.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        holder.tvPrice.setText(label);

        holder.tvRating.setVisibility(item.rating == null || item.rating <= 0 || item.rating > 5 ? android.view.View.GONE : android.view.View.VISIBLE);
        if (item.rating != null) holder.tvRating.setText(String.format(java.util.Locale.US, "%.1f", item.rating));
        holder.tvRating.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.gs_catalog_rating, 0, 0, 0);
        holder.tvRating.setCompoundDrawablePadding(Math.round(3*holder.itemView.getResources().getDisplayMetrics().density));

        String image=item.getDisplayImage();
        Context photoContext=holder.ivThumb.getContext();
        var missing=new CatalogPhotoPlaceholder(photoContext,true);
        if(image==null||image.trim().isEmpty()){
            // Cancel a recycled request before setting the intentional no-photo state.
            Glide.with(holder.itemView).clear(holder.ivThumb);
            holder.ivThumb.setImageDrawable(missing);
        }else{
            Glide.with(holder.itemView).load(image).centerCrop().transition(Motion.photoFade())
                    .placeholder(new CatalogPhotoPlaceholder(photoContext,false))
                    .error(missing).into(holder.ivThumb);
        }

        holder.itemView.setOnClickListener(v -> {
            int position=holder.getBindingAdapterPosition();if(listener!=null&&position!=RecyclerView.NO_POSITION&&position<items.size())listener.onItemClick(items.get(position),holder.ivThumb);
        });
    }

    private final java.util.Set<String> animatedCards = new java.util.HashSet<>();

    @Override public void onViewAttachedToWindow(@NonNull VH holder) {
        super.onViewAttachedToWindow(holder);
        if(holder.ivThumb.getDrawable() instanceof CatalogPhotoPlaceholder placeholder)
            placeholder.setTheme(EnvironmentVisuals.last(holder.ivThumb.getContext()));
        if (holder.boundKey != null && animatedCards.add(holder.boundKey)) Motion.rise(holder.itemView);
    }

    @Override public void onViewDetachedFromWindow(@NonNull VH holder) {
        if(holder.itemView instanceof CinematicActionLayout surface)surface.resetPressSurface();
        holder.itemView.animate().cancel();
        holder.itemView.setAlpha(1f);
        holder.itemView.setTranslationY(0f);
        super.onViewDetachedFromWindow(holder);
    }

    @Override public void onViewRecycled(@NonNull VH holder){Glide.with(holder.itemView.getContext().getApplicationContext()).clear(holder.ivThumb);if(holder.itemView instanceof CinematicActionLayout surface)surface.resetPressSurface();
        holder.itemView.animate().cancel();holder.itemView.setAlpha(1f);holder.itemView.setTranslationY(0f);super.onViewRecycled(holder);}
    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final android.widget.ImageView ivThumb;
        final android.widget.ImageButton heart;
        final android.widget.TextView tvTitle,tvMeta,tvRating,tvPrice,tvBadgeGstc;
        String boundKey;
        VH(ItemCatalogBinding b) {
            super(b.getRoot());ivThumb=b.ivThumb;heart=b.heart;tvTitle=b.tvTitle;tvMeta=b.tvMeta;tvRating=b.tvRating;tvPrice=b.tvPrice;tvBadgeGstc=b.tvBadgeGstc;
            if(itemView instanceof CinematicActionLayout surface)surface.setCatalogFrame(ivThumb);
        }
        VH(ItemCatalogCompactBinding b) {
            super(b.getRoot());ivThumb=b.ivThumb;heart=b.heart;tvTitle=b.tvTitle;tvMeta=b.tvMeta;tvRating=b.tvRating;tvPrice=b.tvPrice;tvBadgeGstc=b.tvBadgeGstc;
        }
    }
}