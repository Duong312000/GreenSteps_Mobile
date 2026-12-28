package com.greensteps.mobile.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

/** Stationery-style engraving on paper, never a second translucent world image.
 *  It is behind content, bounded to an edge, and has no animation or bitmap allocation. */
final class PaperEngraving extends LayerDrawable {
    static final int INTRO=0, PASSPORT=1, SMALL=2, QUICK=3, MENU=4, BOOKING=5;
    final Drawable paper;
    private final Ink ink;
    private PaperEngraving(Drawable paper, Ink ink) {
        super(new Drawable[]{paper,ink});
        this.paper=paper;this.ink=ink;setPaddingMode(PADDING_MODE_STACK);
    }
    static PaperEngraving install(View v,int mode) {
        if(v.getBackground() instanceof PaperEngraving existing)return existing;
        Drawable original=v.getBackground();
        if(original==null)original=new ColorDrawable(Color.TRANSPARENT);
        int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();
        PaperEngraving result=new PaperEngraving(original.mutate(),new Ink(v.getResources().getDisplayMetrics().density,mode));
        v.setBackground(result);v.setPadding(l,t,r,b);
        return result;
    }
    void theme(int before,int after,int startInk,int endInk,float mix,boolean dark){
        ink.theme(before,after,startInk,endInk,mix,dark);
    }
    private static final class Ink extends Drawable {
        final float density;final int mode;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        int before=-1,after=-1,startInk,endInk;float mix=-1;boolean dark;
        android.graphics.LinearGradient oldGradient,newGradient;
        Ink(float d,int mode){density=d;this.mode=mode;paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);}
        void theme(int b,int a,int start,int end,float f,boolean dayDark){
            if(before==b&&after==a&&startInk==start&&endInk==end&&mix==f&&dark==dayDark)return;
            before=b;after=a;startInk=start;endInk=end;mix=f;dark=dayDark;
            int strength=mode==PASSPORT?51:mode==INTRO?42:mode==QUICK?28:34;if(dark)strength+=8;
            oldGradient=fade(start,Math.round(strength*(1-f)));newGradient=fade(end,Math.round(strength*(b==a?1:f)));invalidateSelf();
        }
        @Override public void draw(@NonNull Canvas c){
            Rect b=getBounds();if(after<0||b.width()<80*density||b.height()<30*density)return;
            float width,height,left,top;
            switch(mode){
                case INTRO:
                    width=Math.min(b.width()*.38f,125*density);
                    height=Math.min(19*density,b.height()*.19f);
                    left=Math.max(5*density,b.width()-width-113*density);
                    top=b.height()-height-3*density;break;
                case PASSPORT:
                    width=Math.min(b.width()*.28f,103*density);
                    height=Math.min(b.height()*.40f,70*density);
                    left=b.width()-width-9*density;
                    top=Math.min(b.height()*.25f,46*density);break;
                case QUICK:
                    width=Math.min(b.width()*.42f,133*density);
                    height=Math.min(10*density,b.height()*.12f);
                    left=(b.width()-width)*.5f;
                    top=b.height()-height-2*density;break;
                case MENU:
                    width=Math.min(b.width()*.21f,76*density);height=20*density;
                    left=b.width()-width-17*density;top=b.height()-height-3*density;break;
                case BOOKING:
                    width=Math.min(b.width()*.21f,74*density);height=Math.min(b.height()*.29f,19*density);
                    left=b.width()-width-17*density;top=b.height()-height-3*density;break;
                default:
                    width=Math.min(b.width()*.25f,90*density);height=Math.min(b.height()*.28f,20*density);
                    left=b.width()-width-12*density;top=b.height()-height-3*density;break;
            }
            if(width<=0||height<=0||top<0)return;
            int save=c.save();
            c.translate(b.left+left,b.top+top);
            c.clipRect(0,0,width,height);
            c.scale(width/120f,height/80f);
            paint.setStrokeWidth(mode==PASSPORT?.95f:1.15f);
            if(before!=after&&mix<1){paint.setShader(oldGradient);render(c,before,Color.WHITE);}
            paint.setShader(newGradient);render(c,after,Color.WHITE);
            paint.setShader(null);
            c.restoreToCount(save);
        }
        private static android.graphics.LinearGradient fade(int ink,int alpha){
            return new android.graphics.LinearGradient(0,0,120,0,
                new int[]{ColorUtils.setAlphaComponent(ink,0),ColorUtils.setAlphaComponent(ink,alpha),ColorUtils.setAlphaComponent(ink,alpha),ColorUtils.setAlphaComponent(ink,0)},
                new float[]{0,.19f,.86f,1},android.graphics.Shader.TileMode.CLAMP);
        }
        private void stroke(Canvas c){c.drawPath(path,paint);path.reset();}
        private void render(Canvas c,int pattern,int color){
            paint.setColor(color);path.reset();
            switch(pattern){
                case 0: // elegant crest, small ripples on narrow utility panels
                    if(mode==PASSPORT){
                        for(int i=0;i<5;i++){
                            float y=22+i*10;path.moveTo(-8,y+22);
                            path.cubicTo(24,y+24,42,y+11,57,y-1);
                            path.cubicTo(68,y-11,70,y-22,91,y-24);
                            path.cubicTo(105,y-25,111,y-13,126,y-5);stroke(c);
                        }
                        path.moveTo(62,25);path.cubicTo(74,9,93,6,99,18);
                        path.cubicTo(102,24,93,28,89,21);stroke(c);
                    }else{
                        for(int i=0;i<3;i++){
                            float y=20+i*14;
                            path.moveTo(-7,y+16);path.cubicTo(21,y+15,31,y-8,50,y-5);
                            path.cubicTo(72,y-2,78,y+16,100,y+5);
                            path.quadTo(113,y-2,127,y+2);stroke(c);
                        }
                    }
                    break;
                case 1: // summit contours rather than repeating triangles
                    for(int i=0;i<5;i++){
                        float k=i*8;path.moveTo(5,78-k);
                        path.cubicTo(18,71-k,33,65-k,45,48-k);
                        path.lineTo(64,18-k*.28f);path.lineTo(78,41-k*.42f);
                        path.lineTo(94,22-k*.42f);path.lineTo(126,70-k);
                        stroke(c);
                    }
                    break;
                case 2: // an etched fern branch
                    path.moveTo(30,82);path.cubicTo(37,52,73,35,110,5);stroke(c);
                    for(int i=0;i<6;i++){
                        float x=37+i*11,y=69-i*10;
                        path.moveTo(x,y);path.cubicTo(x-14,y-8,x-19,y-18,x-14,y-23);
                        path.cubicTo(x-2,y-23,x+2,y-12,x,y);stroke(c);
                        path.moveTo(x,y);path.cubicTo(x+10,y+5,x+21,y-1,x+24,y-7);
                        path.cubicTo(x+16,y-13,x+7,y-8,x,y);stroke(c);
                    }
                    break;
                case 3: // ripening rice stems, individual grains
                    for(int stem=0;stem<3;stem++){
                        float x=42+stem*21;path.moveTo(x-18,84);
                        path.quadTo(x-4,46,x+5,12+stem*5);stroke(c);
                        for(int i=0;i<5;i++){
                            float y=22+i*8+stem*4,xx=x+2-i*2;
                            path.moveTo(xx,y);path.quadTo(xx-12,y-14,xx-14,y-9);
                            path.quadTo(xx-9,y,xx,y);stroke(c);
                            path.moveTo(xx,y);path.quadTo(xx+12,y-11,xx+15,y-5);
                            path.quadTo(xx+11,y+2,xx,y);stroke(c);
                        }
                    }
                    break;
                case 4: // plum blossom, not circles or confetti
                    flower(c,83,35,21);flower(c,112,67,13);flower(c,46,66,12);
                    path.moveTo(29,82);path.quadTo(57,59,75,46);path.quadTo(99,37,119,15);stroke(c);
                    break;
                default: // folded silk ribbons, fine parallel flowing lines
                    for(int i=0;i<6;i++){
                        float k=i*5.5f;path.moveTo(-7,81-k);
                        path.cubicTo(36,82-k,46,24-k,78,30-k);
                        path.cubicTo(99,34-k,98,9-k,127,3-k);
                        stroke(c);
                    }
                    path.moveTo(60,72);path.cubicTo(81,35,101,64,125,31);stroke(c);
                    break;
            }
        }
        private void flower(Canvas c,float x,float y,float r){
            int save=c.save();c.translate(x,y);
            for(int i=0;i<5;i++){c.save();c.rotate(i*72);
                path.moveTo(0,0);path.cubicTo(-r*.65f,-r*.35f,-r*.48f,-r,0,-r);
                path.cubicTo(r*.48f,-r,r*.65f,-r*.35f,0,0);stroke(c);c.restore();}
            c.drawCircle(0,0,r*.15f,paint);c.restoreToCount(save);
        }
        @Override public void setAlpha(int a){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}