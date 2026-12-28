package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.data.network.GreenStepsApi;
import com.greensteps.mobile.ui.*;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import okhttp3.*;
import org.junit.*;
import org.junit.runner.RunWith;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 29)
public class InteractionFlowTest {
    private final Instrumentation device = InstrumentationRegistry.getInstrumentation();
    private final AtomicInteger writes = new AtomicInteger();
    private final AtomicReference<String> payload = new AtomicReference<>("");
    private Activity activity;
    private Field api;
    private Object previous;
    private volatile boolean failWrite;

    @Before public void mockServer() throws Exception {
        api = ApiClient.class.getDeclaredField("instance");
        api.setAccessible(true);
        previous = api.get(null);
        // Every request terminates here. No socket or credentials are used.
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            Request r = chain.request();
            String path = r.url().encodedPath();
            String json = "{\"success\":true}";
            if (path.equals("/transport/rentals/R1") && r.method().equals("GET")) {
                json = "{'data':{'_id':'R1','price_per_hour':15000,'price_per_day':90000,'deposit':300000}}".replace((char)39,(char)34);
            } else if (path.equals("/food/places/F1") && r.method().equals("GET")) {
                json = "{\"id\":\"F1\",\"name\":\"Test\",\"bookingEnabled\":true,\"capacity\":3}";
            } else if (path.equals("/bookings/quote")) {
                json = "{\"success\":true,\"total\":120000,\"amountDueNow\":40000}";
            } else if (r.method().equals("POST")) {
                okio.Buffer data = new okio.Buffer();
                if (r.body() != null) r.body().writeTo(data);
                payload.set(data.readUtf8());
                writes.incrementAndGet();
                if (failWrite) throw new IOException("Test offline");
                if (path.equals("/ai/chat")) json = "{\"success\":true,\"reply\":\"AI answer\"}";
            } else if (path.equals("/community/posts")) {
                json = "[{\"id\":\"P1\",\"text\":\"Test post\",\"author\":\"User\"}]";
            } else if (path.endsWith("/comments")) {
                json = "[{\"id\":\"C1\",\"text\":\"Comment test\",\"author\":\"User\"}]";
            } else if (path.equals("/favorites")) {
                json = "{\"success\":true,\"total\":1,\"data\":[{\"target_id\":\"T1\",\"target_type\":\"tour\",\"price\":130000,\"name\":\"Test tour\"}]}";
            } else if (path.equals("/tours/search")) {
                json = "[{\"id\":\"T1\",\"title\":\"Test tour\",\"cost\":130000}]";
            } else if (path.equals("/services/search")) {
                throw new IOException("Test service offline");
            } else if (path.equals("/bookings/B1")) {
                json = "{\"success\":true,\"booking\":{\"id\":\"B1\",\"status\":\"deposit\",\"escrow_status\":\"holding\",\"title\":\"Test\"}}";
            } else if (path.equals("/change-requests")) {
                json = "[{\"booking_id\":\"B2\",\"type\":\"date_change\",\"status\":\"pending\",\"new_content\":{\"date\":\"2099-01-01\"}}]";
            } else if (path.equals("/wallet/overview")) {
                json = "{\"success\":true,\"wallet\":{\"registered\":true,\"available_balance\":120000}}";
            } else if (path.equals("/wallet/transactions")) {
                json = "{\"success\":true,\"transactions\":[]}";
            }
            return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200)
                    .message("OK").body(ResponseBody.create(MediaType.get("application/json"),json)).build();
        }).build();
        api.set(null, new Retrofit.Builder().baseUrl("https://test.invalid/").client(client)
                .addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class));
    }

    private void open(Class<? extends Activity> type) {
        Intent i = new Intent(device.getTargetContext(), type).putExtra("bookingId","B1")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (type == CommunityPostDetailActivity.class) {
            String base = "android.resource://"+device.getTargetContext().getPackageName()+"/";
            i.putStringArrayListExtra("photos",new java.util.ArrayList<>(java.util.Arrays.asList(
                    base+R.drawable.gs_coast,base+R.drawable.gs_hoian,base+R.drawable.gs_dalat)));
        }
        if (type == TransportDetailActivity.class) i.putExtra("id","R1").putExtra("kind","rental");
        if (type == FoodDetailActivity.class) i.putExtra("id","F1");
        if (type == MainActivity.class) i.putExtra("tab",R.id.nav_itinerary);
        if (type == com.greensteps.mobile.ui.BookingCheckoutActivity.class) {
            var item = new com.greensteps.mobile.data.model.CatalogItem();
            item.id = "T1";
            item.title = "Test tour";
            item.isTour = true;
            i.putExtra("item", item);
        }
        Instrumentation.ActivityMonitor monitor = device.addMonitor(type.getName(),null,false);
        try {
            device.getTargetContext().startActivity(i);
            activity = monitor.waitForActivityWithTimeout(120000);
            assertNotNull("Activity did not open: " + type.getSimpleName(),activity);
            device.waitForIdleSync();
        } finally {
            device.removeMonitor(monitor);
        }
    }

    @After public void cleanup() throws Exception {
        if (activity != null) device.runOnMainSync(activity::finish);
        device.waitForIdleSync();
        api.set(null, previous);
    }

    private View view(int id) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View match = root.findViewById(id);
            if (match != null && match.isShown()) return match;
        }
        return null;
    }

    private void await(BooleanSupplier check) {
        long end = SystemClock.elapsedRealtime() + 45000;
        boolean[] result = {false};
        do {
            device.runOnMainSync(() -> result[0] = check.getAsBoolean());
            if (result[0]) return;
            SystemClock.sleep(120);
        } while (SystemClock.elapsedRealtime() < end);
        fail("Timed out waiting for " + activity.getClass().getSimpleName());
    }

    private void click(int id) {
        await(() -> view(id) != null && view(id).isEnabled());
        device.runOnMainSync(() -> view(id).performClick());
        device.waitForIdleSync();
    }

    @Test public void albumNavigation() {
        open(CommunityPostDetailActivity.class);
        click(R.id.photoCount);
        await(() -> view(R.id.albumCount) != null);
        device.runOnMainSync(() -> assertFalse(view(R.id.albumPrev).isEnabled()));
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        float y = metrics.heightPixels * .5f;
        long start = SystemClock.uptimeMillis();
        for (int i=0;i<=12;i++) {
            int action = i==0 ? android.view.MotionEvent.ACTION_DOWN : i==12 ?
                    android.view.MotionEvent.ACTION_UP : android.view.MotionEvent.ACTION_MOVE;
            android.view.MotionEvent event = android.view.MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,
                    metrics.widthPixels * (.8f - i*.05f),y,0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            device.sendPointerSync(event);
            event.recycle();
            SystemClock.sleep(14);
        }
        await(() -> "2 / 3".contentEquals(((TextView)view(R.id.albumCount)).getText()));
        click(R.id.albumNext);
        device.runOnMainSync(() -> {
            assertEquals("3 / 3", ((TextView)view(R.id.albumCount)).getText().toString());
            assertFalse(view(R.id.albumNext).isEnabled());
        });
        click(R.id.albumPrev);
        device.runOnMainSync(() -> assertEquals("2 / 3", ((TextView)view(R.id.albumCount)).getText().toString()));
        device.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        await(() -> view(R.id.albumCount) == null && view(R.id.photoCount) != null);
        assertEquals(0,writes.get());
    }

    @Test public void rentalEstimateBeforeSubmission() {
        open(TransportDetailActivity.class);
        await(() -> view(R.id.estimate) != null && ((TextView)view(R.id.estimate)).getText().toString().contains("08:00"));
        device.runOnMainSync(() -> {
            ((android.view.ViewGroup)view(R.id.hours)).getChildAt(1).performClick();
            String price = ((TextView)view(R.id.estimate)).getText().toString();
            assertTrue(price.contains("11:00"));
            assertTrue(price.replaceAll("[^0-9]","").contains("45000300000"));
            assertNull(view(R.id.etTransSeats));
        });
        assertEquals(0,writes.get());
    }

    @Test public void foodCapacityBeforeSubmission() {
        open(FoodDetailActivity.class);
        await(() -> view(R.id.arrivalFields) != null);
        click(R.id.moreGuests);
        await(() -> "3".contentEquals(((TextView)view(R.id.etFoodGuests)).getText()));
        device.runOnMainSync(() -> assertFalse(view(R.id.moreGuests).isEnabled()));
        assertEquals(0,writes.get());
    }

    @Test public void cancelCanBeAbortedAndLostResponseLocksActions() {
        open(BookingDetailActivity.class);
        click(R.id.btnCancelBookingDetail);
        click(android.R.id.button2);
        assertEquals(0,writes.get());
        failWrite = true;
        click(R.id.btnCancelBookingDetail);
        click(android.R.id.button1);
        await(() -> ((TextView)view(R.id.tvBookingDetailSummary)).getText().toString().contains("Chưa rõ"));
        assertEquals(1,writes.get());
        assertTrue(payload.get().contains("B1"));
        device.runOnMainSync(() -> assertFalse(view(R.id.btnCancelBookingDetail).isEnabled()));
    }

    @Test public void walletReviewAllowsEditingWithoutSending() {
        open(WalletActivity.class);
        click(R.id.btnTransfer);
        click(R.id.btnSheetConfirm);
        await(() -> ((TextView)view(R.id.formError)).length() > 0);
        device.runOnMainSync(() -> {
            ((TextView)view(R.id.etSheetAmount)).setText("10000");
            ((TextView)view(R.id.etSheetTarget)).setText("demo@example.org");
        });
        click(R.id.btnSheetConfirm);
        click(android.R.id.button2);
        assertEquals(0,writes.get());
        click(R.id.btnSheetConfirm);
        click(android.R.id.button1);
        await(() -> writes.get() == 1);
        assertTrue(payload.get().contains("demo@example.org"));
        assertTrue(payload.get().contains("\"amount\":10000"));
        await(() -> view(R.id.btnSheetConfirm) == null);
    }

    @Test public void reviewBeforeBookingAndVerifyLostResponse() {
        open(com.greensteps.mobile.ui.BookingCheckoutActivity.class);
        click(R.id.rbWallet);
        await(() -> ((TextView)view(R.id.btnConfirmCheckout)).getText().toString().equals(activity.getString(R.string.review_booking)));
        click(R.id.btnConfirmCheckout);
        click(android.R.id.button2);
        assertEquals(0, writes.get());
        failWrite = true;
        click(R.id.btnConfirmCheckout);
        click(android.R.id.button1);
        await(() -> ((TextView)view(R.id.btnConfirmCheckout)).getText().toString().equals(activity.getString(R.string.checkout_verify)));
        assertEquals(1, writes.get());
        device.runOnMainSync(() -> assertFalse(view(R.id.btnGuestPlus).isEnabled()));
    }

    @Test public void draftUsesHomeDestinationAndDuration() {
        open(MainActivity.class);
        click(R.id.nav_explore);
        device.runOnMainSync(() -> ((TextView)view(R.id.etSearch)).setText("hoi an"));
        click(R.id.planPlace);
        click(R.id.moreDays);
        click(R.id.askTrip);
        device.runOnMainSync(() -> {
            String text = ((TextView)view(R.id.etChatInput)).getText().toString();
            assertTrue(text.contains("Hội An"));
            assertTrue(text.contains("3 ngày"));
        });
        assertEquals(0, writes.get());
    }

    @Test public void chatRetryKeepsDraft() {
        open(MainActivity.class);
        failWrite = true;
        click(R.id.editJourney);
        click(R.id.askTrip);
        click(R.id.btnSendChat);
        await(() -> view(R.id.retryMessage) != null);
        String first = payload.get();
        device.runOnMainSync(() -> ((TextView)view(R.id.etChatInput)).setText("Draft"));
        failWrite = false;
        click(R.id.retryMessage);
        await(() -> writes.get() == 2 && view(R.id.btnSendChat).isEnabled());
        assertEquals(first, payload.get());
        device.runOnMainSync(() -> {
            assertEquals("Draft", ((TextView)view(R.id.etChatInput)).getText().toString());
            assertEquals(2, ((androidx.recyclerview.widget.RecyclerView)view(R.id.rvChat)).getAdapter().getItemCount());
        });
    }

    @Test public void inlineChatAndComments() {
        open(MainActivity.class);
        click(R.id.editJourney);
        click(R.id.askTrip);
        click(R.id.btnSendChat);
        await(() -> view(R.id.btnSendChat).isEnabled() && writes.get() == 1);
        click(R.id.togglePlans);
        await(() -> view(R.id.btnCreateItinerary) != null);
        click(R.id.togglePlans);
        await(() -> view(R.id.rvChat) != null &&
                ((androidx.recyclerview.widget.RecyclerView)view(R.id.rvChat)).getAdapter().getItemCount() == 2);
        device.runOnMainSync(() -> ((TextView)view(R.id.etChatInput)).setText("Next"));
        click(R.id.btnSendChat);
        await(() -> writes.get() == 2 && payload.get().contains("AI answer"));
        click(R.id.nav_community);
        click(R.id.action_comment);
        await(() -> view(R.id.comments) != null && ((TextView)view(R.id.comments)).getText().toString().contains("Comment test"));
        assertEquals(2, writes.get());
    }

    @Test public void favoriteApiFieldsAreRendered() {
        open(FavoritesActivity.class);
        await(() -> view(R.id.tvFavPrice) != null && ((TextView)view(R.id.tvFavPrice)).getText().toString().contains("130.000"));
        assertEquals(0,writes.get());
    }

    @Test public void partialSearchRetainsTours() {
        open(GlobalSearchActivity.class);
        device.runOnMainSync(() -> {
            TextView input = activity.findViewById(R.id.etGlobalSearch);
            input.setText("tour");
            input.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        });
        await(() -> view(R.id.searchWarning) != null && view(R.id.tvTitle) != null);
        click(R.id.filterPrice);
        click(android.R.id.button2);
        assertEquals(0, writes.get());
    }

    @Test public void revokeCanBeCancelled() {
        open(AccountSecurityActivity.class);
        click(R.id.btnRevokeOthers);
        click(android.R.id.button2);
        assertEquals(0,writes.get());
    }
}
