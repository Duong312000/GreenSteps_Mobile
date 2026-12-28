package com.greensteps.mobile.ui;

import android.view.View;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.util.FormatUtils;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import retrofit2.*;

/** Explicit, read-only route discovery. No automatic location, route query, or itinerary write. */
final class RouteDiscoveryDialog {
    record Place(FullApiModels.MapPlaceItem map,CatalogItem catalog) {}
    private final ScheduleEditorActivity host;
    private final List<RouteDiscoveryLogic.Anchor> anchors;
    private final List<RouteDiscoveryLogic.Candidate<Place>> candidates=new ArrayList<>();
    private final BooleanSupplier current,editable;
    private final Consumer<RouteDiscoveryLogic.Match<Place>> add;
    private final int day;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"route-discovery");t.setDaemon(true);return t;});
    private AlertDialog dialog;
    private Call<List<CatalogItem>> fetch;
    private boolean closed,loadedCatalog;
    private int version,limit=20;
    private Spinner interests,distances,minutes,budgets,modes;
    private CheckBox unknown;
    private LinearLayout rows;
    private TextView count,status;
    private MaterialButton load;
    private List<RouteDiscoveryLogic.Match<Place>> ranked=Collections.emptyList();
    private static final int[] KM={1,3,5,10}, MIN={10,20,40,60}, PRICE={0,100000,300000,500000,1000000};
    RouteDiscoveryDialog(ScheduleEditorActivity host,int day,List<RouteDiscoveryLogic.Anchor> anchors,List<FullApiModels.MapPlaceItem> places,BooleanSupplier current,BooleanSupplier editable,Consumer<RouteDiscoveryLogic.Match<Place>> add){
        this.host=host;this.day=day;this.anchors=new ArrayList<>(anchors);this.current=current;this.editable=editable;this.add=add;
        for(var p:places)if(p!=null&&MapResultsLogic.coordinates(p.lat,p.lng)){
            candidates.add(new RouteDiscoveryLogic.Candidate<>(new Place(p,null),p.placeId!=null?p.placeId:p.id,null,p.getDisplayName(),p.address,p.lat,p.lng,MapResultsLogic.categories(p.types),null));
        }
    }
    private int dp(float n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private LinearLayout col(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView text(String value,int size,boolean strong){TextView t=new TextView(host);t.setText(value);t.setTextSize(size);t.setTextColor(host.getColor(R.color.gs_text_primary));if(strong)t.setTypeface(t.getTypeface(),android.graphics.Typeface.BOLD);t.setPadding(0,dp(5),0,dp(5));return t;}
    private MaterialButton button(String label,Runnable action){
        MaterialButton b=new MaterialButton(host,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setAllCaps(false);b.setMinimumHeight(dp(48));b.setText(label);b.setOnClickListener(v->action.run());return b;
    }
    private Spinner spinner(LinearLayout p,String label,String tag,String[] options,int index){
        p.addView(text(label,13,true));Spinner s=new Spinner(host);s.setTag(tag);s.setContentDescription(label);s.setMinimumHeight(dp(48));
        ArrayAdapter<String> a=new ArrayAdapter<>(host,android.R.layout.simple_spinner_item,options);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(index);p.addView(s);return s;
    }
    void show(){
        LinearLayout panel=col();panel.setPadding(dp(20),dp(8),dp(20),dp(16));
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.addView(panel);
        panel.addView(text("Ch\u1ecdn s\u1edf th\u00edch, \u0111\u1ed9 v\u00f2ng, th\u1eddi gian di chuy\u1ec3n t\u0103ng v\u00e0 gi\u00e1 tham kh\u1ea3o. Ch\u1ec9 d\u00f9ng \u0111\u1ecba \u0111i\u1ec3m b\u1ea3n \u0111\u1ed3 \u0111\u00e3 t\u1ea3i; c\u00f3 th\u1ec3 t\u1ea3i th\u00eam danh m\u1ee5c d\u1ecbch v\u1ee5 GreenSteps.",14,false));
        panel.addView(text("\u0110\u1ed9 v\u00f2ng l\u00e0 \u0111\u01b0\u1eddng chim bay qua \u0111i\u1ec3m m\u1edbi so v\u1edbi ch\u1eb7ng c\u0169. Ph\u00fat = \u0111\u1ed9 v\u00f2ng \u00d7 1,25 / t\u1ed1c \u0111\u1ed9 gi\u1ea3 \u0111\u1ecbnh; kh\u00f4ng ph\u1ea3i \u0111\u01b0\u1eddng \u0111i th\u1ef1c, kh\u00f4ng t\u00ednh th\u1eddi l\u01b0\u1ee3ng tham quan, giao th\u00f4ng ho\u1eb7c gi\u1edd m\u1edf c\u1eeda.",12,false));
        String[] labels=new String[MapResultsLogic.Category.values().length+1];labels[0]="T\u1ea5t c\u1ea3";for(var c:MapResultsLogic.Category.values())labels[c.ordinal()+1]=c.label;
        interests=spinner(panel,"S\u1edf th\u00edch","discovery_interest",labels,0);
        distances=spinner(panel,"\u0110\u1ed9 v\u00f2ng t\u1ed1i \u0111a (\u01b0\u1edbc t\u00ednh)","discovery_detour",new String[]{"1 km","3 km","5 km","10 km"},1);
        minutes=spinner(panel,"Ph\u00fat di chuy\u1ec3n t\u0103ng t\u1ed1i \u0111a","discovery_minutes",new String[]{"10 ph\u00fat","20 ph\u00fat","40 ph\u00fat","60 ph\u00fat"},1);
        modes=spinner(panel,"Ph\u01b0\u01a1ng ti\u1ec7n \u01b0\u1edbc t\u00ednh","discovery_mode",new String[]{"\u00d4 t\u00f4 (35 km/h)","Xe m\u00e1y (30 km/h)","\u0110i b\u1ed9 (4 km/h)"},0);
        budgets=spinner(panel,"Gi\u00e1 hi\u1ec3n th\u1ecb t\u1ed1i \u0111a","discovery_budget",new String[]{"Kh\u00f4ng gi\u1edbi h\u1ea1n","100.000 \u0111","300.000 \u0111","500.000 \u0111","1.000.000 \u0111"},0);
        unknown=new CheckBox(host);unknown.setTag("discovery_unknown");unknown.setText("Hi\u1ec7n c\u1ea3 \u0111i\u1ec3m ch\u01b0a bi\u1ebft gi\u00e1 (kh\u00f4ng x\u00e1c nh\u1eadn trong ng\u00e2n s\u00e1ch)");panel.addView(unknown);
        panel.addView(text("Gi\u00e1 d\u1ecbch v\u1ee5 l\u00e0 gi\u00e1 hi\u1ec3n th\u1ecb tham kh\u1ea3o theo \u0111\u01a1n v\u1ecb c\u1ee7a d\u1ecbch v\u1ee5, kh\u00f4ng ph\u1ea3i t\u1ed5ng thanh to\u00e1n; gi\u00e1 0 ho\u1eb7c thi\u1ebfu d\u1eef li\u1ec7u kh\u00f4ng \u0111\u01b0\u1ee3c coi l\u00e0 mi\u1ec5n ph\u00ed.",12,false));
        LinearLayout actions=col();
        load=button("T\u1ea3i danh m\u1ee5c d\u1ecbch v\u1ee5",this::loadCatalog);load.setTag("discovery_load_catalog");actions.addView(load);
        MaterialButton filter=button("\u00c1p d\u1ee5ng b\u1ed9 l\u1ecdc",this::refresh);filter.setTag("discovery_apply");actions.addView(filter);panel.addView(actions);
        status=text("Ch\u01b0a t\u1ea3i th\u00eam danh m\u1ee5c d\u1ecbch v\u1ee5.",12,false);panel.addView(status);
        count=text("",14,true);count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);panel.addView(count);
        rows=col();panel.addView(rows);
        dialog=new MaterialAlertDialogBuilder(host).setTitle("G\u1ee3i \u00fd d\u1ecdc tuy\u1ebfn \u00b7 Ng\u00e0y "+day).setView(scroll).setNegativeButton("\u0110\u00f3ng",null).create();
        dialog.setOnDismissListener(d->{closed=true;version++;if(fetch!=null)fetch.cancel();worker.shutdownNow();});
        dialog.show();refresh();
    }
    private void loadCatalog(){
        if(closed||fetch!=null||loadedCatalog||!current.getAsBoolean())return;
        load.setEnabled(false);status.setText("\u0110ang t\u1ea3i danh m\u1ee5c\u2026");
        fetch=ApiClient.get(host).getServices();
        fetch.enqueue(new Callback<List<CatalogItem>>(){
            public void onResponse(@NonNull Call<List<CatalogItem>> request,@NonNull Response<List<CatalogItem>> response){
                if(closed||request.isCanceled()||host.isFinishing())return;if(!current.getAsBoolean()){dialog.dismiss();return;}fetch=null;
                if(!response.isSuccessful()||response.body()==null){failed();return;}
                loadedCatalog=true;
                int n=0;for(CatalogItem i:response.body()){
                    if(i==null||i.isTour||i.id==null||i.id.isEmpty()||!MapResultsLogic.coordinates(i.actualLatitude(),i.actualLongitude()))continue;
                    if(i.currentData!=null&&Boolean.TRUE.equals(i.currentData.catalogHidden))continue;
                    
                    var types=RouteDiscoveryLogic.catalogCategories(i.type,i.isLodging());
                    double price=i.getPriceValue();Double amount=RouteDiscoveryLogic.knownPrice(price)?price:null;
                    candidates.add(new RouteDiscoveryLogic.Candidate<>(new Place(null,i),null,i.id,i.getDisplayTitle(),i.address,i.actualLatitude(),i.actualLongitude(),types,amount));n++;
                }
                status.setText("\u0110\u00e3 t\u1ea3i "+n+" d\u1ecbch v\u1ee5 c\u00f3 t\u1ecda \u0111\u1ed9. Ch\u1ec9 t\u1eeb danh m\u1ee5c \u0111\u00e3 nh\u1eadn, kh\u00f4ng t\u00ecm to\u00e0n b\u1ed9 khu v\u1ef1c.");refresh();
            }
            public void onFailure(@NonNull Call<List<CatalogItem>> request,@NonNull Throwable error){if(!closed&&!request.isCanceled()){fetch=null;failed();}}
            private void failed(){status.setText("Ch\u01b0a t\u1ea3i \u0111\u01b0\u1ee3c danh m\u1ee5c. V\u1eabn c\u00f3 th\u1ec3 xem \u0111\u1ecba \u0111i\u1ec3m b\u1ea3n \u0111\u1ed3 \u0111\u00e3 t\u1ea3i.");load.setEnabled(true);}
        });
    }
    private void refresh(){
        if(closed||!current.getAsBoolean()){if(dialog!=null)dialog.dismiss();return;}
        int interest=interests.getSelectedItemPosition();MapResultsLogic.Category cat=interest<=0?null:MapResultsLogic.Category.values()[interest-1];
        var filters=new RouteDiscoveryLogic.Filters(cat,KM[Math.max(0,distances.getSelectedItemPosition())],MIN[Math.max(0,minutes.getSelectedItemPosition())],PRICE[Math.max(0,budgets.getSelectedItemPosition())],unknown.isChecked(),RouteDiscoveryLogic.Mode.values()[Math.max(0,modes.getSelectedItemPosition())]);
        int token=++version;limit=20;rows.removeAllViews();count.setText("\u0110ang so s\u00e1nh \u0111\u1ecba \u0111i\u1ec3m \u0111\u00e3 t\u1ea3i\u2026");
        List<RouteDiscoveryLogic.Candidate<Place>> snapshot=new ArrayList<>(candidates);
        worker.execute(()->{var result=RouteDiscoveryLogic.rank(anchors,snapshot,filters);host.runOnUiThread(()->{
            if(closed||token!=version)return;if(!current.getAsBoolean()){dialog.dismiss();return;}ranked=result;render();
        });});
    }
    private String price(RouteDiscoveryLogic.Candidate<Place> c){
        if(!RouteDiscoveryLogic.knownPrice(c.indicativePrice()))return "Ch\u01b0a r\u00f5 gi\u00e1 \u00b7 Kh\u00f4ng x\u00e1c nh\u1eadn trong ng\u00e2n s\u00e1ch";
        CatalogItem i=c.value().catalog();return "Gi\u00e1 hi\u1ec3n th\u1ecb: "+FormatUtils.formatVnd(c.indicativePrice())+(i!=null&&i.isLodging()?" / \u0111\u00eam":" \u00b7 \u0110\u01a1n v\u1ecb theo d\u1ecbch v\u1ee5");
    }
    private void render(){
        rows.removeAllViews();count.setText(ranked.size()+" \u0111i\u1ec3m ph\u00f9 h\u1ee3p trong d\u1eef li\u1ec7u \u0111\u00e3 t\u1ea3i");
        if(ranked.isEmpty()){rows.addView(text("Ch\u01b0a c\u00f3 \u0111i\u1ec3m ph\u00f9 h\u1ee3p. T\u1ea3i danh m\u1ee5c, \u0111\u1ed5i b\u1ed9 l\u1ecdc ho\u1eb7c ch\u1ee7 \u0111\u1ed9ng b\u1eadt \u0111i\u1ec3m ch\u01b0a bi\u1ebft gi\u00e1.",14,false));return;}
        for(int n=0;n<Math.min(limit,ranked.size());n++){
            var match=ranked.get(n);var c=match.candidate();var a=anchors.get(match.afterIndex());var b=anchors.get(match.afterIndex()+1);
            LinearLayout cell=col();cell.setPadding(dp(10),dp(8),dp(10),dp(8));cell.setBackgroundResource(R.drawable.bg_surface_hairline);
            cell.addView(text(c.title(),16,true));cell.addView(text(FormatUtils.safeText(c.address(),"Ch\u01b0a c\u00f3 \u0111\u1ecba ch\u1ec9")+" \u00b7 "+MapResultsLogic.labels(c.categories()),12,false));
            cell.addView(text(String.format(Locale.US,"+%.2f km \u00b7 +%d ph\u00fat (\u01b0\u1edbc t\u00ednh)",match.detourKm(),match.extraMinutes()),14,true));
            cell.addView(text("Gi\u1eefa "+a.title()+" \u2192 "+b.title()+"\n"+price(c),13,false));
            if(match.protectedLeg())cell.addView(text("Ch\u1eb7ng c\u00f3 \u0111i\u1ec3m c\u1ed1 \u0111\u1ecbnh/\u0111\u1eb7t ch\u1ed7. Ch\u1ec9 xem, kh\u00f4ng t\u1ef1 th\u00eam.",12,false));
            else if(!match.orderedTimes())cell.addView(text("Ch\u01b0a c\u00f3 kho\u1ea3ng gi\u1edd h\u1ee3p l\u1ec7 gi\u1eefa hai \u0111i\u1ec3m. Ch\u1ec9 xem.",12,false));
            if(editable.getAsBoolean()&&!match.protectedLeg()&&match.orderedTimes()){
                MaterialButton choose=button("Xem tr\u01b0\u1edbc \u0111\u1ec3 th\u00eam",()->{if(!current.getAsBoolean()||!editable.getAsBoolean()){dialog.dismiss();return;}dialog.dismiss();add.accept(match);});
                choose.setTag("discovery_preview_add");cell.addView(choose);
            }
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(6);rows.addView(cell,lp);
        }
        if(limit<ranked.size())rows.addView(button("Xem th\u00eam \u0111\u1ecba \u0111i\u1ec3m",()->{limit+=20;render();}));
    }
}
