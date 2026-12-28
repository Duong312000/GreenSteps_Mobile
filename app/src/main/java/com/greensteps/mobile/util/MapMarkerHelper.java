package com.greensteps.mobile.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.imageview.ShapeableImageView;
import com.greensteps.mobile.R;

/**
 * Tạo marker pin tùy biến (đánh số thứ tự chặng hoặc ảnh địa điểm) cho OSMDroid MapView.
 */
public final class MapMarkerHelper {

    private MapMarkerHelper() {}

    // Only immutable pixel buffers; each caller receives its own Drawable bounds.
    // Weak context keys avoid retaining Activities. Bound resident pixels, not key count.
    private static final java.util.WeakHashMap<Context,android.util.LruCache<String,Bitmap>> caches=new java.util.WeakHashMap<>();
    private static final int CACHE_BYTES=3*1024*1024;
    private static final class CachedPin extends BitmapDrawable {
        final String visualKey;
        CachedPin(Context c,Bitmap b,String key){super(c.getResources(),b);visualKey=key;}
    }
    static Object visualIdentity(Drawable d){return d instanceof CachedPin?((CachedPin)d).visualKey:d;}
    private static String key(Context c,String kind,int index,String label){
        return c.getResources().getConfiguration().toString()+":"+c.getResources().getDisplayMetrics().densityDpi+":"+kind+":"+index+":"+
                c.getColor(R.color.gs_white)+":"+c.getColor(R.color.gs_bg_primary)+":"+
                c.getColor(R.color.gs_text_primary)+":"+c.getColor(R.color.gs_border_hairline)+":"+(label==null?"N":"S"+label);
    }
    private static Drawable cached(Context c,String key,java.util.function.Supplier<Bitmap> create){
        android.util.LruCache<String,Bitmap> cache=caches.get(c);
        if(cache==null){
            cache=new android.util.LruCache<String,Bitmap>(CACHE_BYTES){
                @Override protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}
            };
            caches.put(c,cache);
        }
        Bitmap image=cache.get(key);
        if(image==null){image=create.get();cache.put(key,image);}
        return new CachedPin(c,image,key);
    }

    public static Drawable createNumberedPin(Context ctx, int index, String label) {
        return cached(ctx,key(ctx,"number",index,label),()->numberedBitmap(ctx,index,label));
    }
    private static Bitmap numberedBitmap(Context ctx,int index,String label){
        View view = LayoutInflater.from(ctx).inflate(R.layout.view_map_marker, null, false);
        ShapeableImageView iv = view.findViewById(R.id.ivMarkerPhoto);
        TextView tvIdx = view.findViewById(R.id.tvMarkerIndex);
        TextView tvLabel = view.findViewById(R.id.tvMarkerLabel);

        if (label == null) tvLabel.setVisibility(View.GONE);
        iv.setVisibility(View.GONE);
        tvIdx.setVisibility(View.VISIBLE);
        tvIdx.setText(String.valueOf(index));
        tvLabel.setText(FormatUtils.safeText(label, "Điểm #" + index));

        return viewToBitmap(view);
    }

    /** Suggested places use a smaller teal outline and never resemble numbered itinerary stops. */
    public static Drawable createSuggestionPin(Context ctx,String label){
        return cached(ctx,key(ctx,"suggestion",0,null),()->suggestionBitmap(ctx));
    }
    private static Bitmap suggestionBitmap(Context ctx){
        int size=Math.round(34*ctx.getResources().getDisplayMetrics().density);
        Bitmap bmp=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bmp);android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xfff7fbfa);c.drawCircle(size/2f,size/2f,size*.41f,p);p.setColor(0xff147c83);p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeWidth(size*.075f);c.drawCircle(size/2f,size/2f,size*.40f,p);p.setStyle(android.graphics.Paint.Style.FILL);c.drawCircle(size/2f,size/2f,size*.12f,p);
        return bmp;
    }

    public static Drawable createGroupPin(Context ctx, int count) {
        return cached(ctx,key(ctx,"group",count,null),()->groupBitmap(ctx,count));
    }
    private static Bitmap groupBitmap(Context ctx,int count){
        View view = LayoutInflater.from(ctx).inflate(R.layout.view_map_marker, null, false);
        TextView number = view.findViewById(R.id.tvMarkerIndex);
        number.setText("×" + count);
        number.setVisibility(View.VISIBLE);
        view.findViewById(R.id.ivMarkerPhoto).setVisibility(View.GONE);
        view.findViewById(R.id.tvMarkerLabel).setVisibility(View.GONE);
        return viewToBitmap(view);
    }

    public static Drawable createPhotoPin(Context ctx, Bitmap photo, String label, int fallbackIndex) {
        View view = LayoutInflater.from(ctx).inflate(R.layout.view_map_marker, null, false);
        ShapeableImageView iv = view.findViewById(R.id.ivMarkerPhoto);
        TextView tvIdx = view.findViewById(R.id.tvMarkerIndex);
        TextView tvLabel = view.findViewById(R.id.tvMarkerLabel);

        if (photo != null) {
            iv.setVisibility(View.VISIBLE);
            iv.setImageBitmap(photo);
            tvIdx.setVisibility(View.GONE);
        } else {
            iv.setVisibility(View.GONE);
            tvIdx.setVisibility(View.VISIBLE);
            tvIdx.setText(String.valueOf(fallbackIndex));
        }
        tvLabel.setText(FormatUtils.safeText(label, "Điểm #" + fallbackIndex));

        return new BitmapDrawable(ctx.getResources(),viewToBitmap(view));
    }

    private static Bitmap viewToBitmap(View view) {
        int spec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        view.measure(spec, spec);
        int w = Math.max(1, view.getMeasuredWidth());
        int h = Math.max(1, view.getMeasuredHeight());
        view.layout(0, 0, w, h);

        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        view.draw(canvas);
        return bmp;
    }
}
