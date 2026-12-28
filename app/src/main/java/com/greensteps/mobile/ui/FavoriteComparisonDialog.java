package com.greensteps.mobile.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.CustomerModels.FavoriteItem;
import com.greensteps.mobile.data.model.FavoriteComparison;
import com.greensteps.mobile.data.model.FavoriteComparison.Column;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.util.FormatUtils;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import retrofit2.*;

/** Separate, explicitly initiated comparison. Existing favorites controls stay unchanged. */
final class FavoriteComparisonDialog {
    private final FavoritesActivity activity;
    private final BooleanSupplier current;
    private final Consumer<FavoriteItem> openFallback;
    private final List<Call<CatalogItem>> calls=new ArrayList<>();
    private AlertDialog selection,comparison;
    private List<FavoriteItem> selected=java.util.Collections.emptyList();
    private List<CatalogItem> details;
    private int completed;
    private boolean closed;
    FavoriteComparisonDialog(FavoritesActivity a,BooleanSupplier current,Consumer<FavoriteItem> fallback){
        activity=a;this.current=current;openFallback=fallback;
    }
    private boolean valid(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed()&&current.getAsBoolean();}
    void close(){closed=true;for(Call<?> c:calls)c.cancel();calls.clear();if(selection!=null)selection.dismiss();if(comparison!=null)comparison.dismiss();}
    void choose(List<FavoriteItem> rows){
        List<FavoriteItem> candidates=FavoriteComparison.selectable(rows);
        if(!valid()||candidates.size()<2)return;
        String[] names=new String[candidates.size()];
        for(int i=0;i<names.length;i++){FavoriteItem f=candidates.get(i);names[i]=f.getDisplayTitle()+(f.destination==null||com.greensteps.mobile.util.CompatText.isBlank(f.destination)?"":" • "+f.destination);}
        boolean[] checked=new boolean[names.length];
        selection=new MaterialAlertDialogBuilder(activity).setTitle("Chọn 2–3 mục để so sánh")
                .setMultiChoiceItems(names,checked,(d,which,on)->{
                    checked[which]=on;if(on&&count(checked)>3){checked[which]=false;((AlertDialog)d).getListView().setItemChecked(which,false);Toast.makeText(activity,"Tối đa 3 mục",Toast.LENGTH_SHORT).show();}
                    ((AlertDialog)d).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(count(checked)>=2&&count(checked)<=3);
                }).setNegativeButton("Hủy",null).setPositiveButton("Tải và so sánh",null).create();
        selection.setOnShowListener(v->{selection.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);selection.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
            if(!valid()||count(checked)<2||count(checked)>3)return;List<FavoriteItem> picked=new ArrayList<>();for(int i=0;i<checked.length;i++)if(checked[i])picked.add(candidates.get(i));
            selection.dismiss();selection=null;start(picked);
        });});selection.show();
        selection.getListView().setContentDescription("Chọn 2–3 mục đã lưu; chỉ tải chi tiết sau khi xác nhận.");
    }
    private static int count(boolean[] selected){int n=0;for(boolean b:selected)if(b)n++;return n;}
    private void start(List<FavoriteItem> rows){
        if(!valid())return;selected=com.greensteps.mobile.util.CompatCollections.immutableList(rows);details=new ArrayList<>(Collections.nCopies(rows.size(),null));completed=0;
        comparison=new MaterialAlertDialogBuilder(activity).setTitle("So sánh yêu thích").setMessage("Đang cập nhật "+rows.size()+" mục đã chọn…")
            .setNegativeButton("Đóng",null).create();
        comparison.setOnDismissListener(v->{closed=true;for(Call<?> c:calls)c.cancel();calls.clear();});
        comparison.show();
        for(int i=0;i<rows.size();i++){
            final int index=i;FavoriteItem f=rows.get(i);String target=FavoriteComparison.target(f);
            Call<CatalogItem> call=FavoriteComparison.tour(f)?ApiClient.get(activity).getTourById(target):ApiClient.get(activity).getServiceById(target);calls.add(call);
            call.enqueue(new Callback<>(){
                @Override public void onResponse(Call<CatalogItem> c,Response<CatalogItem> r){if(!valid()||c.isCanceled())return;result(index,r.isSuccessful()?r.body():null);}
                @Override public void onFailure(Call<CatalogItem> c,Throwable t){if(!valid()||c.isCanceled())return;result(index,null);}
            });
        }
    }
    private void result(int index,CatalogItem item){
        if(!valid())return;
        details.set(index,item);
        if(++completed!=selected.size())return;
        showTable();
    }
    private int dp(float n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView text(String label,int size,boolean strong,int color){
        TextView v=new TextView(activity);v.setText(label);v.setTextSize(size);v.setTextColor(activity.getColor(color));if(strong)v.setTypeface(v.getTypeface(),Typeface.BOLD);return v;
    }
    private void note(LinearLayout l,String message){TextView v=text(message,13,false,R.color.gs_text_secondary);v.setPadding(0,dp(5),0,dp(8));l.addView(v);}
    private void divider(LinearLayout l){View v=new View(activity);v.setBackgroundColor(activity.getColor(R.color.gs_border_hairline));l.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    private int columnWidth(int n){int available=activity.getResources().getDisplayMetrics().widthPixels-dp(65);return Math.max(dp(148),Math.min(dp(212),available/(n==2?2:2)));}
    private LinearLayout row(LinearLayout table){LinearLayout row=new LinearLayout(activity);row.setOrientation(LinearLayout.HORIZONTAL);table.addView(row,new LinearLayout.LayoutParams(-2,-2));return row;}
    private String available(String value){return value==null||com.greensteps.mobile.util.CompatText.isBlank(value)?"Chưa có dữ liệu":value;}
    private void metric(LinearLayout table,List<Column> columns,String label,java.util.function.Function<Column,String> value,boolean strong){
        TextView title=text(label,12,true,R.color.gs_text_muted);title.setPadding(dp(8),dp(10),dp(8),dp(3));table.addView(title);
        LinearLayout row=row(table);int width=columnWidth(columns.size());
        for(Column c:columns){TextView v=text(available(value.apply(c)),14,strong,strong?R.color.gs_primary:R.color.gs_text_primary);v.setPadding(dp(8),dp(4),dp(8),dp(10));v.setContentDescription(label+", "+c.title+": "+v.getText());row.addView(v,new LinearLayout.LayoutParams(width,-2));}
        divider(table);
    }
    private void showTable(){
        if(!valid())return;
        List<Column> columns=new ArrayList<>();for(int i=0;i<selected.size();i++)columns.add(FavoriteComparison.project(selected.get(i),details.get(i)));
        // Replacing the loading view must not invoke the old dismiss cancellation.
        comparison.setOnDismissListener(null);comparison.dismiss();comparison=null;
        LinearLayout outside=vertical();outside.setPadding(dp(12),dp(4),dp(12),dp(10));
        ScrollView scroll=new ScrollView(activity);scroll.addView(outside);
        boolean saved=columns.stream().anyMatch(c->!c.fresh);
        if(saved)note(outside,"Một số chi tiết không tải được. Cột “Bản đã lưu” là ảnh chụp thông tin cũ, không phản ánh giá hoặc chỗ trống hiện tại.");
        note(outside,FavoriteComparison.comparablePrices(columns)?"Cùng loại và đơn vị giá danh mục. Giá cuối cùng vẫn phụ thuộc ngày, số khách và báo giá."
            :"Đơn vị hoặc loại dịch vụ khác nhau/chưa xác nhận. Không so sánh trực tiếp giá và không xếp hạng rẻ nhất.");
        if(columns.size()==3)note(outside,"Vuốt ngang để xem đủ 3 mục; vuốt dọc để xem các tiêu chí.");
        HorizontalScrollView horizontal=new HorizontalScrollView(activity);horizontal.setFillViewport(false);outside.addView(horizontal);
        LinearLayout table=vertical();horizontal.addView(table,new HorizontalScrollView.LayoutParams(-2,-2));LinearLayout heads=row(table);int width=columnWidth(columns.size());
        for(Column c:columns){
            LinearLayout col=vertical();col.setPadding(dp(8),dp(4),dp(8),dp(12));heads.addView(col,new LinearLayout.LayoutParams(width,-2));
            ImageView img=new ImageView(activity);img.setScaleType(ImageView.ScaleType.CENTER_CROP);img.setContentDescription("Ảnh "+c.title);col.addView(img,new LinearLayout.LayoutParams(-1,dp(100)));
            String url=AppConfig.resolveImageUrl(c.image);
            Glide.with(activity).load(com.greensteps.mobile.util.CompatText.isBlank(url)?null:url).onlyRetrieveFromCache(!c.fresh).placeholder(R.color.gs_surface_subtle).error(R.color.gs_surface_subtle).centerCrop().into(img);
            TextView title=text(c.title,15,true,R.color.gs_text_primary);title.setPadding(0,dp(7),0,dp(4));col.addView(title);
            col.addView(text(c.fresh?"Vừa tải danh mục":"Bản đã lưu",12,true,c.fresh?R.color.gs_primary:R.color.gs_text_secondary));
        }
        divider(table);
        metric(table,columns,"Loại",c->c.category,false);
        metric(table,columns,"Điểm đến",c->c.destination,false);
        metric(table,columns,"Giá tham khảo",c->c.price==null?"Chưa có giá xác nhận":FormatUtils.money(c.price)+"\n"+c.priceUnit,true);
        metric(table,columns,"Đánh giá",c->c.rating==null?(Integer.valueOf(0).equals(c.reviewCount)?"Chưa có đánh giá":"Chưa có dữ liệu"):String.format(Locale.getDefault(),"%.1f/5",c.rating)+(c.reviewCount==null?"":" • "+c.reviewCount+" lượt"),false);
        metric(table,columns,"Thời lượng",c->c.duration,false);
        metric(table,columns,"Khả năng đặt",c->c.booking,false);
        if(columns.stream().anyMatch(c->"lodging".equals(c.kind))){
            metric(table,columns,"Loại phòng trong danh mục",c->c.roomCount==null?"":c.roomCount+" loại",false);
            metric(table,columns,"Tiện nghi được mô tả",c->c.amenities,false);
        }
        LinearLayout actions=row(table);
        for(Column c:columns){MaterialButton b=new MaterialButton(activity,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText("Xem chi tiết");b.setAllCaps(false);b.setMinHeight(dp(48));b.setContentDescription("Xem chi tiết "+c.title);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(width-dp(8),-2);params.setMargins(dp(4),dp(4),dp(4),dp(4));actions.addView(b,params);
            b.setOnClickListener(v->{if(!valid())return;comparison.dismiss();if(c.fresh){c.detail.isTour=FavoriteComparison.tour(c.saved);activity.startActivity(new Intent(activity,ServiceDetailActivity.class).putExtra("item",c.detail));}else openFallback.accept(c.saved);});
        }
        comparison=new MaterialAlertDialogBuilder(activity).setTitle("So sánh yêu thích").setView(scroll).setNegativeButton("Đóng",null).create();
        comparison.setOnDismissListener(v->{closed=true;for(Call<?> c:calls)c.cancel();calls.clear();});comparison.show();
    }
}