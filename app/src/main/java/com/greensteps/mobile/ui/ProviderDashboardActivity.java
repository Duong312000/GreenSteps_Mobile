package com.greensteps.mobile.ui;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.AuthModels;
import com.greensteps.mobile.data.model.ProviderModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.domain.ProviderQueueRules;
import com.greensteps.mobile.domain.ProviderQueueRules.Kind;
import java.text.SimpleDateFormat;
import java.util.*;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** A separate provider-only workspace; all records and allowed actions come from the server. */
public final class ProviderDashboardActivity extends AppCompatActivity {
    private final List<ProviderModels.Order> orders=new ArrayList<>(), visible=new ArrayList<>();
    private SessionManager session;
    private String account,token,fromDate,toDate,kind,scanOrderId,scanCode;
    private boolean authorized,busy,more,actionOnly,snapshotVerified,truncated;
    private Kind queueSelected=Kind.NONE;
    private int page=1,version;
    private TextView header,summary,status,empty,queueHint;
    private EditText query;
    private ProgressBar progress;
    private MaterialButton refresh,loadMore,today,upcoming,all,date,actionFilter,typeFilter,queueAccept,queueCheckIn,queueComplete;
    private RecyclerView list;
    private OrderAdapter adapter;
    private ActivityResultLauncher<Intent> scanner;
    private Call<?> inFlight;
    private androidx.appcompat.app.AlertDialog detailDialog;
    private static final int LIMIT=50;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        session=new SessionManager(this);
        account=session.getUserId();token=session.getToken();
        if(state!=null){fromDate=state.getString("from");toDate=state.getString("to");kind=state.getString("kind");actionOnly=state.getBoolean("action");scanOrderId=state.getString("scanOrder");try{Kind saved=Kind.valueOf(state.getString("queue","NONE"));if(saved==Kind.ACCEPT||saved==Kind.CHECK_IN||saved==Kind.COMPLETE){queueSelected=saved;actionOnly=false;}}catch(IllegalArgumentException ignored){}}
        scanner=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
            if(result.getResultCode()!=RESULT_OK||result.getData()==null){scanOrderId=null;return;}
            scanCode=ProviderVoucherCode.fromScan(result.getData().getStringExtra(ProviderVoucherScannerActivity.EXTRA_VOUCHER_CODE));
            if(scanCode==null){toast("Mã vé không hợp lệ.");scanOrderId=null;return;}
            showScannedWhenReady();
        });
        getWindow().setStatusBarColor(getColor(R.color.gs_primary_dark));
        getWindow().setNavigationBarColor(getColor(R.color.gs_bg_primary));
        build();
        verifyAccount();
    }
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("from",fromDate);state.putString("to",toDate);state.putString("kind",kind);state.putBoolean("action",actionOnly);state.putString("scanOrder",scanOrderId);state.putString("queue",queueSelected.name());}
    @Override protected void onResume(){super.onResume();if(session!=null&&!sameAccount()){lock("Phiên đăng nhập đã thay đổi.");}}
    @Override protected void onDestroy(){version++;if(inFlight!=null)inFlight.cancel();if(detailDialog!=null)detailDialog.dismiss();scanCode=null;super.onDestroy();}
    private boolean sameAccount(){return session!=null&&session.isLoggedIn()&&account!=null&&!account.isBlank()&&Objects.equals(account,session.getUserId())&&Objects.equals(token,session.getToken());}
    private boolean current(int v){return !isDestroyed()&&!isFinishing()&&v==version&&sameAccount();}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(getColor(color));if(bold)t.setTypeface(t.getTypeface(),Typeface.BOLD);return t;}
    private MaterialButton button(String label,boolean filled){
        MaterialButton b=new CinematicButton(this);b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(48));b.setTextSize(13);b.setInsetTop(dp(2));b.setInsetBottom(dp(2));b.setCornerRadius(dp(9));
        b.setTextColor(getColor(filled?android.R.color.white:R.color.gs_primary));b.setBackgroundTintList(ColorStateList.valueOf(getColor(filled?R.color.gs_primary:R.color.gs_bg_primary)));
        b.setStrokeColor(ColorStateList.valueOf(getColor(R.color.gs_border_hairline)));b.setStrokeWidth(filled?0:dp(1));return b;
    }
    private GradientDrawable paper(){GradientDrawable d=new GradientDrawable();d.setColor(getColor(R.color.gs_bg_primary));d.setCornerRadius(dp(12));d.setStroke(dp(1),getColor(R.color.gs_border_hairline));return d;}
    private void build(){
        LinearLayout root=col();root.setBackgroundColor(getColor(R.color.gs_bg_primary));
        LinearLayout top=col();top.setPadding(dp(16),dp(12),dp(16),dp(13));top.setBackgroundColor(getColor(R.color.gs_primary_dark));
        LinearLayout nav=row();TextView brand=text("GREENSTEPS  /  PROVIDER",12,android.R.color.white,true);nav.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton browse=button("Khám phá",false);browse.setContentDescription("Trở về chế độ khách du lịch");browse.setOnClickListener(v->openTraveler());nav.addView(browse);
        top.addView(nav);header=text("Không gian đối tác",27,android.R.color.white,true);top.addView(header);
        top.addView(text("Quản lý đơn đã xác minh và lịch phục vụ",14,android.R.color.white,false));
        root.addView(top);
        LinearLayout filters=col();filters.setPadding(dp(14),dp(8),dp(14),dp(4));
        summary=text("Đang xác minh tài khoản...",15,R.color.gs_text_primary,true);filters.addView(summary);
        query=new EditText(this);query.setSingleLine(true);query.setHint("Tìm mã đơn hoặc tên dịch vụ");query.setTextSize(15);query.setPadding(dp(12),dp(6),dp(12),dp(6));query.setBackground(paper());
        filters.addView(query,new LinearLayout.LayoutParams(-1,dp(49)));
        query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){render();}public void afterTextChanged(Editable e){}});
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);LinearLayout chips=row();
        all=button("Tất cả",false);all.setOnClickListener(v->changeDate(null,null));chips.addView(all);
        today=button("Đến hôm nay",false);today.setOnClickListener(v->changeDate(today(),today()));chips.addView(today);
        upcoming=button("Sắp tới",false);upcoming.setOnClickListener(v->changeDate(today(),null));chips.addView(upcoming);
        date=button("Chọn ngày",false);date.setOnClickListener(v->chooseDate());chips.addView(date);
        typeFilter=button("Dịch vụ / tour",false);typeFilter.setOnClickListener(v->chooseType());chips.addView(typeFilter);
        actionFilter=button("Cần xử lý",false);actionFilter.setOnClickListener(v->{if(!busy){actionOnly=!actionOnly;queueSelected=Kind.NONE;render();}});chips.addView(actionFilter);strip.addView(chips);
        filters.addView(strip);
        TextView queueTitle=text("H\u00e0ng ch\u1edd t\u00e1c nghi\u1ec7p",14,R.color.gs_text_primary,true);
        queueTitle.setPadding(0,dp(4),0,0);filters.addView(queueTitle);
        LinearLayout queueRow=row();
        queueAccept=button("X\u00e1c nh\u1eadn",false);queueCheckIn=button("Check-in",false);queueComplete=button("Ho\u00e0n t\u1ea5t",false);
        queueAccept.setOnClickListener(v->chooseQueue(Kind.ACCEPT));queueCheckIn.setOnClickListener(v->chooseQueue(Kind.CHECK_IN));queueComplete.setOnClickListener(v->chooseQueue(Kind.COMPLETE));
        for(MaterialButton qButton:new MaterialButton[]{queueAccept,queueCheckIn,queueComplete}){
            qButton.setMinHeight(dp(52));qButton.setSingleLine(false);qButton.setMaxLines(2);qButton.setPadding(dp(3),0,dp(3),0);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(qButton!=queueAccept)lp.leftMargin=dp(6);queueRow.addView(qButton,lp);
        }
        filters.addView(queueRow);
        queueHint=text("",12,R.color.gs_text_muted,false);queueHint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);filters.addView(queueHint);
        LinearLayout feedback=row();status=text("",13,R.color.gs_text_muted,false);feedback.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        refresh=button("Tải lại",false);refresh.setOnClickListener(v->verifyAccount());feedback.addView(refresh);filters.addView(feedback);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setVisibility(View.GONE);filters.addView(progress);
        root.addView(filters);
        list=new RecyclerView(this);list.setLayoutManager(new LinearLayoutManager(this));list.setClipToPadding(false);list.setPadding(dp(14),dp(4),dp(14),dp(8));adapter=new OrderAdapter();list.setAdapter(adapter);
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        empty=text("",15,R.color.gs_text_muted,false);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(20),dp(24),dp(20),dp(24));empty.setVisibility(View.GONE);
        root.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=row();footer.setPadding(dp(14),dp(4),dp(14),dp(5));loadMore=button("Tải thêm",false);loadMore.setOnClickListener(v->loadOrders(false));footer.addView(loadMore,new LinearLayout.LayoutParams(0,-2,1));
        MaterialButton logout=button("Đăng xuất",false);logout.setOnClickListener(v->askLogout());footer.addView(logout);root.addView(footer);
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{var bars=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());var ime=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));return insets;});
        setContentView(root);render();
    }
    private void openTraveler(){startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));finish();}
    private void askLogout(){new MaterialAlertDialogBuilder(this).setTitle("Đăng xuất đối tác?").setMessage("Không xóa hay thay đổi đơn đặt.").setNegativeButton("Ở lại",null).setPositiveButton("Đăng xuất",(d,w)->{
        if(sameAccount()){ApiClient.get(this).logout().enqueue(new Callback<>(){public void onResponse(Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> c,Response<com.greensteps.mobile.data.model.BookingModels.BasicResponse> r){}public void onFailure(Call<com.greensteps.mobile.data.model.BookingModels.BasicResponse> c,Throwable t){}});session.clearSession();}
        startActivity(new Intent(this,AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));finish();
    }).show();}
    private void setBusy(boolean b){busy=b;progress.setVisibility(b?View.VISIBLE:View.GONE);refresh.setEnabled(!b);loadMore.setEnabled(!b&&authorized&&more);}
    private void lock(String message){version++;if(inFlight!=null)inFlight.cancel();authorized=false;orders.clear();more=false;snapshotVerified=false;truncated=false;queueSelected=Kind.NONE;actionOnly=false;scanCode=null;scanOrderId=null;if(detailDialog!=null)detailDialog.dismiss();setBusy(false);status.setText(message);render();}
    private void verifyAccount(){
        if(!sameAccount()){lock("Đăng nhập bằng tài khoản đối tác để tiếp tục.");return;}
        if(busy)return;
        int v=++version;authorized=false;orders.clear();more=false;snapshotVerified=false;truncated=false;setBusy(true);status.setText("Đang kiểm tra quyền đối tác…");render();
        Call<AuthModels.ProfileResponse> c=ApiClient.get(this).getProfile();inFlight=c;
        c.enqueue(new Callback<>(){public void onResponse(Call<AuthModels.ProfileResponse> call,Response<AuthModels.ProfileResponse> r){
            if(!current(v))return;setBusy(false);
            var u=r.body()==null?null:r.body().user;
            if(!r.isSuccessful()||u==null||!Objects.equals(account,u.id)||!"provider".equals(u.role)){if(u!=null&&Objects.equals(account,u.id))session.setRole(u.role);lock("Chỉ tài khoản Provider đã được cấp quyền mới dùng được khu vực này.");return;}
            authorized=true;session.setRole(u.role);header.setText("Không gian đối tác");loadOrders(true);
        }public void onFailure(Call<AuthModels.ProfileResponse> call,Throwable t){if(current(v))lock("Không thể xác minh quyền. Kiểm tra mạng và thử lại.");}});
    }
    private void loadOrders(boolean reset){
        if(!authorized||!sameAccount()||busy)return;
        if(reset){page=1;orders.clear();more=false;snapshotVerified=false;truncated=false;}else if(!more||!snapshotVerified)return;
        int v=++version;int requesting=page;setBusy(true);status.setText("Đang lấy đơn từ máy chủ…");render();
        Call<ProviderModels.OrdersResponse> c=ApiClient.get(this).providerMobileOrders(requesting,LIMIT,fromDate,toDate,kind);inFlight=c;
        c.enqueue(new Callback<>(){public void onResponse(Call<ProviderModels.OrdersResponse> call,Response<ProviderModels.OrdersResponse> r){
            if(!current(v))return;setBusy(false);
            if(r.code()==401||r.code()==403){lock("Không còn quyền xem đơn đối tác.");return;}
            if(!r.isSuccessful()||r.body()==null||!r.body().success||r.body().orders==null){snapshotVerified=false;scanCode=null;scanOrderId=null;status.setText(r.code()==404?"Máy chủ chưa hỗ trợ Provider Mobile.":"Không tải được đơn. Hãy thử lại.");more=false;render();return;}
            Set<String> ids=new HashSet<>();for(var o:orders)ids.add(o.id);
            for(var o:r.body().orders)if(o!=null&&o.id!=null&&!o.id.isBlank()&&ids.add(o.id))orders.add(o);
            page=requesting+1;more=Boolean.TRUE.equals(r.body().hasMore);truncated=Boolean.TRUE.equals(r.body().truncated);snapshotVerified=true;status.setText("Dữ liệu máy chủ"+(Boolean.TRUE.equals(r.body().truncated)?" • giới hạn danh sách, hãy chọn ngày":more?" • còn đơn chưa tải":""));render();showScannedWhenReady();
        }public void onFailure(Call<ProviderModels.OrdersResponse> call,Throwable t){if(!current(v))return;setBusy(false);snapshotVerified=false;more=false;scanCode=null;scanOrderId=null;status.setText("Mất kết nối. Thử tải lại để xác minh dữ liệu.");render();}});
    }
    private void changeDate(String from,String to){if(busy)return;fromDate=from;toDate=to;loadOrders(true);render();}
    private String today(){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);f.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));return f.format(new Date());}
    private void chooseDate(){if(busy)return;Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));new DatePickerDialog(this,(v,y,m,d)->{String chosen=String.format(Locale.ROOT,"%04d-%02d-%02d",y,m+1,d);changeDate(chosen,chosen);},c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show();}
    private void chooseType(){if(busy)return;new MaterialAlertDialogBuilder(this).setTitle("Loại đơn").setItems(new String[]{"Tất cả","Dịch vụ","Tour"},(d,w)->{kind=w==1?"service":w==2?"tour":null;loadOrders(true);render();}).show();}
    private String safe(String s){return s==null||s.isBlank()?"—":s;}
    private String statusLabel(ProviderModels.Order o){
        if(ProviderQueueRules.classify(o)==Kind.CONTRADICTORY)return "C\u1ea7n x\u00e1c minh l\u1ea1i tr\u1ea1ng th\u00e1i";
        if("completed".equals(o.status)||"completed".equals(o.operationStatus))return "Hoàn thành";
        if("ongoing".equals(o.operationStatus)||"in_progress".equals(o.operationStatus))return "Đang phục vụ";
        if("cancelled".equals(o.bookingStatus)||"rejected".equals(o.status)||"refunded".equals(o.status))return "Đã hủy / hoàn";
        if(Boolean.TRUE.equals(o.canAccept))return "Cần xác nhận";
        if(Boolean.TRUE.equals(o.canCheckIn))return "Sẵn sàng check-in";
        if("accepted".equals(o.bookingStatus))return "Đã xác nhận";
        if("paid".equals(o.paymentStatus))return "Đã thanh toán";
        if("unpaid".equals(o.paymentStatus)||"pending".equals(o.status))return "Chờ thanh toán";
        return "Trạng thái: "+safe(o.status);
    }
    private String displayDate(String d){if(d!=null&&d.matches("\\d{4}-\\d{2}-\\d{2}.*"))return d.substring(8,10)+"/"+d.substring(5,7)+"/"+d.substring(0,4);return safe(d);}
    private void chooseQueue(Kind kind){
        if(!authorized||busy||!snapshotVerified||!sameAccount())return;
        queueSelected=queueSelected==kind?Kind.NONE:kind;actionOnly=false;render();
        if(list!=null)list.scrollToPosition(0);
    }
    private void queueButton(MaterialButton button,String label,int count,Kind kind,boolean enabled){
        boolean selected=queueSelected==kind;
        String value=enabled?String.valueOf(count):"—";
        button.setText(label+"\n"+value);button.setContentDescription(label+": "+value+(selected?" (\u0111ang l\u1ecdc)":""));
        button.setSelected(selected);button.setEnabled(enabled);
        button.setBackgroundTintList(ColorStateList.valueOf(getColor(selected?R.color.gs_primary:R.color.gs_bg_primary)));
        button.setTextColor(getColor(selected?android.R.color.white:R.color.gs_primary));
        button.setStrokeWidth(selected?0:dp(1));
    }
    private void renderQueue(ProviderQueueRules.View v){
        boolean enabled=authorized&&!busy&&snapshotVerified&&sameAccount();
        queueButton(queueAccept,"X\u00e1c nh\u1eadn",v.accept,Kind.ACCEPT,enabled);
        queueButton(queueCheckIn,"Check-in",v.checkIn,Kind.CHECK_IN,enabled);
        queueButton(queueComplete,"Ho\u00e0n t\u1ea5t",v.complete,Kind.COMPLETE,enabled);
        if(busy)queueHint.setText("\u0110ang l\u1ea5y d\u1eef li\u1ec7u m\u00e1y ch\u1ee7\u2026");
        else if(!authorized)queueHint.setText("Ch\u1ec9 d\u00e0nh cho t\u00e0i kho\u1ea3n \u0111\u1ed1i t\u00e1c \u0111\u00e3 x\u00e1c minh.");
        else if(!snapshotVerified)queueHint.setText("Ch\u01b0a x\u00e1c minh l\u1ea1i \u0111\u01a1n. H\u00e3y t\u1ea3i l\u1ea1i tr\u01b0\u1edbc khi thao t\u00e1c.");
        else {
            String hint=v.matching+" / "+v.loaded+" \u0111\u01a1n \u0111\u00e3 t\u1ea3i";
            if(more)hint+=" \u2022 C\u00f2n \u0111\u01a1n ch\u01b0a t\u1ea3i";if(truncated)hint+=" \u2022 Danh s\u00e1ch b\u1ecb gi\u1edbi h\u1ea1n; ch\u1ecdn ng\u00e0y";
            if(v.conflicts>0)hint+=" • "+v.conflicts+" \u0111\u01a1n c\u00f3 tr\u1ea1ng th\u00e1i m\u00e2u thu\u1eabn; t\u1ea3i l\u1ea1i";
            queueHint.setText(hint);
        }
    }
    private void render(){
        if(adapter==null)return;
        String q=query.getText()==null?"":query.getText().toString();
        ProviderQueueRules.View view=ProviderQueueRules.analyze(orders,q,queueSelected,actionOnly);
        visible.clear();visible.addAll(view.rows);
        summary.setText(!authorized?"Khu v\u1ef1c nghi\u1ec7p v\u1ee5 \u0111\u1ed1i t\u00e1c":view.loaded+" \u0111\u01a1n \u0111\u00e3 t\u1ea3i"+(snapshotVerified?" \u2022 "+view.actionable()+" c\u1ea7n x\u1eed l\u00fd":" \u2022 Ch\u01b0a x\u00e1c minh l\u1ea1i"));
        date.setText(fromDate!=null&&fromDate.equals(toDate)&&!fromDate.equals(today())?displayDate(fromDate):"Chọn ngày");
        typeFilter.setText("tour".equals(kind)?"Tour":"service".equals(kind)?"Dịch vụ":"Dịch vụ / tour");
        actionFilter.setText(actionOnly?"✓ Cần xử lý":"Cần xử lý");
        renderQueue(view);
        adapter.notifyDataSetChanged();boolean no=visible.isEmpty();list.setVisibility(no?View.GONE:View.VISIBLE);empty.setVisibility(no?View.VISIBLE:View.GONE);
        empty.setText(busy?"Đang tải…":!authorized?"Xác minh quyền để xem đơn đặt của đối tác.":!snapshotVerified?"Ch\u01b0a x\u00e1c minh \u0111\u01b0\u1ee3c \u0111\u01a1n. H\u00e3y t\u1ea3i l\u1ea1i.":orders.isEmpty()?"Chưa có đơn trong khoảng thời gian này.":"Không có đơn phù hợp bộ lọc.");
        loadMore.setVisibility(more&&authorized?View.VISIBLE:View.GONE);loadMore.setEnabled(!busy&&more);
    }
    private ProviderModels.Order findOrder(String id){for(var o:orders)if(Objects.equals(id,o.id))return o;return null;}
    private void showOrder(ProviderModels.Order o){
        if(!authorized||busy||!sameAccount()||findOrder(o.id)==null)return;
        LinearLayout body=col();body.setPadding(dp(22),dp(14),dp(22),dp(10));
        body.addView(text(safe(o.serviceName),18,R.color.gs_text_primary,true));
        body.addView(text("Mã đơn: "+safe(o.id)+"\nNgày phục vụ: "+displayDate(o.bookingDate)+(o.checkOutDate==null?"":" → "+displayDate(o.checkOutDate))+"\nSố khách: "+(o.guests==null?"—":o.guests)+"\n"+statusLabel(o),15,R.color.gs_text_muted,false));
        if(o.bookingValue!=null)body.addView(text("Giá trị đơn: "+java.text.NumberFormat.getNumberInstance(new Locale("vi","VN")).format(o.bookingValue)+" đ",14,R.color.gs_text_primary,true));
        boolean writable=snapshotVerified&&ProviderQueueRules.classify(o)!=Kind.CONTRADICTORY&&(!AppConfig.STAGING||AppConfig.STAGING_ALLOW_WRITES);
        if(!snapshotVerified)body.addView(text("\u0110\u01a1n \u0111\u00e3 t\u1ea3i ch\u01b0a \u0111\u01b0\u1ee3c x\u00e1c minh l\u1ea1i. H\u00e3y t\u1ea3i l\u1ea1i tr\u01b0\u1edbc khi x\u1eed l\u00fd.",13,R.color.gs_text_muted,false));
        if(ProviderQueueRules.classify(o)==Kind.CONTRADICTORY)body.addView(text("M\u00e1y ch\u1ee7 tr\u1ea3 tr\u1ea1ng th\u00e1i m\u00e2u thu\u1eabn. Kh\u00f4ng th\u1ec3 x\u1eed l\u00fd; h\u00e3y t\u1ea3i l\u1ea1i.",13,R.color.gs_text_muted,false));
        if(AppConfig.STAGING&&!AppConfig.STAGING_ALLOW_WRITES)body.addView(text("Bản staging đang ở chế độ chỉ đọc.",13,R.color.gs_text_muted,false));
        if(writable&&ProviderQueueRules.allows(o,"accept")){MaterialButton b=button("Xác nhận đơn",true);b.setOnClickListener(v->{detailDialog.dismiss();confirm(o,"accept",null);});body.addView(b);}
        if(writable&&ProviderQueueRules.allows(o,"checkin")){MaterialButton b=button("Quét hoặc nhập E‑Voucher",true);b.setOnClickListener(v->{detailDialog.dismiss();showCheckin(o,null);});body.addView(b);}
        if(writable&&ProviderQueueRules.allows(o,"complete")){MaterialButton b=button("Hoàn thành phục vụ",true);b.setOnClickListener(v->{detailDialog.dismiss();confirm(o,"complete",null);});body.addView(b);}
        if(!ProviderQueueRules.actionable(o)&&ProviderQueueRules.classify(o)!=Kind.CONTRADICTORY)body.addView(text("Không có thao tác nào khả dụng ở trạng thái hiện tại.",13,R.color.gs_text_muted,false));
        detailDialog=new MaterialAlertDialogBuilder(this).setTitle("Chi tiết đơn đối tác").setView(body).setNegativeButton("Đóng",null).create();detailDialog.show();
    }
    private void showCheckin(ProviderModels.Order o,String initial){
        if(!authorized||!snapshotVerified||!sameAccount()||busy||!ProviderQueueRules.allows(findOrder(o.id),"checkin"))return;
        LinearLayout body=col();body.setPadding(dp(22),dp(4),dp(22),dp(6));body.addView(text("Chỉ sử dụng mã trên vé của khách cho đơn "+o.id+".",14,R.color.gs_text_muted,false));
        EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(InputType.TYPE_CLASS_TEXT);input.setHint("EV-…");if(initial!=null)input.setText(initial);body.addView(input);
        MaterialButton scan=button("Mở camera quét QR",false);body.addView(scan);
        var dialog=new MaterialAlertDialogBuilder(this).setTitle("Check-in E-Voucher").setView(body).setNegativeButton("Hủy",null).setPositiveButton("Tiếp tục",null).create();
        scan.setOnClickListener(v->{scanOrderId=o.id;dialog.dismiss();scanner.launch(new Intent(this,ProviderVoucherScannerActivity.class));});
        dialog.show();dialog.getButton(-1).setOnClickListener(v->{String code=ProviderVoucherCode.fromScan(input.getText().toString());if(code==null){input.setError("Mã E-Voucher không đúng định dạng");return;}dialog.dismiss();confirm(o,"checkin",code);});
    }
    private void showScannedWhenReady(){if(scanCode==null||scanOrderId==null||!authorized||!snapshotVerified||!sameAccount()||busy)return;ProviderModels.Order o=findOrder(scanOrderId);String code=scanCode;scanCode=null;scanOrderId=null;if(ProviderQueueRules.allows(o,"checkin"))showCheckin(o,code);else toast("Đơn đã thay đổi. Hãy tải lại trước khi check-in.");}
    private void confirm(ProviderModels.Order ref,String action,String code){
        ProviderModels.Order now=findOrder(ref.id);if(now==null||!authorized||!snapshotVerified||busy||!sameAccount())return;
        if(!ProviderQueueRules.allows(now,action)){toast("Trạng thái đơn đã thay đổi.");return;}
        String label="accept".equals(action)?"Xác nhận đơn":"checkin".equals(action)?"Xác nhận khách đã đến":"Xác nhận hoàn thành";
        String desc="Mã đơn: "+now.id+"\nDịch vụ: "+safe(now.serviceName)+"\n\n"+("accept".equals(action)?"Chỉ xác nhận khi dịch vụ có thể phục vụ; máy chủ sẽ kiểm tra thanh toán.":"Máy chủ kiểm tra điều kiện và có thể thực hiện đối soát tiền cọc. Chỉ xác nhận khi sự kiện thực tế đã xảy ra.");
        new MaterialAlertDialogBuilder(this).setTitle(label).setMessage(desc).setNegativeButton("Hủy",null).setPositiveButton("Xác nhận",(d,w)->mutate(now,action,code)).show();
    }
    private void mutate(ProviderModels.Order o,String action,String code){
        if(!authorized||!snapshotVerified||busy||!sameAccount()||(AppConfig.STAGING&&!AppConfig.STAGING_ALLOW_WRITES)||!ProviderQueueRules.allows(findOrder(o.id),action))return;
        int v=++version;snapshotVerified=false;setBusy(true);render();status.setText("Đang gửi yêu cầu…");
        Call<ProviderModels.ActionResponse> call="accept".equals(action)?ApiClient.get(this).providerAccept(o.id):"complete".equals(action)?ApiClient.get(this).providerComplete(o.id):ApiClient.get(this).providerCheckIn(o.id,new ProviderModels.CheckInRequest(code));
        inFlight=call;call.enqueue(new Callback<>(){public void onResponse(Call<ProviderModels.ActionResponse> c,Response<ProviderModels.ActionResponse> r){
            if(!current(v))return;setBusy(false);if(r.code()==401||r.code()==403){lock("Không còn quyền thực hiện thao tác.");return;}
            if(r.isSuccessful()&&r.body()!=null&&r.body().success){toast("Máy chủ đã xác nhận thao tác.");}
            else toast(r.code()==409?"Đơn không còn đủ điều kiện. Kiểm tra trạng thái mới.":r.code()==404?"Không tìm thấy đơn hoặc máy chủ chưa hỗ trợ.":"Chưa xác nhận được thao tác.");
            loadOrders(true);
        }public void onFailure(Call<ProviderModels.ActionResponse> c,Throwable t){if(!current(v))return;setBusy(false);toast("Chưa rõ kết quả. Đang tải lại trạng thái, không tự gửi lại.");loadOrders(true);}});
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private final class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.Holder>{
        class Holder extends RecyclerView.ViewHolder{final TextView title,sub,badge;Holder(LinearLayout card,TextView title,TextView sub,TextView badge){super(card);this.title=title;this.sub=sub;this.badge=badge;}}
        public int getItemCount(){return visible.size();}
        @Override public Holder onCreateViewHolder(ViewGroup parent,int type){
            LinearLayout card=col();card.setPadding(dp(15),dp(11),dp(15),dp(10));card.setBackground(paper());card.setFocusable(true);card.setClickable(true);
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(-1,-2);lp.setMargins(0,0,0,dp(8));card.setLayoutParams(lp);
            TextView title=text("",17,R.color.gs_text_primary,true),sub=text("",13,R.color.gs_text_muted,false),badge=text("",13,R.color.gs_primary,true);
            card.addView(title);card.addView(sub);card.addView(badge);return new Holder(card,title,sub,badge);
        }
        @Override public void onBindViewHolder(Holder h,int index){ProviderModels.Order o=visible.get(index);h.title.setText(safe(o.serviceName));h.sub.setText(safe(o.id)+"  •  "+displayDate(o.bookingDate)+"  •  "+(o.guests==null?"?":o.guests)+" khách");h.badge.setText(statusLabel(o));h.itemView.setOnClickListener(v->{if(!busy)showOrder(o);});}
    }
}
