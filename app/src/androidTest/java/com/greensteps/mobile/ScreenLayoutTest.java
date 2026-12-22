package com.greensteps.mobile;

import android.content.Context;
import android.content.res.Configuration;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ScreenLayoutTest {
    @Test public void compactLight() { verify(320, 640, 1f, Configuration.UI_MODE_NIGHT_NO); }
    @Test public void darkWithLargeText() { verify(412, 820, 1.3f, Configuration.UI_MODE_NIGHT_YES); }

    private void verify(int width, int height, float fontScale, int night) {
        android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context base = instrumentation.getTargetContext();
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
        config.fontScale = fontScale;
        config.screenWidthDp = width;
        config.screenHeightDp = height;
        Context context = new ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_GreenSteps);
        float density = context.getResources().getDisplayMetrics().density;
        int w = Math.round(width * density);
        int h = Math.round(height * density);
        int count = 0;
        for (java.lang.reflect.Field layout : R.layout.class.getFields()) {
            if (layout.getType() != int.class) continue;
            final int id;
            try { id = layout.getInt(null); }
            catch (IllegalAccessException e) { throw new AssertionError(e); }
            String name = layout.getName();
            final Throwable[] failure = new Throwable[1];
            instrumentation.runOnMainSync(() -> {
                try {
                    FrameLayout container = new FrameLayout(context);
                    View screen = LayoutInflater.from(context).inflate(id, container, false);
                    if (name.equals("view_catalog_placeholder")) screen.getLayoutParams().width = w / 2;
                    container.addView(screen);
                    container.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                    container.layout(0, 0, w, h);
                    assertTrue(name, screen.getWidth() > 0 && screen.getHeight() > 0);
                    if (name.equals("activity_booking_checkout")) {
                        View button = screen.findViewById(R.id.btnConfirmCheckout);
                        assertTrue(button.getWidth() > 0 && button.getHeight() > 0);
                        assertTrue(button.getBottom() <= ((ViewGroup) button.getParent()).getHeight());
                    }
                    releaseMaps(screen);
                } catch (Throwable error) { failure[0] = error; }
            });
            if (failure[0] != null) throw new AssertionError(name, failure[0]);
            count++;
        }
        assertTrue("Expected the application layouts", count >= 50);
        android.util.Log.i("GreenStepsLayout", "Measured " + count + " layouts at " + width + "dp");
    }

    private void releaseMaps(View view) {
        if (view instanceof org.osmdroid.views.MapView) {
            ((org.osmdroid.views.MapView) view).onDetach();
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) releaseMaps(group.getChildAt(i));
        }
    }
}
