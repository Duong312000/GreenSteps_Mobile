package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import com.greensteps.mobile.R;

/** Calm, lightweight native compass rose. No needle if no usable sensor heading. */
public final class CompassRoseView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path needle=new Path();
    private static final android.graphics.Typeface CARDINAL_TYPE=android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
    private static final int[] LABELS={R.string.compass_north_short,R.string.compass_east_short,R.string.compass_south_short,R.string.compass_west_short};
    private double heading=Double.NaN;
    public CompassRoseView(Context context,@Nullable AttributeSet attrs){super(context,attrs);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
    public void setHeading(double value){heading=CompassMath.normalize(value);invalidate();}
    private float dp(float v){return v*getResources().getDisplayMetrics().density;}
    private float x(float cx,float r,double angle){return cx+(float)Math.sin(Math.toRadians(angle))*r;}
    private float y(float cy,float r,double angle){return cy-(float)Math.cos(Math.toRadians(angle))*r;}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(getWidth(),getHeight())*.43f;if(r<=0)return;
        boolean active=Double.isFinite(heading);double offset=active?-heading:0;
        int primary=getContext().getColor(R.color.gs_primary),subtle=getContext().getColor(R.color.gs_text_secondary),border=getContext().getColor(R.color.gs_border_hairline);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(border);canvas.drawCircle(cx,cy,r,paint);canvas.drawCircle(cx,cy,r*.66f,paint);
        for(int angle=0;angle<360;angle+=5){boolean major=angle%45==0,medium=angle%15==0;float inner=r*(major?.87f:medium?.91f:.95f);double a=angle+offset;
            paint.setColor(major?primary:border);paint.setStrokeWidth(dp(major?2:1));canvas.drawLine(x(cx,r,a),y(cy,r,a),x(cx,inner,a),y(cy,inner,a),paint);}
        paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(15));paint.setTypeface(CARDINAL_TYPE);
        for(int i=0;i<4;i++){double angle=i*90+offset;paint.setColor(i==0&&active?primary:subtle);canvas.drawText(getContext().getString(LABELS[i]),x(cx,r*.76f,angle),y(cy,r*.76f,angle)-(paint.ascent()+paint.descent())/2,paint);}
        if(!active)return;
        canvas.save();canvas.rotate((float)-heading,cx,cy);
        needle.reset();needle.moveTo(cx,cy-r*.55f);needle.lineTo(cx+r*.12f,cy);needle.lineTo(cx,cy+r*.045f);needle.lineTo(cx-r*.12f,cy);needle.close();paint.setColor(primary);canvas.drawPath(needle,paint);
        needle.reset();needle.moveTo(cx,cy+r*.55f);needle.lineTo(cx+r*.12f,cy);needle.lineTo(cx,cy-r*.045f);needle.lineTo(cx-r*.12f,cy);needle.close();paint.setColor(border);canvas.drawPath(needle,paint);canvas.restore();
        paint.setColor(primary);canvas.drawCircle(cx,cy,dp(4),paint);needle.reset();needle.moveTo(cx,cy-r-dp(9));needle.lineTo(cx-dp(5),cy-r-dp(2));needle.lineTo(cx+dp(5),cy-r-dp(2));needle.close();canvas.drawPath(needle,paint);
    }
}