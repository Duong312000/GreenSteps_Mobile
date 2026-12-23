package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.ui.MainActivity;
import com.greensteps.mobile.ui.ServiceDetailActivity;
import com.greensteps.mobile.ui.SplashActivity;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Opt-in, read-only journey on a connected handset. Uses the normal application API. */
@RunWith(AndroidJUnit4.class)
public class PhoneJourneyTest {
    private final Instrumentation device = InstrumentationRegistry.getInstrumentation();

    private void await(String reason, BooleanSupplier condition) {
        long end = SystemClock.elapsedRealtime() + 60000;
        boolean[] done = {false};
        do {
            device.runOnMainSync(() -> done[0] = condition.getAsBoolean());
            if (done[0]) return;
            SystemClock.sleep(150);
        } while (SystemClock.elapsedRealtime() < end);
        fail(reason);
    }

    // A visible ImageView can still contain only the loading or error shape.
    private android.graphics.Bitmap loadedCover(Activity screen) {
        android.widget.ImageView hero = screen.findViewById(R.id.ivHero);
        android.graphics.drawable.Drawable image = hero.getDrawable();
        while (image instanceof android.graphics.drawable.LayerDrawable) {
            android.graphics.drawable.LayerDrawable layers = (android.graphics.drawable.LayerDrawable) image;
            if (layers.getNumberOfLayers() == 0) return null;
            image = layers.getDrawable(layers.getNumberOfLayers() - 1);
        }
        if (!(image instanceof android.graphics.drawable.BitmapDrawable)) return null;
        android.graphics.Bitmap bitmap = ((android.graphics.drawable.BitmapDrawable) image).getBitmap();
        return bitmap != null && !bitmap.isRecycled() && bitmap.getWidth() > 1 && bitmap.getHeight() > 1 ? bitmap : null;
    }

    private void tap(Activity activity, int id) {
        await("Control unavailable: " + id, () -> {
            View control = activity.findViewById(id);
            return control != null && control.isShown() && control.isEnabled();
        });
        device.runOnMainSync(() -> assertTrue(activity.findViewById(id).performClick()));
        device.waitForIdleSync();
    }

    @Test public void liveTourGalleryAndPlanner() {
        assumeTrue("Requires explicit livePhone flag",
                "true".equals(InstrumentationRegistry.getArguments().getString("livePhone")));
        var homeMonitor = device.addMonitor(MainActivity.class.getName(),null,false);
        var detailMonitor = device.addMonitor(ServiceDetailActivity.class.getName(),null,false);
        Activity home = null, detail = null;
        try {
            device.getTargetContext().startActivity(new Intent(device.getTargetContext(), SplashActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            home = homeMonitor.waitForActivityWithTimeout(60000);
            assertNotNull("Main screen not launched",home);
            final Activity main = home;
            await("Catalogue unavailable", () -> {
                RecyclerView grid = main.findViewById(R.id.rvCatalog);
                return grid != null && grid.getChildCount() > 0 && grid.getAdapter().getItemCount() > 0;
            });
            device.runOnMainSync(() -> {
                RecyclerView grid = main.findViewById(R.id.rvCatalog);
                assertTrue(grid.getAdapter().getItemCount() <= 12);
                assertTrue(grid.getChildAt(0).performClick());
            });
            detail = detailMonitor.waitForActivityWithTimeout(60000);
            assertNotNull("Tour did not open",detail);
            final Activity tour = detail;
            await("First tour needs multiple photos and a supplied schedule", () ->
                    tour.findViewById(R.id.gallery).isShown() && tour.findViewById(R.id.timeline).isShown());
            android.graphics.Bitmap[] first = {null};
            await("Cover did not load", () -> (first[0] = loadedCover(tour)) != null);
            device.runOnMainSync(() -> {
                android.view.ViewGroup photos = tour.findViewById(R.id.photos);
                assertTrue(photos.getChildCount() >= 2);
                assertTrue(photos.getChildAt(1).performClick());
                assertTrue(photos.getChildAt(1).isSelected());
            });
            await("Second image did not replace cover", () -> {
                android.graphics.Bitmap next = loadedCover(tour);
                return next != null && next != first[0];
            });
            device.runOnMainSync(() -> {
                android.view.ViewGroup timeline = tour.findViewById(R.id.timeline);
                for (int i = 0; i + 1 < timeline.getChildCount(); i++) {
                    View header = timeline.getChildAt(i);
                    if (!header.isClickable()) continue;
                    android.view.ViewGroup rows = (android.view.ViewGroup) timeline.getChildAt(i + 1);
                    assertTrue(rows.getChildCount() > 0);
                    assertEquals(View.VISIBLE, rows.getVisibility());
                    assertTrue(header.performClick());
                    assertEquals(View.GONE, rows.getVisibility());
                    assertTrue(header.performClick());
                    assertEquals(View.VISIBLE, rows.getVisibility());
                    return;
                }
                fail("No expandable itinerary day");
            });
            tap(tour, R.id.btnBack);
            await("Could not return to catalogue", () -> main.hasWindowFocus() && main.findViewById(R.id.etSearch).isShown());
            device.waitForIdleSync();
            device.runOnMainSync(() -> ((TextView)main.findViewById(R.id.etSearch)).setText("hoi an"));
            tap(main,R.id.planPlace);
            tap(main,R.id.moreDays);
            tap(main,R.id.askTrip);
            device.runOnMainSync(() -> {
                String draft = ((TextView)main.findViewById(R.id.etChatInput)).getText().toString();
                assertTrue(draft.contains("Hội An") && draft.contains("3 ngày"));
            });
        } finally {
            device.removeMonitor(homeMonitor);
            device.removeMonitor(detailMonitor);
            if (detail != null && !detail.isFinishing()) device.runOnMainSync(detail::finish);
            if (home != null && !home.isFinishing()) device.runOnMainSync(home::finish);
        }
    }
}
