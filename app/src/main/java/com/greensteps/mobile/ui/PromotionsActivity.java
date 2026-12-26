package com.greensteps.mobile.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CustomerModels;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.databinding.ActivityPromotionsBinding;
import com.greensteps.mobile.databinding.ItemCouponCardBinding;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.InsetsHelper;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class PromotionsActivity extends AppCompatActivity {

    private ActivityPromotionsBinding binding;
    private final List<CustomerModels.VoucherItem> items = new ArrayList<>();
    private RecyclerView.Adapter<VH> adapter;
    private boolean publicMode=true;
    private final java.util.List<com.greensteps.mobile.data.model.PublicPromotion> offers=new java.util.ArrayList<>();
    private final java.util.Map<String,com.greensteps.mobile.data.model.PublicPromotion> shown=new java.util.HashMap<>();
    private final java.util.Set<String> claimedCodes=new java.util.HashSet<>();
    private String category="",destination="",offerType="";
    private android.widget.LinearLayout filters;
    private com.google.android.material.button.MaterialButton modeButton,filterButton;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPromotionsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsHelper.applyTopAndBottomInsets(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnRedeemPoints.setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Đổi 1.000 điểm lấy voucher?")
                .setMessage("Điểm sẽ được trừ khi đổi thành công.")
                .setNegativeButton("Quay lại", null).setPositiveButton("Đổi điểm", (d,w) -> redeemPoints()).show());

        adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new VH(ItemCouponCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
            }

            @Override
            public void onBindViewHolder(@NonNull VH holder, int position) {
                CustomerModels.VoucherItem p = items.get(position);
                var offer=publicMode?shown.get(p.id):null;
                holder.itemView.setOnClickListener(null);
                if(offer!=null){
                    holder.b.tvCouponCode.setText("flash_sale".equals(offer.type)?"Flash Sale":FormatUtils.safeText(offer.code,"Voucher"));
                    holder.b.tvCouponTitle.setText(offer.name+" - "+offer.service.name);
                    holder.b.tvCouponDesc.setText(FormatUtils.safeText(offer.service.destination,"")+"\n"+FormatUtils.formatVnd(offer.price())+" / "+FormatUtils.formatVnd(offer.service.cost)+"\nC\u00f2n "+offer.remaining()+" su\u1ea5t");
                    holder.itemView.setOnClickListener(v->openOffer(offer));
                    boolean saved=claimedCodes.contains(offer.code);
                    holder.b.btnCouponClaim.setEnabled(true);
                    holder.b.btnCouponClaim.setText("flash_sale".equals(offer.type)?"Xem d\u1ecbch v\u1ee5":saved?"\u0110\u00e3 l\u01b0u":"Nh\u1eadn m\u00e3");
                    holder.b.btnCouponClaim.setOnClickListener(v->{if("flash_sale".equals(offer.type))openOffer(offer);else if(!saved){if(!Boolean.TRUE.equals(member))startActivity(new android.content.Intent(PromotionsActivity.this,AuthActivity.class));else claimPublic(offer);}});
                    return;
                }
                holder.b.btnCouponClaim.setEnabled(true);
                holder.b.tvCouponCode.setText(FormatUtils.safeText(p.code, "Ưu đãi"));
                holder.b.tvCouponTitle.setText(FormatUtils.safeText(p.title, FormatUtils.safeText(p.code, "Ưu đãi GreenSteps")));
                holder.b.tvCouponDesc.setText(FormatUtils.safeText(p.description, "Nhấn Nhận mã để lưu vào Kho Voucher."));
                if (p.code != null && !p.code.trim().isEmpty()) {
                    holder.b.tvCouponDesc.setText(FormatUtils.safeText(p.description, "Dùng khi đặt chỗ"));
                    holder.b.btnCouponClaim.setText("Sao chép");
                    holder.b.btnCouponClaim.setOnClickListener(v -> {
                        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                                android.content.ClipData.newPlainText("GreenSteps", p.code));
                        Motion.acknowledge(v);
                        holder.b.btnCouponClaim.setText("Đã chép");
                    });
                } else {
                    holder.b.btnCouponClaim.setText("Nhận mã");
                    holder.b.btnCouponClaim.setOnClickListener(v -> claimCampaign(p.id));
                }
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };

        installFilters();
        binding.rvPromotions.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
        binding.rvPromotions.setAdapter(adapter);
        binding.promoLogin.setOnClickListener(v -> startActivity(new android.content.Intent(this, AuthActivity.class)));
    }

    private Boolean member;
    @Override protected void onResume() {
        super.onResume();
        refreshMode();
    }

    private void refreshMode() {
        boolean loggedIn = new com.greensteps.mobile.data.local.SessionManager(this).isLoggedIn();
        member=loggedIn;if(!loggedIn)claimedCodes.clear();
        if(publicMode){showPublic();if(loggedIn)syncClaimedCodes();}
        else if(loggedIn){binding.guestPromo.setVisibility(View.GONE);binding.btnRedeemPoints.setVisibility(View.VISIBLE);binding.rvPromotions.setVisibility(View.VISIBLE);loadSavedPromotions();}
        else showLogin();
    }

    private void installFilters(){
        android.widget.LinearLayout root=(android.widget.LinearLayout)binding.getRoot();filters=new android.widget.LinearLayout(this);filters.setOrientation(android.widget.LinearLayout.HORIZONTAL);filters.setPadding(12,0,12,0);
        modeButton=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);modeButton.setText("Kho voucher");filters.addView(modeButton,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        filterButton=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);filterButton.setText("B\u1ed9 l\u1ecdc");filters.addView(filterButton,new android.widget.LinearLayout.LayoutParams(0,-2,1)); root.addView(filters,2);
        modeButton.setOnClickListener(v->{publicMode=!publicMode;modeButton.setText(publicMode?"Kho voucher":"Khuy\u1ebfn m\u00e3i");filterButton.setVisibility(publicMode?View.VISIBLE:View.GONE);refreshMode();});
        filterButton.setOnClickListener(v->openFilters());
    }
    private void openFilters(){
        var panel=new android.widget.LinearLayout(this);panel.setOrientation(android.widget.LinearLayout.VERTICAL);panel.setPadding(24,12,24,12);
        String[] catLabels={"M\u1ecdi danh m\u1ee5c","Chuy\u1ebfn \u0111i","L\u01b0u tr\u00fa","Di chuy\u1ec3n"},cats={"","trip","stay","transport"};String[] types={"","flash_sale","voucher"},typeLabels={"M\u1ecdi lo\u1ea1i","Flash Sale","M\u00e3 gi\u1ea3m gi\u00e1"};
        var cities=new java.util.TreeSet<String>();for(var o:offers)if(o.service!=null&&o.service.destination!=null&&!o.service.destination.isBlank())cities.add(o.service.destination);
        var cityValues=new java.util.ArrayList<String>();cityValues.add("");cityValues.addAll(cities);var cityLabels=new java.util.ArrayList<>(cityValues);cityLabels.set(0,"M\u1ecdi \u0111i\u1ec3m \u0111\u1ebfn");
        var c=new android.widget.Spinner(this);c.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,catLabels));c.setSelection(Math.max(0,java.util.Arrays.asList(cats).indexOf(category)));panel.addView(c);
        var d=new android.widget.Spinner(this);d.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,cityLabels));d.setSelection(Math.max(0,cityValues.indexOf(destination)));panel.addView(d);
        var t=new android.widget.Spinner(this);t.setAdapter(new android.widget.ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,typeLabels));t.setSelection(Math.max(0,java.util.Arrays.asList(types).indexOf(offerType)));panel.addView(t);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("L\u1ecdc khuy\u1ebfn m\u00e3i").setView(panel).setNegativeButton("H\u1ee7y",null).setNeutralButton("X\u00f3a l\u1ecdc",(x,w)->{category=destination=offerType="";renderPublic();}).setPositiveButton("\u00c1p d\u1ee5ng",(x,w)->{category=cats[c.getSelectedItemPosition()];destination=cityValues.get(d.getSelectedItemPosition());offerType=types[t.getSelectedItemPosition()];renderPublic();}).show();
    }
    private void showPublic(){
        binding.guestPromo.setVisibility(View.GONE);binding.btnRedeemPoints.setVisibility(Boolean.TRUE.equals(member)?View.VISIBLE:View.GONE);binding.rvPromotions.setVisibility(View.VISIBLE);ListFeedback.loading(binding.tvPromoEmpty,binding.pbPromo);
        ApiClient.get(this).getPublicPromotions().enqueue(new Callback<com.greensteps.mobile.data.model.PublicPromotion.Response>(){
          public void onResponse(Call<com.greensteps.mobile.data.model.PublicPromotion.Response> c,Response<com.greensteps.mobile.data.model.PublicPromotion.Response> r){if(!publicMode||isFinishing()||isDestroyed())return;if(!r.isSuccessful()||r.body()==null||r.body().items==null){onFailure(c,null);return;}offers.clear();offers.addAll(r.body().items);renderPublic();}
          public void onFailure(Call<com.greensteps.mobile.data.model.PublicPromotion.Response> c,Throwable t){if(publicMode&&!isFinishing()&&!isDestroyed())ListFeedback.retry(binding.tvPromoEmpty,binding.pbPromo,"khuy\u1ebfn m\u00e3i",PromotionsActivity.this::showPublic);}
        });
    }
    private void renderPublic(){
        if(!publicMode)return;items.clear();shown.clear();long now=System.currentTimeMillis();
        for(var offer:offers){if(offer==null||offer.key()==null||!offer.matches(category,destination,offerType,now))continue; var row=new CustomerModels.VoucherItem();row.id=offer.key();items.add(row);shown.put(row.id,offer);}
        binding.pbPromo.setVisibility(View.GONE);binding.tvPromoEmpty.setText("Kh\u00f4ng c\u00f3 khuy\u1ebfn m\u00e3i ph\u00f9 h\u1ee3p.");binding.tvPromoEmpty.setVisibility(items.isEmpty()?View.VISIBLE:View.GONE);adapter.notifyDataSetChanged();
    }
    private void syncClaimedCodes(){ApiClient.get(this).getSavedPromotions().enqueue(new Callback<CustomerModels.VouchersResponse>(){public void onResponse(Call<CustomerModels.VouchersResponse> c,Response<CustomerModels.VouchersResponse> r){if(r.isSuccessful()&&r.body()!=null&&r.body().getList()!=null){claimedCodes.clear();for(var item:r.body().getList())if(item.code!=null)claimedCodes.add(item.code);if(publicMode)adapter.notifyDataSetChanged();}}public void onFailure(Call<CustomerModels.VouchersResponse> c,Throwable t){}});}
    private void claimPublic(com.greensteps.mobile.data.model.PublicPromotion offer){if(offer.campaign()==null||!offer.current(System.currentTimeMillis()))return;ApiClient.get(this).claimPromotion(offer.campaign()).enqueue(new Callback<BookingModels.BasicResponse>(){public void onResponse(Call<BookingModels.BasicResponse> c,Response<BookingModels.BasicResponse> r){Toast.makeText(PromotionsActivity.this,r.isSuccessful()?"\u0110\u00e3 nh\u1eadn m\u00e3":"Ch\u01b0a nh\u1eadn \u0111\u01b0\u1ee3c m\u00e3",Toast.LENGTH_SHORT).show();if(r.isSuccessful()){claimedCodes.add(offer.code);if(publicMode)showPublic();}}public void onFailure(Call<BookingModels.BasicResponse> c,Throwable t){Toast.makeText(PromotionsActivity.this,"Ki\u1ec3m tra kho voucher tr\u01b0\u1edbc khi th\u1eed l\u1ea1i.",Toast.LENGTH_SHORT).show();}});}
    private void openOffer(com.greensteps.mobile.data.model.PublicPromotion offer){ApiClient.get(this).getServiceById(offer.service.id).enqueue(new Callback<com.greensteps.mobile.data.model.CatalogItem>(){public void onResponse(Call<com.greensteps.mobile.data.model.CatalogItem> c,Response<com.greensteps.mobile.data.model.CatalogItem> r){if(!isFinishing()&&!isDestroyed()&&r.isSuccessful()&&r.body()!=null)startActivity(new android.content.Intent(PromotionsActivity.this,ServiceDetailActivity.class).putExtra("item",r.body()));else onFailure(c,null);}public void onFailure(Call<com.greensteps.mobile.data.model.CatalogItem> c,Throwable t){Toast.makeText(PromotionsActivity.this,"Ch\u01b0a m\u1edf \u0111\u01b0\u1ee3c d\u1ecbch v\u1ee5.",Toast.LENGTH_SHORT).show();}});}

    private void showLogin() {
        binding.rvPromotions.setVisibility(View.GONE);
        binding.pbPromo.setVisibility(View.GONE);
        binding.tvPromoEmpty.setVisibility(View.GONE);
        binding.btnRedeemPoints.setVisibility(View.GONE);
        binding.guestPromo.setVisibility(View.VISIBLE);
        com.bumptech.glide.Glide.with(this).load(com.greensteps.mobile.R.drawable.gs_hoian)
                .centerCrop().transition(Motion.photoFade()).into(binding.promoCover);
    }

    private void loadSavedPromotions() {
        ListFeedback.loading(binding.tvPromoEmpty, binding.pbPromo);
        ApiClient.get(this).getSavedPromotions().enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<CustomerModels.VouchersResponse> call,
                                   @NonNull Response<CustomerModels.VouchersResponse> response) {
                if(publicMode)return;
                binding.pbPromo.setVisibility(View.GONE);
                if (response.code() == 401) { member = false; showLogin(); return; }
                if (!(response.isSuccessful() && response.body() != null && response.body().getList() != null)) {
                    ListFeedback.retry(binding.tvPromoEmpty, binding.pbPromo, "ưu đãi", PromotionsActivity.this::loadSavedPromotions);
                    return;
                }
                items.clear();
                items.addAll(response.body().getList());
                adapter.notifyDataSetChanged();
                binding.tvPromoEmpty.setText("Chưa có ưu đãi trong danh sách.");
                binding.tvPromoEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onFailure(@NonNull Call<CustomerModels.VouchersResponse> call, @NonNull Throwable t) {
                ListFeedback.retry(binding.tvPromoEmpty, binding.pbPromo, "ưu đãi", PromotionsActivity.this::loadSavedPromotions);
            }
        });
    }

    private void claimCampaign(String id) {
        if (id == null) return;
        ApiClient.get(this).claimPromotion(id).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                Toast.makeText(PromotionsActivity.this,
                        response.isSuccessful() ? "Đã nhận mã ưu đãi!" : "Không nhận được mã.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { Toast.makeText(PromotionsActivity.this,"Kiểm tra kho mã trước khi nhận lại.", Toast.LENGTH_LONG).show(); }
        });
    }

    private void redeemPoints() {
        binding.btnRedeemPoints.setEnabled(false);
        ApiClient.get(this).redeemVoucher(new FullApiModels.RedeemVoucherRequest(1000)).enqueue(new Callback<>() {
            @Override
            public void onResponse(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Response<BookingModels.BasicResponse> response) {
                binding.btnRedeemPoints.setEnabled(true);
                Toast.makeText(PromotionsActivity.this,
                        response.isSuccessful() ? "Đã đổi điểm thành Voucher!" : "Điểm xanh chưa đủ để đổi.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(@NonNull Call<BookingModels.BasicResponse> call, @NonNull Throwable t) { binding.btnRedeemPoints.setEnabled(true); Toast.makeText(PromotionsActivity.this,"Chưa rõ kết quả. Kiểm tra kho voucher trước khi đổi lại.", Toast.LENGTH_LONG).show(); }
        });
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemCouponCardBinding b;

        VH(ItemCouponCardBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
