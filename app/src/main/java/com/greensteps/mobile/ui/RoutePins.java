package com.greensteps.mobile.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Point;
import android.view.MotionEvent;
import com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;
import java.util.List;
import java.util.function.Consumer;

final class RoutePins extends Overlay {
    private final GeoPoint[] points;
    private final String[] numbers;
    private final float[] x,y,cx,cy;
    private final float density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Point point = new Point();
    private final Consumer<Integer> select;
    private boolean drawn;
    private final List<MapPlaceItem> places;
    private int selected = -1;
    private long selectedAt;

    void highlight(MapPlaceItem place,MapView map) {
        selected = place == null ? -1 : places.indexOf(place);
        selectedAt = android.os.SystemClock.uptimeMillis();
        map.invalidate();
    }

    RoutePins(MapView map, List<MapPlaceItem> places, Consumer<Integer> select) {
        int n = places.size();
        this.select = select;
        this.places = places;
        density = map.getResources().getDisplayMetrics().density;
        x=new float[n]; y=new float[n]; cx=new float[n]; cy=new float[n];
        points=new GeoPoint[n]; numbers=new String[n];
        for (int i=0;i<n;i++) {
            var p = places.get(i);
            points[i]=new GeoPoint(p.lat,p.lng);
            numbers[i]=String.valueOf(i+1);
        }
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(14*density);
        paint.setFakeBoldText(true);
    }

    @Override public void draw(Canvas canvas,MapView map,boolean shadow) {
        if (shadow) return;
        for (int i=0;i<points.length;i++) {
            map.getProjection().toPixels(points[i],point);
            x[i]=point.x; y[i]=point.y;
        }
        RoutePinLayout.arrange(x,y,cx,cy,48*density);
        for (int i=0;i<points.length;i++) {
            for (int layer=0;layer<2;layer++) {
                paint.setColor(layer==0 ? 0xffffffff : 0xff055e44);
                paint.setStrokeWidth((layer==0 ? 4 : 2)*density);
                canvas.drawLine(x[i],y[i],cx[i],cy[i],paint);
                canvas.drawCircle(x[i],y[i],(layer==0 ? 5 : 3)*density,paint);
            }
        }
        for (int i=0;i<points.length;i++) {
            boolean active = selected == i;
            if (active && Motion.enabled()) {
                float progress = (android.os.SystemClock.uptimeMillis()-selectedAt)/520f;
                if (progress < 1) {
                    paint.setColor(0xffffcf42);
                    paint.setAlpha((int)(150*(1-progress)));
                    canvas.drawCircle(cx[i],cy[i],(20+10*progress)*density,paint);
                    map.postInvalidateOnAnimation();
                }
            }
            paint.setColor(active ? 0xff064739 : 0xffffffff);
            canvas.drawCircle(cx[i],cy[i],(active ? 21 : 18)*density,paint);
            paint.setColor(active ? 0xffffd65a : 0xff00785b);
            canvas.drawCircle(cx[i],cy[i],(active ? 18 : 16)*density,paint);
            paint.setColor(active ? 0xff053029 : 0xffffffff);
            canvas.drawText(numbers[i],cx[i],cy[i]-(paint.ascent()+paint.descent())/2,paint);
        }
        drawn=true;
    }

    @Override public boolean onSingleTapConfirmed(MotionEvent e,MapView map) {
        if (!drawn) return false;
        int index = RoutePinLayout.hit(e.getX(),e.getY(),cx,cy,24*density);
        if (index < 0) return false;
        select.accept(index);
        return true;
    }
}
