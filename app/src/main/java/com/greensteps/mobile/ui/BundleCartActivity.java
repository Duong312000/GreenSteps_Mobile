package com.greensteps.mobile.ui;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Typeface;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.*;
import com.greensteps.mobile.data.network.*;
import com.greensteps.mobile.util.*;
import java.util.*;
import retrofit2.*;

public final class BundleCartActivity extends AppCompatActivity {
    private SessionManager session;private boolean forceGuest;private String owner;private BundleCartStore store;private LinearLayout body;private TextView status;private boolean busy;
    private LinearLayout footer;private TextView footerNote;private CinematicButton footerAction;
    private EnvironmentVisuals.Profile palette(){return EnvironmentVisuals.profile(EnvironmentVisuals.last(this));}
    private boolean dark(){return (getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;}
    private int accent(){return dark()?palette().accent():palette().ink();}
    private int paperColor(){return dark()?EnvironmentVisuals.world(palette()).darkPaper():EnvironmentVisuals.world(palette()).paper();}
    private TextView muted(String text){var v=label(text,13,false);v.setTextColor(getColor(R.color.gs_text_secondary));v.setLineSpacing(dp(2),1f);return v;}
    private LinearLayout paper(LinearLayout parent){
        var card=new com.google.android.material.card.MaterialCardView(this);
        card.setCardBackgroundColor(paperColor());card.setRadius(dp(14));card.setStrokeWidth(0);card.setCardElevation(dp(1));card.setUseCompatPadding(false);
        var box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(15),dp(12),dp(15),dp(12));card.addView(box,new android.widget.FrameLayout.LayoutParams(-1,-2));
        var lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(12);parent.addView(card,lp);return box;
    }
    private void divider(LinearLayout box){var line=new android.view.View(this);line.setBackgroundColor(getColor(R.color.gs_border_hairline));var lp=new LinearLayout.LayoutParams(-1,dp(1));lp.topMargin=dp(8);lp.bottomMargin=dp(8);box.addView(line,lp);}
    private void heading(String title,String secondary){var v=label(title,19,true);v.setTextColor(accent());body.addView(v);if(secondary!=null)body.addView(muted(secondary));}
    private String lineType(BundlePilotApi.Line l){return switch(l.kind()){case "tour"->"TOUR";case "trip"->"CHUYẾN XE";case "rental"->"THUÊ XE";default->l.roomId()!=null?"LƯU TRÚ":"THAM QUAN";};}
    private String lineWhen(BundlePilotApi.Line l){
        if(l.rentalStart()!=null)return RidePlan.display(l.rentalStart())+" → "+RidePlan.display(l.rentalEnd());
        if(l.bookingDate()!=null)return l.bookingDate()+(l.checkOutDate()!=null?" → "+l.checkOutDate():"");
        return "Đã chọn điểm đón và trả";
    }
    private EditText field(LinearLayout box,String hint,int inputType){
        var inputLayout=new com.google.android.material.textfield.TextInputLayout(this);inputLayout.setBoxBackgroundMode(com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE);inputLayout.setHint(hint);inputLayout.setBoxStrokeColor(accent());inputLayout.setBoxCornerRadii(dp(10),dp(10),dp(10),dp(10));
        var edit=new com.google.android.material.textfield.TextInputEditText(inputLayout.getContext());edit.setInputType(inputType);edit.setSingleLine(true);edit.setMinHeight(dp(52));inputLayout.addView(edit,new LinearLayout.LayoutParams(-1,-2));var lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);box.addView(inputLayout,lp);return edit;
    }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private boolean alive(){return !isFinishing()&&!isDestroyed()&&(forceGuest||Objects.equals(owner,BundleCartStore.scope(session)));}
    private String auth(){return owner==null?null:"Bearer "+session.getToken();}
    private TextView label(String text,int size,boolean bold){var v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(getColor(R.color.gs_text_primary));if(bold)v.setTypeface(v.getTypeface(),Typeface.BOLD);v.setPadding(0,dp(6),0,dp(6));return v;}
    private void button(LinearLayout box,String text,Runnable action,boolean enabled){var v=new MaterialButton(this);v.setText(text);v.setAllCaps(false);v.setTextSize(14);v.setMinHeight(dp(48));v.setCornerRadius(dp(10));v.setStrokeWidth(0);v.setBackgroundTintList(android.content.res.ColorStateList.valueOf(dark()?EnvironmentVisuals.world(palette()).darkOutline():palette().soft()));v.setTextColor(accent());v.setEnabled(enabled);v.setOnClickListener(x->action.run());var lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);box.addView(v,lp);}
    private String money(long n){return FormatUtils.formatVnd(n);}
    private void message(String s){if(alive()){status.setText(s);Toast.makeText(this,s,Toast.LENGTH_LONG).show();}}
    @Override protected void onCreate(Bundle state){super.onCreate(state);session=new SessionManager(this);forceGuest=getIntent().getBooleanExtra("guest_mode",false);owner=forceGuest?null:BundleCartStore.scope(session);store=new BundleCartStore(this,owner);
      var root=new LinearLayout(this);root.setId(R.id.bundleWorldRoot);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(getColor(R.color.gs_bg_canvas));
      var top=new LinearLayout(this);top.setGravity(android.view.Gravity.CENTER_VERTICAL);var back=new ImageButton(this);back.setImageResource(R.drawable.ic_arrow_back);back.setBackgroundColor(android.graphics.Color.TRANSPARENT);back.setContentDescription("Quay lại");back.setOnClickListener(v->finish());top.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));top.addView(label("Đặt gộp lịch trình",21,true),new LinearLayout.LayoutParams(0,-2,1));root.addView(top);
      status=label("Chỉ giữ chỗ sau khi bạn xác nhận báo giá.",14,false);status.setPadding(dp(16),dp(4),dp(16),dp(4));root.addView(status);
      var scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(8),dp(16),dp(16));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
      footer=new LinearLayout(this);footer.setOrientation(LinearLayout.VERTICAL);footer.setPadding(dp(16),dp(8),dp(16),dp(10));footer.setBackgroundColor(paperColor());footer.setElevation(dp(3));
      footerNote=muted("");footer.addView(footerNote);
      footerAction=new CinematicButton(this,null);footerAction.setId(R.id.bundlePrimaryAction);footerAction.setAllCaps(false);footerAction.setMinHeight(dp(50));footerAction.setTextColor(getColor(R.color.gs_on_primary));footerAction.setCornerRadius(dp(10));footerAction.setStrokeWidth(0);footerAction.setBackgroundTintList(getColorStateList(R.color.gs_button_fill));footer.addView(footerAction,new LinearLayout.LayoutParams(-1,-2));root.addView(footer);
      setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);render();
      String id=getIntent().getStringExtra("bundleId");boolean opened=false;if(id!=null){var s=store.load();if(s!=null)for(var o:s.orders)if(id.equals(o.bookingId)){open(o);opened=true;break;}}if(owner!=null&&!opened)refreshList();
    }
    @Override protected void onResume(){super.onResume();if(session!=null&&!alive()){finish();return;}if(body!=null)render();}
    private void render(){
        if(!alive())return;body.removeAllViews();var s=store.load();
        if(s==null){var panel=paper(body);panel.addView(label("Không thể đọc dữ liệu đã lưu",17,true));panel.addView(muted("Không tạo đơn mới khi chưa xác minh yêu cầu cũ."));footerAction.setEnabled(false);footerNote.setText("Chưa xác minh");return;}
        boolean pending=store.pending().exists();
        var hero=paper(body);var eyebrow=label("GREENSTEPS  /  HÀNH TRÌNH CỦA BẠN",11,true);eyebrow.setTextColor(accent());hero.addView(eyebrow);
        hero.addView(label("Một lần đặt cọc, nhiều dịch vụ",22,true));hero.addView(muted("Chọn phòng, điểm tham quan, tour và phương tiện. Mỗi nhà cung cấp xác nhận và phục vụ riêng."));
        heading("Dịch vụ đã chọn",s.entries.size()+" / 12 dịch vụ");
        var selected=paper(body);
        if(s.entries.isEmpty()){selected.addView(label("Giỏ dịch vụ đang trống",17,true));selected.addView(muted("Chọn thêm từ trang chi tiết. Các dịch vụ chưa xác minh giá hoặc số chỗ không được tự động tính cọc."));button(selected,"Quay lại chọn dịch vụ",this::finish,!busy);}
        else for(int i=0;i<s.entries.size();i++){
            if(i>0)divider(selected);var e=s.entries.get(i);var l=e.line();
            var row=new LinearLayout(this);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            var info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);
            var kind=label(lineType(l),11,true);kind.setTextColor(accent());info.addView(kind);info.addView(label(e.title(),16,true));
            info.addView(muted(lineWhen(l)+" • "+(l.guests()==null?"1 xe":l.guests()+" khách")+(l.roomCount()!=null?" • "+l.roomCount()+" phòng":"")));
            row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            final int index=i;var remove=new MaterialButton(this);remove.setText("Bỏ");remove.setAllCaps(false);remove.setTextSize(13);remove.setMinWidth(dp(58));remove.setMinimumHeight(dp(48));remove.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.gs_surface_subtle)));remove.setTextColor(getColor(R.color.gs_text_secondary));remove.setEnabled(!busy&&!pending);remove.setContentDescription("Bỏ "+e.title());remove.setOnClickListener(v->{if(store.remove(index))render();});
            row.addView(remove,new LinearLayout.LayoutParams(dp(72),-2));selected.addView(row);
        }
        heading("Đơn đặt gộp","Mỗi đơn giữ riêng trạng thái của từng dịch vụ");
        var receipts=paper(body);
        if(s.orders.isEmpty())receipts.addView(muted("Chưa có đơn đặt gộp đã lưu."));
        for(int i=0;i<s.orders.size();i++){var o=s.orders.get(i);if(i>0)divider(receipts);String code=o.bookingId==null?"":o.bookingId.substring(Math.max(0,o.bookingId.length()-8)).toUpperCase(Locale.ROOT);
            var row=new LinearLayout(this);row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(60));var info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);info.addView(label("Đơn #"+code,16,true));info.addView(muted(state(o.status,o.paymentStatus)));row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            var amount=label(o.pricing==null?"Xem đơn":money(o.pricing.amountDueNow),15,true);amount.setTextColor(accent());row.addView(amount);row.setEnabled(!busy);row.setContentDescription("Xem đơn "+code);row.setOnClickListener(v->open(o));receipts.addView(row);
        }
        if(owner!=null)button(receipts,"Cập nhật đơn từ tài khoản",this::refreshList,!busy);
        footerNote.setText(pending?"Có yêu cầu chưa xác nhận. Kiểm tra đúng yêu cầu cũ.":s.entries.size()<2?"Thêm ít nhất 2 dịch vụ để thanh toán gộp.":"Giá sẽ được máy chủ xác nhận trước khi giữ chỗ.");
        footerAction.setText(pending?"Kiểm tra yêu cầu":"Xem báo giá và tiền cọc");footerAction.setEnabled(!busy&&(pending||s.entries.size()>=2));
        footerAction.setOnClickListener(v->{if(pending)submit(store.pending().load());else quote(s);});
    }

    private String state(String s,String p){return switch(Objects.toString(s,"")){case "pending"->"Chờ thanh toán";case "deposit"->"Đã thu cọc, kiểm tra từng dịch vụ";case "rejected"->"Đã hủy";case "refunded"->"Đã hoàn cọc";case "expired"->"Hết hạn giữ chỗ";case "completed"->"Đã hoàn thành";default->Objects.toString(p,"Chưa xác nhận");};}
    private String fail(Response<?> r){try{if(r.errorBody()!=null){var j=new com.google.gson.JsonParser().parse(r.errorBody().string()).getAsJsonObject();if(j.has("message"))return j.get("message").getAsString();}}catch(Exception ignored){}return "Chưa nhận được kết quả. Kiểm tra lại khi có mạng.";}
    private void quote(BundleCartStore.State s){if(busy||!alive())return;busy=true;render();
      BundlePilotApi.get().quote(auth(),new BundlePilotApi.QuoteRequest(s.entries.stream().map(BundleCartStore.Entry::line).collect(java.util.stream.Collectors.toList()),List.of())).enqueue(new Callback<>(){
        public void onResponse(Call<BundlePilotApi.Quote> c,Response<BundlePilotApi.Quote> r){busy=false;if(!alive())return;render();var q=r.body();if(!r.isSuccessful()||q==null||!q.success||!q.checkoutEnabled||q.pricing==null||q.quoteToken==null){message(fail(r));return;}form(q);}
        public void onFailure(Call<BundlePilotApi.Quote> c,Throwable t){busy=false;if(alive()){render();message("Không xác minh được giá và chỗ trống.");}}
      });
    }
    private String pricing(BundlePilotApi.Pricing p){return p==null?"":"Tổng: "+money(p.total)+"\nCọc hôm nay: "+money(p.amountDueNow)+"\nCòn lại: "+money(p.remaining);}
    private void form(BundlePilotApi.Quote q){
      var scroll=new ScrollView(this);var box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(20),0,dp(20),0);scroll.addView(box);
      box.addView(label(pricing(q.pricing),17,true));if(q.pricing.partnerLines!=null)for(var l:q.pricing.partnerLines)box.addView(label(l.name+"\nTổng "+money(l.total)+" • Cọc "+money(l.deposit)+(l.securityDepositAtPickup>0?"\nCọc đảm bảo trực tiếp khi nhận xe: "+money(l.securityDepositAtPickup):""),14,false));
      box.addView(label("Không thu chi phí tự túc hoặc ăn uống tại quán. Mỗi dịch vụ có điều kiện hủy riêng.",13,false));
      EditText name=field(box,"Họ tên",1),email=field(box,"Email nhận đơn",33),phone=field(box,"Số điện thoại",3);
      if(owner!=null){name.setText(session.getUserName());email.setText(session.getUserEmail());}
      var d=new MaterialAlertDialogBuilder(this).setTitle("Xác nhận một lần thanh toán cọc").setView(scroll).setNegativeButton("Sửa",null).setPositiveButton("Giữ tất cả và thanh toán",null).create();d.show();d.getButton(-1).setOnClickListener(v->{var contact=new GuestContact(name.getText().toString(),email.getText().toString(),phone.getText().toString());if(!contact.valid()){message("Kiểm tra họ tên, email, số điện thoại.");return;}
        var p=new GuestItineraryModels.Pending(q.quoteToken,"","Đặt gộp dịch vụ",1,contact);if(!store.pending().save(p)){message("Chưa lưu được yêu cầu, chưa gửi đơn.");return;}d.dismiss();submit(p);});
    }
    private void submit(GuestItineraryModels.Pending p){if(busy||!alive())return;if(p==null||!p.retryable()){message("Chưa đọc được yêu cầu cũ. Không đặt mới để tránh trùng.");return;}busy=true;render();
      BundlePilotApi.get().checkout(auth(),p.checkout()).enqueue(new Callback<>(){
        public void onResponse(Call<BundlePilotApi.Order> c,Response<BundlePilotApi.Order> r){busy=false;if(!alive())return;var o=r.body();if(r.isSuccessful()&&o!=null&&o.success&&o.bookingId!=null&&(owner!=null||o.guestManagementCapability!=null&&o.sepayPaymentCapability!=null)){
          if(!store.saveOrder(o,true)){render();message("Đơn đã được gửi, chưa lưu được mã. Kiểm tra đúng yêu cầu.");return;}store.pending().clear();render();if("pending".equals(o.status))pay(o);else open(o);return;}
          String code=null,msg=null;try{if(r.errorBody()!=null){var j=com.google.gson.JsonParser.parseString(r.errorBody().string()).getAsJsonObject();if(j.has("code"))code=j.get("code").getAsString();if(j.has("message"))msg=j.get("message").getAsString();}}catch(Exception ignored){}
          if("QUOTE_REFRESH_REQUIRED".equals(code)||r.code()==400||"GUEST_CHECKOUT_DISABLED".equals(code))store.pending().clear();
          render();message(msg==null?"Chưa rõ trạng thái. Kiểm tra lại đúng yêu cầu.":msg);
        }
        public void onFailure(Call<BundlePilotApi.Order> c,Throwable t){busy=false;if(alive()){render();message("Chưa rõ kết quả. Kiểm tra lại đúng yêu cầu, không đặt mới.");}}
      });
    }
    private void pay(BundlePilotApi.Order o){startActivity(new Intent(this,SepayPaymentActivity.class).putExtra("bookingId",o.bookingId).putExtra("capability",o.sepayPaymentCapability).putExtra("guest_checkout",owner==null));}
    private void refreshList(){if(busy||!alive()||owner==null)return;busy=true;render();BundlePilotApi.get().list(auth()).enqueue(new Callback<>(){
      public void onResponse(Call<BundlePilotApi.Orders> c,Response<BundlePilotApi.Orders> r){busy=false;if(!alive())return;if(r.isSuccessful()&&r.body()!=null&&r.body().orders!=null)for(var o:r.body().orders)store.saveOrder(o,false);else message(fail(r));render();}
      public void onFailure(Call<BundlePilotApi.Orders> c,Throwable t){busy=false;if(alive())render();}
    });}
    private void open(BundlePilotApi.Order cached){if(busy||!alive())return;busy=true;render();
      BundlePilotApi.get().detail(auth(),cached.guestManagementCapability,cached.bookingId).enqueue(new Callback<>(){
        public void onResponse(Call<BundlePilotApi.Order> c,Response<BundlePilotApi.Order> r){busy=false;if(!alive())return;var o=r.body();if(!r.isSuccessful()||o==null||!o.success){render();message("Đơn đã lưu; chưa kiểm tra được trạng thái mới.");return;}o.guestManagementCapability=cached.guestManagementCapability;o.sepayPaymentCapability=cached.sepayPaymentCapability;store.saveOrder(o,false);render();show(o);}
        public void onFailure(Call<BundlePilotApi.Order> c,Throwable t){busy=false;if(alive()){render();message("Đơn đã lưu; cần kết nối để quản lý.");}}
      });
    }
    private void show(BundlePilotApi.Order o){var scroll=new ScrollView(this);var box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(20),0,dp(20),0);scroll.addView(box);
      box.addView(label(o.bookingId+"\n"+state(o.status,o.paymentStatus)+"\n"+pricing(o.pricing)+"\nĐã hoàn: "+money(o.refunded)+" • Cọc còn ghi nhận: "+money(o.remainingCaptured),16,true));
      final androidx.appcompat.app.AlertDialog[] ref=new androidx.appcompat.app.AlertDialog[1];
      if(o.lines!=null)for(var l:o.lines){box.addView(label(l.name+"\n"+state(l.status,l.paymentStatus)+" • "+money(l.amount),15,true));
        if(!"pending".equals(o.status)&&!"expired".equals(o.status))button(box,"Quản lý dịch vụ",()->{ref[0].dismiss();openLine(o,l);},owner!=null||l.managementCapability!=null);}
      var builder=new MaterialAlertDialogBuilder(this).setTitle("Chi tiết đặt gộp").setView(scroll).setNegativeButton("Đóng",null);
      if("pending".equals(o.status)){builder.setPositiveButton("Thanh toán cọc",(d,w)->pay(o));builder.setNeutralButton("Hủy cả đơn",(d,w)->new MaterialAlertDialogBuilder(this).setTitle("Hủy toàn bộ giữ chỗ?").setMessage("Chỉ hủy khi chưa thu tiền và không còn liên kết thanh toán cần đối soát.").setNegativeButton("Giữ đơn",null).setPositiveButton("Hủy",(x,y)->cancel(o)).show());}
      ref[0]=builder.create();ref[0].show();
    }
    private void openLine(BundlePilotApi.Order o,BundlePilotApi.Allocation l){
      if("trip".equals(l.kind)||"rental".equals(l.kind)){var x=new TransportPilotApi.Order();x.id=l.id;x.managementCapability=l.managementCapability;x.bundleParentId=o.bookingId;new TransportPilotUi(this,forceGuest).open(x,null);return;}
      if(owner==null)new GuestReceiptStore(this).remember(l.id,null,l.name,l.start,(double)l.amount,l.status,l.managementCapability);
      startActivity(new Intent(this,GuestOrderManagementActivity.class).putExtra("bookingId",l.id).putExtra("managementCapability",l.managementCapability).putExtra("account_order",owner!=null));
    }
    private void cancel(BundlePilotApi.Order o){if(busy)return;busy=true;render();BundlePilotApi.get().cancel(auth(),o.guestManagementCapability,o.bookingId,Map.of()).enqueue(new Callback<>(){
      public void onResponse(Call<BundlePilotApi.Order> c,Response<BundlePilotApi.Order> r){busy=false;if(!alive())return;if(r.isSuccessful()&&r.body()!=null&&r.body().success){store.saveOrder(r.body(),false);message("Đã hủy giữ chỗ.");}else message(fail(r));render();}
      public void onFailure(Call<BundlePilotApi.Order> c,Throwable t){busy=false;if(alive()){render();message("Chưa rõ kết quả hủy. Kiểm tra lại đơn.");}}
    });}
}
