package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.network.*;
import com.greensteps.mobile.ui.*;
import com.greensteps.mobile.util.FormatUtils;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import okhttp3.*;
import okio.Buffer;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class GuestCheckoutDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private static final String NAME="QA Guest",EMAIL="qa-guest@example.invalid",PHONE="0900000000";
    private View find(View root,String text,boolean action){
        if(root instanceof TextView tv&&root.isShown()&&tv.getText().toString().equals(text)&&(!action||root instanceof Button&&root.isEnabled()&&root.isClickable()))return root;
        if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View v=find(g.getChildAt(i),text,action);if(v!=null)return v;}return null;
    }
    private View waitText(String text,boolean action){
        View[] result={null};long until=SystemClock.elapsedRealtime()+15000;
        do{device.runOnMainSync(()->{var roots=WindowInspector.getGlobalWindowViews();for(int i=roots.size()-1;i>=0;i--){View v=find(roots.get(i),text,action);if(v!=null){result[0]=v;break;}}});
            if(result[0]!=null)return result[0];SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<until);throw new AssertionError("Missing checkout UI: "+text);
    }
    private void tap(String text){View v=waitText(text,true);device.runOnMainSync(()->assertTrue("Button "+text,v.performClick()));device.waitForIdleSync();}
    private static JsonObject body(Request request)throws Exception{Buffer buffer=new Buffer();request.body().writeTo(buffer);return JsonParser.parseString(buffer.readUtf8()).getAsJsonObject();}
    private static Response response(Request request,int code,String json){return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
        .code(code).message(code==200?"QA synthetic":"QA unexpected").body(ResponseBody.create(MediaType.get("application/json"),json)).build();}
    private static String str(JsonObject o,String key){return o.has(key)&&!o.get(key).isJsonNull()?o.get(key).getAsString():"";}
    @Test public void guestQuoteConsentOrderAndInternalPaymentWithoutLogin()throws Exception{
        var context=device.getTargetContext();
        org.junit.Assume.assumeTrue("Unconfigured diagnostic staging only",BuildConfig.STAGING&&BuildConfig.LOCAL_DIAGNOSTICS&&BuildConfig.PILOT_CHECKOUT&&!BuildConfig.STAGING_CONFIGURED&&context.getPackageName().endsWith(".staging"));
        assertTrue(com.greensteps.mobile.config.AppConfig.API_BASE_URL.startsWith("https://staging-not-configured.invalid/"));
        org.junit.Assume.assumeTrue("Connected-state UI prerequisite (all requests still mocked)",NetworkMonitorReceiver.isConnected(context));
        SessionManager session=new SessionManager(context);GuestReceiptStore receipts=new GuestReceiptStore(context);
        org.junit.Assume.assumeFalse("No real session",session.isLoggedIn());
        org.junit.Assume.assumeTrue("No existing pending payment",session.getPendingBookingId()==null&&session.getPendingCapability()==null);
        org.junit.Assume.assumeTrue("No existing guest history",receipts.list().isEmpty());
        String suffix=UUID.randomUUID().toString(),target="qa_service_"+suffix,booking="qa_booking_"+suffix,token="qa_quote_"+suffix,cap="qa_pay_"+suffix,management="qa_manage_"+suffix;
        AtomicInteger quotes=new AtomicInteger(),orders=new AtomicInteger(),configs=new AtomicInteger(),payments=new AtomicInteger(),unexpected=new AtomicInteger();
        AtomicReference<String> bad=new AtomicReference<>();
        OkHttpClient mock=new OkHttpClient.Builder().addInterceptor(chain->{
            Request request=chain.request();String path=request.url().encodedPath();
            try{
                if(request.header("Authorization")!=null)bad.compareAndSet(null,"Guest request had Authorization");
                if(path.equals("/api/guest-services/quote")&&"POST".equals(request.method())){
                    quotes.incrementAndGet();JsonObject b=body(request);
                    if(!target.equals(str(b,"targetId"))||b.get("guests").getAsInt()!=1||str(b,"bookingDate").isBlank()||b.has("customerName")||b.has("customerEmail")||b.has("customerPhone"))bad.compareAndSet(null,"Unexpected quote payload");
                    JsonObject result=new JsonObject();result.addProperty("success",true);result.addProperty("checkoutEnabled",true);result.addProperty("quoteToken",token);
                    JsonObject pricing=new JsonObject();pricing.addProperty("total",500000);pricing.addProperty("deposit",150000);pricing.addProperty("remaining",350000);pricing.addProperty("amountDueNow",150000);
                    JsonObject line=new JsonObject();line.addProperty("serviceId",target);line.addProperty("day",1);line.addProperty("time","09:00");line.addProperty("name","QA synthetic attraction");line.addProperty("total",500000);JsonArray lines=new JsonArray();lines.add(line);
                    pricing.add("partnerLines",lines);pricing.add("excludedLines",new JsonArray());result.add("pricing",pricing);
                    return response(request,200,result.toString());
                }
                if(path.equals("/api/guest-services/checkout")&&"POST".equals(request.method())){
                    orders.incrementAndGet();JsonObject b=body(request);
                    if(!token.equals(str(b,"quoteToken"))||!NAME.equals(str(b,"customerName"))||!EMAIL.equals(str(b,"customerEmail"))||!PHONE.equals(str(b,"customerPhone")))bad.compareAndSet(null,"Unexpected guest checkout payload");
                    JsonObject result=new JsonObject();result.addProperty("success",true);result.addProperty("bookingId",booking);result.addProperty("sepayPaymentCapability",cap);result.addProperty("guestManagementCapability",management);JsonObject payment=new JsonObject();payment.addProperty("amount",150000);payment.addProperty("status","pending");result.add("payment",payment);
                    return response(request,200,result.toString());
                }
                if(path.equals("/api/payments/sepay/config")&&"GET".equals(request.method())){configs.incrementAndGet();return response(request,200,"{\"configured\":true}");}
                if(path.equals("/api/payments/sepay/create")&&"POST".equals(request.method())){
                    payments.incrementAndGet();JsonObject b=body(request);
                    if(!booking.equals(str(b,"bookingId"))||!cap.equals(request.header("x-booking-payment-capability")))bad.compareAndSet(null,"Missing synthetic payment capability");
                    // No real checkout URL: the internal payment screen cannot POST to any WebView/external service.
                    return response(request,200,"{\"success\":true,\"checkoutUrl\":\"\",\"fields\":{}}");
                }
                if(path.equals("/api/payments/sepay/status/"+booking)&&"GET".equals(request.method())){
                    if(!cap.equals(request.header("x-booking-payment-capability")))bad.compareAndSet(null,"Missing synthetic status capability");
                    return response(request,200,"{\"success\":true,\"booking\":{\"status\":\"pending\",\"payment_status\":\"pending\"},\"payment\":{\"status\":\"pending\",\"amount\":150000}}");
                }
            }catch(Exception e){bad.compareAndSet(null,"Mock request shape invalid");}
            unexpected.incrementAndGet();return response(request,400,"{}"); // Never call proceed, for any route.
        }).build();
        var retrofit=new Retrofit.Builder().baseUrl("https://staging-not-configured.invalid/api/").client(mock).addConverterFactory(GsonConverterFactory.create()).build();
        Field apiField=ApiClient.class.getDeclaredField("instance");apiField.setAccessible(true);Object previous=apiField.get(null);
        Instrumentation.ActivityMonitor paymentMonitor=device.addMonitor(SepayPaymentActivity.class.getName(),null,false);
        Instrumentation.ActivityMonitor authMonitor=device.addMonitor(AuthActivity.class.getName(),new Instrumentation.ActivityResult(Activity.RESULT_CANCELED,null),true);
        Activity checkout=null,payment=null;
        var oldPref=context.getSharedPreferences("guest_sepay_receipt",android.content.Context.MODE_PRIVATE);String oldId=oldPref.getString("id",null),oldCap=oldPref.getString("capability",null);
        try{
            GuestServiceApi.setStagingFixture(retrofit.create(GuestServiceApi.class));apiField.set(null,retrofit.create(GreenStepsApi.class));
            CatalogItem item=new CatalogItem();item.id=target;item.title="QA synthetic attraction";item.type="attraction";item.bookingEnabled=true;item.cost=new JsonPrimitive(500000);
            checkout=device.startActivitySync(new Intent(context,BookingCheckoutActivity.class).putExtra("item",item).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));device.waitForIdleSync();
            final Activity screen=checkout;
            long until=SystemClock.elapsedRealtime()+15000;boolean[] ready={false};
            do{device.runOnMainSync(()->{
                TextView total=screen.findViewById(R.id.tvCheckoutTotal);View button=screen.findViewById(R.id.btnConfirmCheckout),qr=screen.findViewById(R.id.rbSepay);
                ready[0]=total!=null&&FormatUtils.money(150000).equals(total.getText().toString())&&button.isEnabled()&&qr.isEnabled();
            });if(ready[0])break;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<until);
            assertTrue("Authoritative quote and guest payment ready",ready[0]);assertTrue(quotes.get()>0);assertTrue(configs.get()>0);
            device.runOnMainSync(()->{
                assertEquals(View.VISIBLE,screen.findViewById(R.id.guestPaymentHint).getVisibility());
                assertEquals(View.GONE,screen.findViewById(R.id.rbWallet).getVisibility());assertEquals(View.GONE,screen.findViewById(R.id.voucherSection).getVisibility());
                assertEquals(R.id.rbSepay,((RadioGroup)screen.findViewById(R.id.rgPaymentMethod)).getCheckedRadioButtonId());
                String summary=((TextView)screen.findViewById(R.id.quoteSummary)).getText().toString();
                assertTrue(summary.contains(FormatUtils.money(500000)));assertTrue(summary.contains(FormatUtils.money(150000)));assertTrue(summary.contains(FormatUtils.money(350000)));
                assertTrue(screen.findViewById(R.id.btnConfirmCheckout).performClick()); // Missing contact must block.
                assertNotNull(((EditText)screen.findViewById(R.id.etGuestName)).getError());
                ((EditText)screen.findViewById(R.id.etGuestName)).setText(NAME);((EditText)screen.findViewById(R.id.etGuestEmail)).setText(EMAIL);((EditText)screen.findViewById(R.id.etGuestPhone)).setText(PHONE);
                assertTrue(screen.findViewById(R.id.btnConfirmCheckout).performClick());
            });
            waitText("X\u00e1c nh\u1eadn \u0111\u1eb7t ch\u1ed7",false);assertEquals("No order before explicit confirmation",0,orders.get());assertEquals(0,payments.get());assertFalse(session.isLoggedIn());
            tap("\u0110\u1eb7t v\u00e0 m\u1edf QR");
            payment=paymentMonitor.waitForActivityWithTimeout(15000);assertNotNull("Guest opens internal SePay presentation",payment);
            assertEquals(booking,payment.getIntent().getStringExtra("bookingId"));assertEquals(cap,payment.getIntent().getStringExtra("capability"));assertTrue(payment.getIntent().getBooleanExtra("guest_checkout",false));
            until=SystemClock.elapsedRealtime()+10000;while(payments.get()==0&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(100);
            until=SystemClock.elapsedRealtime()+5000;while(mock.dispatcher().runningCallsCount()>0&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(50);device.waitForIdleSync();
            assertEquals(1,orders.get());assertEquals(1,payments.get());assertEquals(0,authMonitor.getHits());assertEquals(0,unexpected.get());assertNull(bad.get());assertFalse(session.isLoggedIn());
            assertEquals(booking,session.getPendingBookingId());assertTrue(receipts.list().stream().anyMatch(r->booking.equals(r.id())&&cap.equals(r.capability())));
        }finally{
            if(payment!=null){Activity a=payment;device.runOnMainSync(a::finish);device.waitForIdleSync();}
            if(checkout!=null){Activity a=checkout;device.runOnMainSync(a::finish);device.waitForIdleSync();}
            device.removeMonitor(paymentMonitor);device.removeMonitor(authMonitor);
            GuestServiceApi.setStagingFixture(null);apiField.set(null,previous);
            if(booking.equals(session.getPendingBookingId()))session.clearPendingPayment();
            new GuestItineraryPendingStore(context,"ordinary-service:"+target).clear();
            // Test requires initially empty history; only remove this synthetic order.
            List<GuestReceiptStore.Receipt> rows=new ArrayList<>(receipts.list());if(rows.removeIf(r->booking.equals(r.id())))new TripHubCache(context).write("device-guest-receipts","history",rows);
            if(booking.equals(oldPref.getString("id",null))){var edit=oldPref.edit();if(oldId==null)edit.remove("id");else edit.putString("id",oldId);if(oldCap==null)edit.remove("capability");else edit.putString("capability",oldCap);edit.commit();}
        }
    }
}