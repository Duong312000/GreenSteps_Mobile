package com.greensteps.mobile.ui;

import android.app.Activity;
import android.content.Intent;
import android.widget.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.*;
import com.greensteps.mobile.data.network.TransportPilotApi;
import com.greensteps.mobile.data.network.BundlePilotApi;
import com.greensteps.mobile.util.FormatUtils;
import retrofit2.*;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Dedicated verified transport flow. Never falls back to demo payment. */
final class TransportPilotUi {
    private final Activity a;
    private final SessionManager session;
    private final String owner;private final boolean forceGuest;
    private final TransportPilotStore store;
    private boolean busy;
    TransportPilotUi(Activity activity){this(activity,false);}
    TransportPilotUi(Activity activity,boolean guestMode){
        a=activity;session=new SessionManager(a);forceGuest=guestMode;owner=guestMode?null:session.isLoggedIn()?session.getUserId():null;store=new TransportPilotStore(a,owner);
    }
    private String auth(){return owner==null?null:"Bearer "+session.getToken();}
    private boolean alive(){return !a.isFinishing()&&!a.isDestroyed()&&(forceGuest||Objects.equals(owner,session.isLoggedIn()?session.getUserId():null));}
    private void message(String msg){if(alive())Toast.makeText(a,msg,Toast.LENGTH_LONG).show();}
    private String error(Response<?> r){try{if(r.errorBody()!=null){var x=new com.google.gson.Gson().fromJson(r.errorBody().string(),TransportPilotApi.Result.class);if(x!=null&&x.message!=null)return x.message;}}catch(Exception ignored){}return "Chưa xác nhận được dữ liệu. Vui lòng thử lại.";}
    private String cash(long n){return FormatUtils.formatVnd(n);}
    private String costs(TransportPilotApi.Pricing p){return p==null?"": "Tổng tiền: "+cash(p.total)+"\nCọc hôm nay: "+cash(p.amountDueNow)+"\nCòn lại: "+cash(p.remaining)+(p.securityDepositAtPickup>0?"\nCọc đảm bảo trả trực tiếp khi nhận xe: "+cash(p.securityDepositAtPickup):"");}
    private String place(com.google.gson.JsonElement v){if(v==null||v.isJsonNull())return "";if(v.isJsonPrimitive())return v.getAsString();if(v.isJsonObject()){var x=v.getAsJsonObject();return x.has("name")?x.get("name").getAsString()+(x.has("address")&&!x.get("address").getAsString().isBlank()?" • "+x.get("address").getAsString():""):"";}return "";}
    private String route(com.google.gson.JsonElement p,com.google.gson.JsonElement d){String from=place(p),to=place(d);return from.isBlank()?"":"\nĐón/nhận: "+from+(to.isBlank()||to.equals(from)?"":"\nTrả: "+to);}
    private String cancellation(int hours,String start){return start==null?"":"\nHủy trước "+hours+" giờ so với "+RidePlan.display(start)+". Cọc đã thu cần đối soát.";}
    private GuestItineraryPendingStore pending(String offer){return new GuestItineraryPendingStore(a,"transport:"+(owner==null?"guest":owner)+":"+offer);}
    void quote(FullApiModels.TransportBookingRequest r,String title){
        if(busy||!alive())return;
        var request=TransportPilotApi.QuoteRequest.from(r);
        var saved=pending(request.targetId());
        if(saved.exists()){
            var prior=saved.load();
            if(prior==null||!prior.retryable()){message("Yêu cầu cũ chưa đọc được. Kiểm tra đơn trước khi đặt mới.");return;}
            new MaterialAlertDialogBuilder(a).setTitle("Kiểm tra yêu cầu trước").setMessage("Tiếp tục đúng yêu cầu đang lưu để không giữ chỗ trùng.").setNegativeButton("Quay lại",null).setPositiveButton("Kiểm tra",(d,w)->submit(saved,prior)).show();return;
        }
        busy=true;
        TransportPilotApi.get().quote(auth(),request).enqueue(new Callback<>(){
            public void onResponse(Call<TransportPilotApi.Result<TransportPilotApi.Quote>> c,Response<TransportPilotApi.Result<TransportPilotApi.Quote>> r){
                busy=false;if(!alive())return;
                var value=r.body()==null?null:r.body().data;
                if(!r.isSuccessful()||value==null||!value.checkoutEnabled||value.quoteToken==null||value.pricing==null){message(error(r));return;}
                form(value,saved,title,request);
            }
            public void onFailure(Call<TransportPilotApi.Result<TransportPilotApi.Quote>> c,Throwable t){busy=false;message("Không kết nối được để xác nhận giá và chỗ.");}
        });
    }
    void quoteChange(FullApiModels.TransportBookingRequest r,String id,String key){
        if(busy||!alive())return;busy=true;
        TransportPilotApi.get().quoteChange(auth(),key,id,TransportPilotApi.QuoteRequest.from(r)).enqueue(new Callback<>(){
            public void onResponse(Call<TransportPilotApi.Result<TransportPilotApi.Quote>> c,Response<TransportPilotApi.Result<TransportPilotApi.Quote>> r){busy=false;if(!alive())return;var q=r.body()==null?null:r.body().data;if(!r.isSuccessful()||q==null||q.quoteToken==null){message(error(r));return;}new MaterialAlertDialogBuilder(a).setTitle("Xác nhận đổi lịch cùng giá").setMessage(q.name+"\n"+RidePlan.display(q.start)+" → "+RidePlan.display(q.end)+route(q.pickup,q.dropoff)+"\n"+costs(q.pricing)+"\nCọc cũ được giữ nguyên. Nhà xe sẽ xác nhận lại và cấp vé mới.").setNegativeButton("Giữ lịch cũ",null).setPositiveButton("Đổi lịch",(d,w)->applyChange(id,key,q.quoteToken)).show();}
            public void onFailure(Call<TransportPilotApi.Result<TransportPilotApi.Quote>> c,Throwable t){busy=false;message("Chưa kiểm tra được lịch mới.");}
        });
    }
    private void applyChange(String id,String key,String token){
        if(busy||!alive())return;busy=true;
        TransportPilotApi.get().changeDate(auth(),key,id,Map.of("quoteToken",token)).enqueue(new Callback<>(){
            public void onResponse(Call<TransportPilotApi.Result<TransportPilotApi.Order>> c,Response<TransportPilotApi.Result<TransportPilotApi.Order>> r){busy=false;if(!alive())return;var o=r.body()==null?null:r.body().data;if(!r.isSuccessful()||o==null){message(error(r));return;}o.managementCapability=key;store.remember(o);message("Đã đổi lịch cùng giá. Chờ nhà xe xác nhận.");a.startActivity(new Intent(a,TransportActivity.class).putExtra("orders",true).putExtra("guest_mode",forceGuest).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));a.finish();}
            public void onFailure(Call<TransportPilotApi.Result<TransportPilotApi.Order>> c,Throwable t){busy=false;message("Chưa rõ kết quả; kiểm tra lại đơn đang sở hữu.");}
        });
    }
    private void form(TransportPilotApi.Quote q,GuestItineraryPendingStore saved,String title,TransportPilotApi.QuoteRequest request){
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);int pad=(int)(20*a.getResources().getDisplayMetrics().density);box.setPadding(pad,0,pad,0);
        TextView sums=new TextView(a);sums.setText(q.name+"\n"+RidePlan.display(q.start)+" → "+RidePlan.display(q.end)+route(q.pickup,q.dropoff)+"\n"+costs(q.pricing)+cancellation(q.cancellationHours,q.cancellationStart));box.addView(sums);
        EditText name=new EditText(a),email=new EditText(a),phone=new EditText(a);
        name.setHint("Họ và tên");email.setHint("Email xác nhận");email.setInputType(33);phone.setHint("Số điện thoại");phone.setInputType(3);
        if(owner!=null){name.setText(session.getUserName());email.setText(session.getUserEmail());}
        box.addView(name);box.addView(email);box.addView(phone);
        var dialog=new MaterialAlertDialogBuilder(a).setTitle("Xác nhận đặt xe").setView(box).setNegativeButton("Sửa",null).setNeutralButton("Thêm vào đặt gộp",(d,w)->{var cart=new BundleCartStore(a,owner);if(cart.add(new BundleCartStore.Entry(BundlePilotApi.Line.transport(request),title)))a.startActivity(new Intent(a,BundleCartActivity.class));else message("Giỏ đang chờ kiểm tra hoặc đã đủ dịch vụ.");}).setPositiveButton("Giữ chỗ và thanh toán",null).create();
        dialog.show();dialog.getButton(-1).setOnClickListener(v->{
            var contact=new GuestContact(name.getText().toString(),email.getText().toString(),phone.getText().toString());
            if(!contact.validName()){name.setError("Nhập họ tên");return;}if(!contact.validEmail()){email.setError("Email không hợp lệ");return;}if(!contact.validPhone()){phone.setError("Số điện thoại không hợp lệ");return;}
            var attempt=new GuestItineraryModels.Pending(q.quoteToken,q.start,title,1,contact);
            if(!saved.save(attempt)){message("Chưa lưu được yêu cầu; chưa gửi đặt chỗ.");return;}
            dialog.dismiss();submit(saved,attempt);
        });
    }
    private void submit(GuestItineraryPendingStore saved,GuestItineraryModels.Pending attempt){
        if(busy||!alive())return;busy=true;
        TransportPilotApi.get().checkout(auth(),attempt.checkout()).enqueue(new Callback<>(){
            public void onResponse(Call<TransportPilotApi.Result<TransportPilotApi.Order>> c,Response<TransportPilotApi.Result<TransportPilotApi.Order>> r){
                busy=false;if(!alive())return;var o=r.body()==null?null:r.body().data;
                if(!r.isSuccessful()||o==null||o.id==null||(owner==null&&(o.managementCapability==null||o.sepayPaymentCapability==null))){
                    String code=null;try{if(r.errorBody()!=null) {var failure=new com.google.gson.Gson().fromJson(r.errorBody().string(),TransportPilotApi.Result.class);if(failure!=null){code=failure.code;if("QUOTE_REFRESH_REQUIRED".equals(code)){saved.clear();message("Báo giá hoặc chỗ đã thay đổi. Vui lòng lấy báo giá mới.");return;}if(r.code()==400){saved.clear();message("Xin kiểm tra thông tin liên hệ trước khi đặt lại.");return;}message(Objects.toString(failure.message,"Chưa xác nhận được đơn.")+" Hãy kiểm tra lại đúng yêu cầu.");return;}}}catch(Exception ignored){}
                    message(error(r)+" Hãy kiểm tra lại đúng yêu cầu.");return;
                }
                if(!store.remember(o)){message("Chưa lưu được mã đơn. Hãy kiểm tra lại yêu cầu cũ.");return;}
                saved.clear();if("pending".equals(o.status))pay(o);else show(o,null);
            }
            public void onFailure(Call<TransportPilotApi.Result<TransportPilotApi.Order>> c,Throwable t){busy=false;message("Chưa rõ kết quả. Mở lại dịch vụ và kiểm tra đúng yêu cầu, không đặt trùng.");}
        });
    }
    private void pay(TransportPilotApi.Order o){
        if(!alive())return;
        a.startActivity(new Intent(a,SepayPaymentActivity.class).putExtra("bookingId",o.id).putExtra("capability",o.sepayPaymentCapability).putExtra("guest_checkout",owner==null));
    }
    interface OrdersResult {void done(List<TransportPilotApi.Order> rows,boolean fresh);}
    void orders(OrdersResult cb){
        if(owner==null){cb.done(store.list(),false);return;}
        TransportPilotApi.get().orders(auth()).enqueue(new Callback<>(){
            public void onResponse(Call<TransportPilotApi.Result<List<TransportPilotApi.Order>>> c,Response<TransportPilotApi.Result<List<TransportPilotApi.Order>>> r){if(!alive())return;var rows=r.body()==null?null:r.body().data;if(!r.isSuccessful()||rows==null){cb.done(store.list(),false);return;}for(var o:rows)store.remember(o);cb.done(rows,true);}
            public void onFailure(Call<TransportPilotApi.Result<List<TransportPilotApi.Order>>> c,Throwable t){if(alive())cb.done(store.list(),false);}
        });
    }
    void open(TransportPilotApi.Order cached,Runnable changed){
        if(busy||!alive())return;busy=true;
        TransportPilotApi.get().detail(auth(),cached.managementCapability,cached.id).enqueue(new Callback<>(){
            public void onResponse(Call<TransportPilotApi.Result<TransportPilotApi.Order>> c,Response<TransportPilotApi.Result<TransportPilotApi.Order>> r){busy=false;if(!alive())return;var o=r.body()==null?null:r.body().data;if(!r.isSuccessful()||o==null){showCached(cached);return;}o.managementCapability=cached.managementCapability;o.sepayPaymentCapability=cached.sepayPaymentCapability;store.remember(o);if(changed!=null)changed.run();show(o,changed);}
            public void onFailure(Call<TransportPilotApi.Result<TransportPilotApi.Order>> c,Throwable t){busy=false;if(alive())showCached(cached);}
        });
    }
    private void showCached(TransportPilotApi.Order o){
        new MaterialAlertDialogBuilder(a).setTitle("Đơn đã lưu • chưa cập nhật").setMessage(o.id+"\n"+status(o)+"\n"+costs(o.pricing)+"\nKết nối lại để kiểm tra vé và trạng thái hiện tại.").setPositiveButton("Đóng",null).show();
    }
    private void show(TransportPilotApi.Order o,Runnable changed){
        var d=new MaterialAlertDialogBuilder(a).setTitle(o.details==null?"Đơn xe":o.details.name).setMessage(o.id+"\n"+RidePlan.display(o.serviceStart)+"\n"+status(o)+(o.details==null?"":route(o.details.pickup,o.details.dropoff))+"\n"+costs(o.pricing)+cancellation(o.cancellationHours,o.cancellationStart)+(o.evoucherCode==null?"":"\nMã vé lên xe: "+o.evoucherCode)).setNegativeButton("Đóng",null);
        if("pending".equals(o.status)&&o.bundleParentId==null)d.setPositiveButton("Thanh toán", (dialog,w)->pay(o));
        if("deposit".equals(o.status)&&("deposit".equals(o.bookingStatus)||"confirmed".equals(o.bookingStatus)))d.setPositiveButton("Đổi lịch", (dialog,w)->a.startActivity(new Intent(a,TransportActivity.class).putExtra("changeBookingId",o.id).putExtra("changeCapability",o.managementCapability).putExtra("changeKind",o.kind).putExtra("guest_mode",forceGuest)));
        if("pending".equals(o.status)&&o.bundleParentId==null||"deposit".equals(o.status)&&!"refund_requested".equals(o.bookingStatus)&&!"boarded".equals(o.bookingStatus))d.setNeutralButton("Hủy / hoàn cọc",(dialog,w)->new MaterialAlertDialogBuilder(a).setTitle("Yêu cầu hủy đơn?").setMessage("Điều kiện hủy và đối soát sẽ được máy chủ kiểm tra.").setNegativeButton("Giữ đơn",null).setPositiveButton("Xác nhận",(x,y)->cancel(o,changed)).show());
        d.show();
    }
    private void cancel(TransportPilotApi.Order o,Runnable changed){
        if(busy||!alive())return;busy=true;
        TransportPilotApi.get().cancel(auth(),o.managementCapability,o.id,Map.of()).enqueue(new Callback<>(){
            public void onResponse(Call<TransportPilotApi.Result<TransportPilotApi.Order>> c,Response<TransportPilotApi.Result<TransportPilotApi.Order>> r){busy=false;if(!alive())return;var v=r.body()==null?null:r.body().data;if(!r.isSuccessful()||v==null){message(error(r));return;}store.remember(v);message(status(v));if(changed!=null)changed.run();}
            public void onFailure(Call<TransportPilotApi.Result<TransportPilotApi.Order>> c,Throwable t){busy=false;message("Chưa rõ trạng thái hủy. Kiểm tra đơn trước khi gửi lại.");}
        });
    }
    static String status(TransportPilotApi.Order o){
        if("refund_requested".equals(o.bookingStatus))return "Đang đối soát hoàn cọc";
        if("boarded".equals(o.bookingStatus))return "Đang sử dụng dịch vụ";
        if("confirmed".equals(o.bookingStatus))return "Nhà xe đã xác nhận";
        return switch(Objects.toString(o.status,"")){case "pending"->"Chờ thanh toán";case "deposit"->"Đã thu cọc, chờ nhà xe";case "completed"->"Đã hoàn thành";case "rejected"->"Đã hủy";case "refunded"->"Đã hoàn cọc";case "expired"->"Hết hạn giữ chỗ";default->"Chưa rõ trạng thái";};
    }
}
