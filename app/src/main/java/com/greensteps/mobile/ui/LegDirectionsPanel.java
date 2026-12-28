package com.greensteps.mobile.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.ActivityNotFoundException;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;
import com.google.android.material.button.MaterialButton;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.util.FormatUtils;
import org.osmdroid.util.GeoPoint;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import retrofit2.Call;
import retrofit2.Response;

/**
 * One native itinerary-sheet content state. Route callbacks never outlive the active leg/mode;
 * the owner restores its day route on close rather than opening another bottom sheet.
 */
final class LegDirectionsPanel {
    static final class Endpoint {
        final String title,address,stableKey;
        final Double lat,lng;
        Endpoint(String title,String address,Double lat,Double lng){this(title,address,lat,lng,null);}
        Endpoint(String title,String address,Double lat,Double lng,String stableKey){
            this.title=(title==null||title.isBlank())?"Điểm dừng":title;
            this.address=address==null?"":address;
            this.lat=lat;this.lng=lng;this.stableKey=stableKey;
        }
        String storageKey(){
            if(stableKey==null||stableKey.isBlank())return null;
            return stableKey+"|"+title+"|"+address+"|"+lat+"|"+lng;
        }
        GeoPoint point(){return new GeoPoint(lat,lng);}
    }
    interface Callback {
        void onRoute(List<GeoPoint> path, Endpoint from, Endpoint to);
        void onClose();
        default void onOpened(View header){}
        default void onLocate(Endpoint destination){}
    }

    private final AppCompatActivity host;
    private final LinearLayout sheet;
    private final View[] itineraryViews;
    private final Callback callback;
    private final Map<View,Integer> previousVisibility=new LinkedHashMap<>();
    private LinearLayout header, body, steps, transport, modes, tabs;
    private NestedScrollView scroll;
    private TextView summary,status,fromLabel,toLabel,planLabel;
    private ProgressBar progress;
    private MaterialButton retry,swap,externalNav,gpsLocation,mapsPreview,directionsTab,transportTab,planRemove;
    private Endpoint from,to;
    private String mode="DRIVE", itineraryKey,destination;
    private boolean editing,opened,showTransport;
    private int requestVersion, transportVersion;
    private Call<FullApiModels.RouteResponse> request;
    private Call<FullApiModels.TransportListResponse> rentalsRequest;
    private FullApiModels.RouteResponse route;
    private String planKey;
    private List<FullApiModels.TransportItem> rentals;

    LegDirectionsPanel(AppCompatActivity host, LinearLayout sheet, View[] itineraryViews, Callback callback) {
        this.host=host; this.sheet=sheet; this.itineraryViews=itineraryViews;this.callback=callback;
    }
    boolean isOpen(){return opened;}
    void open(Endpoint from,Endpoint to){open(from,to,null,"",false);}
    void open(Endpoint from,Endpoint to,String itineraryKey,String destination,boolean canEdit){
        if(from==null||to==null)return;
        if(opened)close();
        this.from=from; this.to=to; this.itineraryKey=itineraryKey;
        this.destination=destination==null?"":destination;
        this.editing=canEdit;
        SessionManager session=new SessionManager(host);
        this.planKey=LegDirectionsLogic.planKey(session.isLoggedIn()?session.getUserId():"guest",
                itineraryKey,from.storageKey(),to.storageKey());
        mode="DRIVE"; showTransport=false; opened=true;rentals=null;
        for(View v:itineraryViews) if(v!=null&&v.getParent()==sheet){previousVisibility.put(v,v.getVisibility());v.setVisibility(View.GONE);}
        create();
        callback.onOpened(header);
        fetch();
    }
    boolean close(){
        if(!opened)return false;
        hide(true);return true;
    }
    void dispose(){
        if(opened)hide(false);
        else cancelRequests();
    }
    private void hide(boolean notify){
        opened=false;cancelRequests();
        if(header!=null)sheet.removeView(header);
        if(scroll!=null)sheet.removeView(scroll);
        for(Map.Entry<View,Integer> e:previousVisibility.entrySet())e.getKey().setVisibility(e.getValue());
        previousVisibility.clear();
        header=null;scroll=null;route=null;from=null;to=null;rentals=null;
        if(notify)callback.onClose();
    }
    private void cancelRequests(){
        requestVersion++;transportVersion++;
        if(request!=null)request.cancel();request=null;
        if(rentalsRequest!=null)rentalsRequest.cancel();rentalsRequest=null;
    }
    private int dp(float n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String value,int size,boolean strong){
        TextView t=new TextView(host);t.setText(value);t.setTextSize(size);t.setTextColor(host.getColor(strong?R.color.gs_text_primary:R.color.gs_text_secondary));
        if(strong)t.setTypeface(null,android.graphics.Typeface.BOLD);
        return t;
    }
    private MaterialButton button(String label){
        MaterialButton b=new MaterialButton(host,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(label);b.setAllCaps(false);b.setCornerRadius(dp(12));b.setMinimumHeight(dp(44));b.setMinHeight(dp(44));b.setInsetTop(dp(2));b.setInsetBottom(dp(2));b.setTextSize(13);
        return b;
    }
    private void fill(LinearLayout target,View child){target.addView(child,new LinearLayout.LayoutParams(-1,-2));}
    private void weighted(LinearLayout target,View child,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1f);p.setMargins(dp(margin),0,dp(margin),0);target.addView(child,p);
    }
    private void gap(LinearLayout target,int h){View v=new View(host);target.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private void create(){
        header=column();header.setPadding(dp(16),dp(7),dp(16),dp(6));
        View handle=new View(host);handle.setBackgroundResource(R.drawable.gs_handle);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(34),dp(4));hp.gravity=Gravity.CENTER_HORIZONTAL;header.addView(handle,hp);
        LinearLayout top=row();
        MaterialButton back=button("‹ Lịch trình");back.setContentDescription("Trở lại lịch trình");top.addView(back,new LinearLayout.LayoutParams(-2,-2));back.setOnClickListener(v->close());
        TextView title=text("Chỉ đường chặng",15,true);title.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);top.addView(title,new LinearLayout.LayoutParams(0,-2,1f));
        fill(header,top);
        summary=text("Đang tải tuyến Google Maps…",14,true);summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);fill(header,summary);
        sheet.addView(header,new LinearLayout.LayoutParams(-1,-2));
        scroll=new NestedScrollView(host);scroll.setFillViewport(false);scroll.setClipToPadding(false);
        scroll.setNestedScrollingEnabled(true);
        body=column();body.setPadding(dp(16),dp(4),dp(16),dp(18));scroll.addView(body,new androidx.core.widget.NestedScrollView.LayoutParams(-1,-2));
        sheet.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));

        fromLabel=text("",15,true);fill(body,fromLabel);fromLabel.setPadding(0,dp(5),0,dp(6));
        LinearLayout addresses=row();
        toLabel=text("",15,true);addresses.addView(toLabel,new LinearLayout.LayoutParams(0,-2,1f));
        swap=button("Đảo chiều");swap.setContentDescription("Đảo chiều xem tuyến, không sửa lịch trình");addresses.addView(swap,new LinearLayout.LayoutParams(-2,-2));swap.setOnClickListener(v->{
            Endpoint oldFrom=from;from=to;to=oldFrom;
            // A reversed preview is not the scheduled leg; disable the draft vehicle choice.
            planKey=null; editing=false;showEndpoints();fetch();if(showTransport)renderTransport();
        });fill(body,addresses);showEndpoints();
        gap(body,8);
        modes=row();fill(body,modes);renderModes();
        tabs=row();directionsTab=button("Đường đi");transportTab=button("Phương tiện");
        weighted(tabs,directionsTab,3);weighted(tabs,transportTab,3);fill(body,tabs);
        directionsTab.setOnClickListener(v->selectTab(false));transportTab.setOnClickListener(v->selectTab(true));
        steps=column();transport=column();
        fill(body,steps);fill(body,transport);
        status=text("",13,false);
        progress=new ProgressBar(host,null,android.R.attr.progressBarStyleSmall);LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(dp(24),dp(24));pp.gravity=Gravity.CENTER_HORIZONTAL;steps.addView(progress,pp);fill(steps,status);
        // A single retry and a single turn-by-turn action, never a second modal overlay.
        retry=button("Thử lại");fill(steps,retry);retry.setOnClickListener(v->fetch());
        externalNav=button("Dẫn đường với Google Maps");externalNav.setContentDescription("Mở ứng dụng Google Maps để dẫn đường từ vị trí hiện tại");fill(steps,externalNav);externalNav.setOnClickListener(v->launchNavigation());
        gpsLocation=button("Vị trí GPS trên bản đồ");gpsLocation.setContentDescription("Hiển thị vị trí hiện tại trên bản đồ khi bạn đồng ý");fill(steps,gpsLocation);gpsLocation.setOnClickListener(v->{if(validEndpoints())callback.onLocate(to);});
        mapsPreview=button("Mở tuyến này trong Google Maps");fill(steps,mapsPreview);mapsPreview.setOnClickListener(v->launchPreview());
        selectTab(false);
    }
    private void showEndpoints(){
        fromLabel.setText("Từ  •  "+from.title+(from.address.isBlank()?"":"\n"+from.address));
        toLabel.setText("Đến  •  "+to.title+(to.address.isBlank()?"":"\n"+to.address));
    }
    private boolean validEndpoints(){return from!=null&&to!=null&&LegDirectionsLogic.valid(from.lat,from.lng)&&LegDirectionsLogic.valid(to.lat,to.lng);}
    private void tint(MaterialButton b,boolean selected){
        b.setBackgroundTintList(ColorStateList.valueOf(host.getColor(selected?R.color.gs_primary:R.color.gs_bg_primary)));
        b.setTextColor(host.getColor(selected?R.color.gs_on_primary:R.color.gs_text_primary));
        b.setSelected(selected);
    }
    private void renderModes(){
        modes.removeAllViews();
        String[] names={"Ô tô","Xe máy","Đi bộ"},values={"DRIVE","TWO_WHEELER","WALK"};
        for(int i=0;i<values.length;i++){
            String chosen=values[i];
            MaterialButton b=button(names[i]);b.setContentDescription(names[i]+" – phương tiện chỉ đường");weighted(modes,b,2);tint(b,chosen.equals(mode));
            b.setOnClickListener(v->{if(!chosen.equals(mode)){mode=chosen;renderModes();fetch();if(showTransport)renderTransport();}});
        }
    }
    private void selectTab(boolean vehicle){
        showTransport=vehicle;steps.setVisibility(vehicle?View.GONE:View.VISIBLE);transport.setVisibility(vehicle?View.VISIBLE:View.GONE);
        tint(directionsTab,!vehicle);tint(transportTab,vehicle);
        if(vehicle){renderTransport();if(rentals==null)fetchRentals();}
    }
    private boolean current(int expected,Call<?> call){return opened&&!host.isFinishing()&&!host.isDestroyed()&&expected==requestVersion&&call==request&&!call.isCanceled();}
    private void clearStepRows(){
        while(steps.getChildCount()>6)steps.removeViewAt(steps.getChildCount()-1);
    }
    private void fetch(){
        if(!opened)return;
        final int version=++requestVersion;
        if(request!=null)request.cancel();request=null;route=null;
        clearStepRows();
        callback.onRoute(Collections.emptyList(),from,to);
        retry.setVisibility(View.GONE);externalNav.setEnabled(validEndpoints());gpsLocation.setEnabled(validEndpoints());mapsPreview.setEnabled(validEndpoints());progress.setVisibility(View.VISIBLE);
        if(!validEndpoints()){
            failure("Hãy chọn tọa độ cho cả hai điểm trong lịch trình.",false);return;
        }
        if(LegDirectionsLogic.same(from.lat,from.lng,to.lat,to.lng)){
            progress.setVisibility(View.GONE);
            summary.setText("Cùng vị trí");
            status.setText("Hai điểm hiện có cùng tọa độ. Không cần tính đường đi giữa chúng.");
            externalNav.setEnabled(true);return;
        }
        summary.setText("Đang tính tuyến Google Maps…");status.setText("Đang cập nhật khoảng cách, thời gian và các bước.");
        final String chosenMode=mode;
        request=ApiClient.get(host).computeMapRoute(new FullApiModels.RouteRequest(
            new FullApiModels.LatLngPoint(from.lat,from.lng),new FullApiModels.LatLngPoint(to.lat,to.lng),Collections.emptyList(),chosenMode));
        request.enqueue(new retrofit2.Callback<FullApiModels.RouteResponse>(){
            public void onResponse(Call<FullApiModels.RouteResponse> c,Response<FullApiModels.RouteResponse> r){
                if(!current(version,c))return;
                FullApiModels.RouteResponse data=r.isSuccessful()?r.body():null;
                if(data==null||!data.success){failure("Chưa tìm được đường cho phương tiện này. Hãy thử lại hoặc chọn phương tiện khác.",true);return;}
                if(data.travelMode!=null&&!chosenMode.equals(data.travelMode)){
                    failure("Google Maps chưa trả đúng phương tiện đã chọn.",true);return;
                }
                List<FullApiModels.LatLngPoint> best=data.getBestPath();List<GeoPoint> points=new ArrayList<>();
                if(best!=null)for(FullApiModels.LatLngPoint p:best)if(p!=null&&LegDirectionsLogic.valid(p.lat,p.lng))points.add(new GeoPoint(p.lat,p.lng));
                if(points.size()<2){failure("Google Maps chưa trả về tuyến đường hợp lệ. Hãy thử lại.",true);return;}
                route=data;progress.setVisibility(View.GONE);
                summary.setText(routeSummary(data));
                status.setText("Tuyến đường do Google Routes cung cấp. Thời gian có thể thay đổi khi di chuyển."+
                        ("DRIVE".equals(chosenMode)?"":"\nLưu ý: tuyến đi bộ/xe hai bánh đang ở giai đoạn thử nghiệm, có thể thiếu lối đi phù hợp."));
                renderSteps(data);
                callback.onRoute(points,from,to);
            }
            public void onFailure(Call<FullApiModels.RouteResponse> c,Throwable t){
                if(current(version,c))failure("Không tải được tuyến đường. Kiểm tra mạng rồi thử lại.",true);
            }
        });
    }
    private String routeSummary(FullApiModels.RouteResponse r){
        String distance=r.distanceMeters>0?(r.distanceMeters<1000?Math.round(r.distanceMeters)+" m":String.format(Locale.forLanguageTag("vi-VN"),"%.1f km",r.kilometers())):
                (r.distanceText!=null&&!r.distanceText.isBlank()?r.distanceText:"Chưa có khoảng cách");
        String time=r.durationSeconds>0?duration(r.durationSeconds):(r.durationText!=null&&!r.durationText.isBlank()?r.durationText:"Chưa có thời gian");
        return distance+"  •  "+time;
    }
    private String duration(double seconds){
        long min=Math.max(1,Math.round(seconds/60));
        return min<60?min+" phút":(min/60)+" giờ"+(min%60==0?"":" "+(min%60)+" phút");
    }
    private void failure(String text,boolean again){progress.setVisibility(View.GONE);summary.setText("Chưa có tuyến");status.setText(text);retry.setVisibility(again?View.VISIBLE:View.GONE);}
    private void renderSteps(FullApiModels.RouteResponse r){
        if(r.steps==null||r.steps.isEmpty()){
            TextView t=text("Không có hướng dẫn từng bước cho tuyến này.",13,false);t.setPadding(0,dp(9),0,dp(8));fill(steps,t);return;
        }
        // Place actionable step list after GPS action, not under an overlay.
        TextView heading=text("Các bước di chuyển",16,true);heading.setPadding(0,dp(12),0,dp(5));fill(steps,heading);
        int index=1;
        for(FullApiModels.RouteStep step:r.steps){
            if(step==null||step.instruction==null||step.instruction.isBlank())continue;
            LinearLayout line=row();line.setPadding(0,dp(10),0,dp(10));
            TextView number=text(String.valueOf(index++),15,true);number.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);line.addView(number,new LinearLayout.LayoutParams(dp(30),-2));
            LinearLayout labels=column();labels.addView(text(android.text.Html.fromHtml(step.instruction,android.text.Html.FROM_HTML_MODE_LEGACY).toString(),14,true));
            String detail=step.distance!=null?step.distance:step.meters>0?step.meters+" m":"";
            if(step.duration!=null&&!step.duration.isBlank())detail+=(detail.isEmpty()?"":"  •  ")+step.duration;
            if(!detail.isBlank()){TextView detailText=text(detail,12,false);detailText.setPadding(0,dp(3),0,0);fill(labels,detailText);}
            line.addView(labels,new LinearLayout.LayoutParams(0,-2,1f));fill(steps,line);
            View divider=new View(host);divider.setBackgroundColor(host.getColor(R.color.gs_border_hairline));steps.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        }
    }
    private void launchPreview(){
        if(!validEndpoints())return;
        Uri link=Uri.parse("https://www.google.com/maps/dir/?api=1&origin="+from.lat+","+from.lng+"&destination="+to.lat+","+to.lng+"&travelmode="+LegDirectionsLogic.mapsMode(mode));
        try{
            host.startActivity(new Intent(Intent.ACTION_VIEW,link).setPackage("com.google.android.apps.maps"));
        }catch(ActivityNotFoundException e){
            try{host.startActivity(new Intent(Intent.ACTION_VIEW,link));}
            catch(ActivityNotFoundException ignored){Toast.makeText(host,"Không có ứng dụng mở Google Maps.",Toast.LENGTH_LONG).show();}
        }
    }
    private void launchNavigation(){
        if(!validEndpoints())return;
        Uri nav=Uri.parse("google.navigation:q="+to.lat+","+to.lng+"&mode="+LegDirectionsLogic.nativeNavMode(mode));
        try{
            Intent i=new Intent(Intent.ACTION_VIEW,nav).setPackage("com.google.android.apps.maps");host.startActivity(i);
        }catch(ActivityNotFoundException e){
            try{
                Uri web=Uri.parse("https://www.google.com/maps/dir/?api=1&destination="+to.lat+","+to.lng+"&travelmode="+LegDirectionsLogic.mapsMode(mode)+"&dir_action=navigate");
                host.startActivity(new Intent(Intent.ACTION_VIEW,web));
            }catch(ActivityNotFoundException noHandler){
                Toast.makeText(host,"Không có ứng dụng mở Google Maps.",Toast.LENGTH_LONG).show();
            }
        }
    }
    private SharedPreferences plans(){return host.getSharedPreferences("itinerary_leg_transport_v1",Context.MODE_PRIVATE);}
    private void fetchRentals(){
        if(rentalsRequest!=null||!opened)return;
        final int version=++transportVersion;
        rentalsRequest=ApiClient.get(host).getTransportRentals();
        rentalsRequest.enqueue(new retrofit2.Callback<FullApiModels.TransportListResponse>(){
            public void onResponse(Call<FullApiModels.TransportListResponse> c,Response<FullApiModels.TransportListResponse> r){
                if(!opened||host.isFinishing()||host.isDestroyed()||version!=transportVersion||c!=rentalsRequest||c.isCanceled())return;
                rentalsRequest=null;
                FullApiModels.TransportListResponse value=r.isSuccessful()?r.body():null;
                if(value==null){if(showTransport)renderRentalFailure();return;}
                rentals=value.rentals!=null?value.rentals:value.data!=null?value.data:Collections.emptyList();
                if(showTransport)renderTransport();
            }
            public void onFailure(Call<FullApiModels.TransportListResponse> c,Throwable error){
                if(opened&&version==transportVersion&&c==rentalsRequest&&!c.isCanceled()){
                    rentalsRequest=null;if(showTransport)renderRentalFailure();
                }
            }
        });
    }
    private void renderRentalFailure(){
        transport.removeAllViews();fill(transport,text("Chưa tải được danh sách xe.",14,true));
        MaterialButton again=button("Thử tải lại");fill(transport,again);again.setOnClickListener(v->{renderTransport();fetchRentals();});
        appendBrowseAll();
    }
    private void renderTransport(){
        transport.removeAllViews();
        TextView note=text("Chọn phương tiện phù hợp cho chặng. Giá công bố của đơn vị cho thuê không phải báo giá chuyến đi; kiểm tra lại ngày giờ và điều kiện khi mở dịch vụ.",13,false);note.setPadding(0,dp(6),0,dp(12));fill(transport,note);
        if(planKey!=null){
            String existing=plans().getString(planKey,null);
            if(existing!=null){
                planLabel=text("Dự kiến trên máy: "+existing+"\nChưa đặt xe hoặc cộng vào tổng tiền.",14,true);fill(transport,planLabel);
                if(editing){planRemove=button("Bỏ lựa chọn dự kiến");fill(transport,planRemove);planRemove.setOnClickListener(v->{
                    if(plans().edit().remove(planKey).commit())renderTransport();
                    else Toast.makeText(host,"Chưa bỏ được lựa chọn.",Toast.LENGTH_SHORT).show();
                });}
            }
        }
        if("WALK".equals(mode)){
            fill(transport,text("Đang chọn đi bộ. Không cần đặt phương tiện cho chặng.",14,true));appendBrowseAll();return;
        }
        if(rentals==null){fill(transport,text("Đang tải danh sách phương tiện…",14,false));return;}
        int count=0;
        for(FullApiModels.TransportItem item:rentals){
            if(item==null||item.getId().isEmpty()||Boolean.FALSE.equals(item.available))continue;
            if(!LegDirectionsLogic.relevantArea(destination,item.pickupLocation))continue;
            String vehicle=LegDirectionsLogic.normalize(item.vehicleType+" "+(item.vehicle==null?"":item.vehicle.type)+" "+item.getDisplayTitle());
            boolean motor=vehicle.contains("motorbike")||vehicle.contains("motorcycle")||vehicle.contains("xe may")||vehicle.contains("scooter");
            if("TWO_WHEELER".equals(mode)!=motor)continue;
            if(count++>=12)break;
            LinearLayout card=column();card.setPadding(dp(12),dp(10),dp(12),dp(8));
            android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();
            background.setCornerRadius(dp(12));background.setColor(host.getColor(R.color.gs_bg_primary));background.setStroke(dp(1),host.getColor(R.color.gs_border_hairline));card.setBackground(background);
            fill(card,text(item.getDisplayTitle(),15,true));fill(card,text(item.pickupLocation==null?"Địa điểm chưa xác định":item.pickupLocation,12,false));
            if(item.pricePerDay!=null&&item.pricePerDay>0)fill(card,text(FormatUtils.money(item.pricePerDay)+" / ngày",14,true));
            else if(item.pricePerHour!=null&&item.pricePerHour>0)fill(card,text(FormatUtils.money(item.pricePerHour)+" / giờ",14,true));
            else fill(card,text("Chưa có giá công bố",13,false));
            MaterialButton detail=button("Xem dịch vụ");fill(card,detail);detail.setOnClickListener(v->openRental(item));
            if(editing&&planKey!=null){
                MaterialButton choose=button("Lưu lựa chọn dự kiến");fill(card,choose);
                choose.setOnClickListener(v->{
                    String display=item.getDisplayTitle();
                    if(plans().edit().putString(planKey,display).commit())renderTransport();
                    else Toast.makeText(host,"Chưa lưu được lựa chọn.",Toast.LENGTH_SHORT).show();
                });
            }
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);transport.addView(card,lp);
        }
        if(count==0)fill(transport,text("Chưa có phương tiện phù hợp khu vực và loại xe đang chọn. Có thể xem toàn bộ danh sách.",14,true));
        appendBrowseAll();
    }
    private void appendBrowseAll(){
        MaterialButton browse=button("Xem tất cả phương tiện");fill(transport,browse);
        browse.setOnClickListener(v->host.startActivity(new Intent(host,TransportActivity.class)));
    }
    private void openRental(FullApiModels.TransportItem item){
        Intent i=new Intent(host,TransportDetailActivity.class);
        i.putExtra("image",item.getDisplayImage());i.putExtra("id",item.getId());i.putExtra("kind","rental");
        i.putExtra("title",item.getDisplayTitle());i.putExtra("price",item.getPriceValue());
        host.startActivity(i);
    }
}
