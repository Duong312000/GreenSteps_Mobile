package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.greensteps.mobile.R;
import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivitySimpleListBinding;
import com.greensteps.mobile.databinding.ItemFavoriteCardBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class FavoritesActivity extends AppCompatActivity {

    private ActivitySimpleListBinding binding;
    private final List<CustomerModels.FavoriteItem> items = new ArrayList<>();
    private final List<CustomerModels.FavoriteItem> allItems=new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;
    private boolean deviceList;
    private int loadVersion;
    private com.google.android.material.button.MaterialButton compareAction;
    private FavoriteComparisonDialog compareDialog;
    private String loadedAccount,collectionId,collectionScope;
    private com.google.android.material.button.MaterialButton collectionAction;
    private FavoriteCollectionDialog collectionDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySimpleListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());
        binding.tvScreenTitle.setText("Yêu thích");
        boolean member = new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn();
        deviceList = !member;
        binding.btnHeaderAction.setVisibility(member ? View.VISIBLE : View.GONE);
        binding.btnHeaderAction.setOnClickListener(v -> { deviceList = !deviceList; loadFavorites(); });
        compareAction=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        compareAction.setText("So sánh");compareAction.setAllCaps(false);compareAction.setEnabled(false);
        int pad=Math.round(16*getResources().getDisplayMetrics().density);
        android.widget.LinearLayout.LayoutParams cp=new android.widget.LinearLayout.LayoutParams(-1,-2);
        cp.setMargins(pad,0,pad,0);
                android.widget.LinearLayout tools=new android.widget.LinearLayout(this);tools.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        collectionAction=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        collectionAction.setText("Bộ sưu tập");collectionAction.setAllCaps(false);collectionAction.setEnabled(false);collectionAction.setMaxLines(2);
        tools.addView(compareAction,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        android.widget.LinearLayout.LayoutParams second=new android.widget.LinearLayout.LayoutParams(0,-2,1);second.setMarginStart(Math.round(8*getResources().getDisplayMetrics().density));tools.addView(collectionAction,second);
        binding.getRoot().addView(tools,binding.getRoot().indexOfChild(binding.tvSubHeader)+1,cp);
        collectionAction.setOnClickListener(v->chooseCollection());
        compareAction.setOnClickListener(v->chooseComparison());

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemFavoriteCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                CustomerModels.FavoriteItem fav = items.get(position);
                holder.b.tvFavTitle.setText(fav.getDisplayTitle());
                holder.b.tvFavMeta.setText(FormatUtils.safeText(fav.destination, "GreenSteps")
                        + ("tour".equals(fav.type) ? " • Tour" : " • Dịch vụ"));
                holder.b.tvFavPrice.setText(fav.cost != null && fav.cost > 0 ? FormatUtils.formatVnd(fav.cost) : "Xem chi tiết");
                String rawImg = (fav.image != null && !fav.image.isEmpty()) ? fav.image : fav.imageUrl;
                String url = AppConfig.resolveImageUrl(rawImg);
                Glide.with(FavoritesActivity.this)
                        .load(url.isEmpty() ? null : url)
                        .placeholder(R.color.gs_surface_subtle)
                        .error(R.color.gs_surface_subtle)
                        .centerCrop()
                        .transition(Motion.photoFade()).into(holder.b.ivFavThumb);
                holder.itemView.setOnClickListener(v -> openFavorite(fav));
                holder.b.btnFavRemove.setOnClickListener(v ->
                        new com.google.android.material.dialog.MaterialAlertDialogBuilder(FavoritesActivity.this)
                                .setTitle("Bỏ lưu trải nghiệm?")
                                .setMessage(fav.getDisplayTitle())
                                .setNegativeButton("Hủy", null)
                                .setPositiveButton("Bỏ lưu", (dialog, which) -> removeFav(fav)).show());
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };

        binding.rvList.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.rvList.setAdapter(adapter);
    }

    @Override protected void onResume() {
        super.onResume();
        loadFavorites();
    }

    private String accountKey(){
        var manager=new com.greensteps.mobile.data.local.SessionManager(this);
        return manager.isLoggedIn()?"account:"+manager.getUserId():"guest";
    }
    private boolean currentList(int version,String account,boolean scope){
        return !isFinishing()&&!isDestroyed()&&version==loadVersion&&scope==deviceList&&account.equals(accountKey());
    }
    private void closeComparison(){if(compareDialog!=null){compareDialog.close();compareDialog=null;}}
    private void chooseComparison(){
        if(binding.pbLoading.getVisibility()==View.VISIBLE||loadedAccount==null||!loadedAccount.equals(accountKey())||com.greensteps.mobile.data.model.FavoriteComparison.selectable(items).size()<2)return;
        closeComparison();int version=loadVersion;String account=loadedAccount;boolean scope=deviceList;
        compareDialog=new FavoriteComparisonDialog(this,()->currentList(version,account,scope),this::openFavorite);
        compareDialog.choose(new ArrayList<>(items));
    }
    private void closeCollection(){if(collectionDialog!=null){collectionDialog.close();collectionDialog=null;}}
    private com.greensteps.mobile.data.local.FavoriteCollectionStore collectionStore(){
        return new com.greensteps.mobile.data.local.FavoriteCollectionStore(this,loadedAccount,deviceList);
    }
    private void chooseCollection(){
        if(binding.pbLoading.getVisibility()==View.VISIBLE||loadedAccount==null||!loadedAccount.equals(accountKey()))return;
        closeCollection();closeComparison();int generation=loadVersion;String account=loadedAccount;boolean scope=deviceList;
        collectionDialog=new FavoriteCollectionDialog(this,collectionStore(),new ArrayList<>(allItems),()->currentList(generation,account,scope),id->{if(currentList(generation,account,scope)){collectionId=id;applyCollection(true);}});
        collectionDialog.show();
    }
    @Override protected void onDestroy(){closeComparison();closeCollection();super.onDestroy();}
    private void loadFavorites() {
        int version = ++loadVersion;
        closeComparison();closeCollection();compareAction.setEnabled(false);collectionAction.setEnabled(false);loadedAccount=null;
        if("guest".equals(accountKey())){deviceList=true;binding.btnHeaderAction.setVisibility(View.GONE);}else binding.btnHeaderAction.setVisibility(View.VISIBLE);
        final boolean scope=deviceList;final String account=accountKey();
        String nextScope=com.greensteps.mobile.domain.FavoriteCollections.scope(account,scope);if(!nextScope.equals(collectionScope))collectionId=null;collectionScope=nextScope;
        collectionAction.setText("Bộ sưu tập");allItems.clear();
        items.clear();adapter.notifyDataSetChanged();binding.tvEmpty.setVisibility(View.GONE);
        binding.tvSubHeader.setVisibility(View.VISIBLE);
        binding.tvSubHeader.setText(deviceList ? "Lưu trên thiết bị · Không cần đăng nhập" : "Đồng bộ với tài khoản");
        binding.btnHeaderAction.setText(deviceList ? "Tài khoản" : "Trên máy");
        if (deviceList) {
            binding.pbLoading.setVisibility(View.GONE);
            if(currentList(version,account,scope)){loadedAccount=account;showList(new com.greensteps.mobile.data.local.GuestFavorites(this).list());}
            return;
        }
        binding.pbLoading.setVisibility(View.VISIBLE);
        FavoriteCatalog.load(this, list -> {
            if(!currentList(version,account,scope))return;loadedAccount=account;
            binding.pbLoading.setVisibility(View.GONE);
            showList(list);
        });
    }

    private void showList(List<CustomerModels.FavoriteItem> list) {
        allItems.clear();if(list!=null)allItems.addAll(list);
        collectionAction.setEnabled(list!=null);applyCollection(list!=null);
    }
    private void applyCollection(boolean success){
        items.clear();
        String filterName=null;int unavailable=0;
        if(success){
            try{
                var book=collectionStore().read();var selected=collectionId==null?null:book.find(collectionId);
                if(selected==null){collectionId=null;items.addAll(allItems);}
                else{
                    filterName=selected.name;java.util.Set<String> current=new java.util.HashSet<>();java.util.Set<String> refs=new java.util.HashSet<>(selected.refs);
                    for(var item:allItems){String ref=com.greensteps.mobile.data.model.FavoriteComparison.key(item);current.add(ref);if(refs.contains(ref))items.add(item);}
                    unavailable=book.unavailable(selected.id,current);
                }
            }catch(RuntimeException e){collectionId=null;items.addAll(allItems);android.widget.Toast.makeText(this,"Không đọc được bộ sưu tập; yêu thích vẫn giữ nguyên.",android.widget.Toast.LENGTH_SHORT).show();}
        }
        collectionAction.setText(filterName==null?"Bộ sưu tập":"Bộ sưu tập · "+filterName);
        collectionAction.setContentDescription(filterName==null?"Bộ sưu tập, tất cả yêu thích":"Bộ sưu tập "+filterName+", "+items.size()+" mục hiện có, "+unavailable+" mục không còn trong danh sách");
        adapter.notifyDataSetChanged();
        compareAction.setEnabled(com.greensteps.mobile.data.model.FavoriteComparison.selectable(items).size()>=2);
        binding.tvEmpty.setText(!success?"Không tải được. Chạm để thử lại.":filterName!=null?"Bộ sưu tập chưa có mục hiện tại."+ (unavailable>0?" Có "+unavailable+" mục không còn trong danh sách.":""):"Chưa có mục yêu thích. Chạm trái tim trên thẻ tour hoặc dịch vụ để lưu.");
        binding.tvEmpty.setOnClickListener(!success?v->loadFavorites():null);
        binding.tvEmpty.setVisibility(items.isEmpty()?View.VISIBLE:View.GONE);
    }
    private void openFavorite(CustomerModels.FavoriteItem fav) {
        String target = fav.targetId != null ? fav.targetId : fav.id;
        if (target == null || binding.pbLoading.getVisibility() == View.VISIBLE || loadedAccount==null||!loadedAccount.equals(accountKey())) return;
        int generation=loadVersion;String account=loadedAccount;boolean scope=deviceList;
        boolean tour = "tour".equals(fav.type);
        Call<com.greensteps.mobile.data.model.CatalogItem> request = tour
                ? ApiClient.get(this).getTourById(target) : ApiClient.get(this).getServiceById(target);
        binding.pbLoading.setVisibility(View.VISIBLE);
        request.enqueue(new Callback<>() {
            @Override public void onResponse(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> call,
                    @NonNull Response<com.greensteps.mobile.data.model.CatalogItem> response) {
                if(!currentList(generation,account,scope))return;binding.pbLoading.setVisibility(View.GONE);
                if (!response.isSuccessful() || response.body() == null) {
                    showError();
                    return;
                }
                if (isFinishing() || isDestroyed()) return;
                response.body().isTour = tour;
                startActivity(new android.content.Intent(FavoritesActivity.this, ServiceDetailActivity.class)
                        .putExtra("item", response.body()));
            }
            @Override public void onFailure(@NonNull Call<com.greensteps.mobile.data.model.CatalogItem> call, @NonNull Throwable error) {
                if(!currentList(generation,account,scope))return;binding.pbLoading.setVisibility(View.GONE);
                showError();
            }
        });
    }

    private void showError() {
        android.widget.Toast.makeText(this, "Không thể thực hiện. Vui lòng thử lại.", android.widget.Toast.LENGTH_SHORT).show();
    }

    private void removeFav(CustomerModels.FavoriteItem fav) {
        if(loadedAccount==null||!loadedAccount.equals(accountKey()))return;int generation=loadVersion;String account=loadedAccount;boolean scope=deviceList;
        String target = fav.targetId != null ? fav.targetId : fav.id;
        String type = fav.type != null ? fav.type : "service";
        if (deviceList) {
            if (new com.greensteps.mobile.data.local.GuestFavorites(this).remove(type,target)) loadFavorites();
            else showError();
            return;
        }
        ApiClient.get(this).removeFavorite(type, target).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                if(!currentList(generation,account,scope))return;if (response.isSuccessful()) loadFavorites(); else showError();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { if(currentList(generation,account,scope))showError(); }
        });
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemFavoriteCardBinding b;

        VH(ItemFavoriteCardBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
