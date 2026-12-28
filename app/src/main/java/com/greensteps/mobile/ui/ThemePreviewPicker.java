package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;

/** Preview actual theme artwork and palette without altering the current theme until the user picks. */
final class ThemePreviewPicker {
    private ThemePreviewPicker(){}
    static int columns(int widthDp,float fontScale){return widthDp<360||fontScale>=1.3f?1:2;}
    private static int dp(Context c,float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    private static TextView text(Context c,String label,float size,int colour,boolean bold){TextView t=new TextView(c);t.setText(label);t.setTextSize(size);t.setTextColor(colour);if(bold)t.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);return t;}
    static void show(Context c,Runnable selected){
        EnvironmentTheme active=EnvironmentVisuals.last(c);boolean automatic=EnvironmentVisuals.autoEnabled(c);
        android.content.res.Configuration config=c.getResources().getConfiguration();boolean dark=(config.uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        EnvironmentVisuals.Profile current=EnvironmentVisuals.profile(active);EnvironmentVisuals.World world=EnvironmentVisuals.world(current);
        int body=dark?0xffe8eee9:0xff202d26,muted=dark?0xffc4cdc7:0xff536052;
        final AlertDialog[] dialog={null};ScrollView scroll=new ScrollView(c);scroll.setFillViewport(false);
        LinearLayout all=new LinearLayout(c);all.setOrientation(LinearLayout.VERTICAL);all.setPadding(dp(c,18),dp(c,4),dp(c,18),dp(c,10));scroll.addView(all,new ScrollView.LayoutParams(-1,-2));
        TextView hint=text(c,"Ch\u1ecdn kh\u00f4ng gian y\u00eau th\u00edch",13,muted,false);hint.setPadding(0,0,0,dp(c,10));all.addView(hint);
        EnvironmentTheme[] themes=EnvironmentVisuals.ORDER;
        int screenDp=config.screenWidthDp>0?config.screenWidthDp:
                Math.round(c.getResources().getDisplayMetrics().widthPixels/c.getResources().getDisplayMetrics().density);
        int columns=columns(screenDp,config.fontScale);
        for(int row=0;row<(themes.length+columns-1)/columns;row++){
            LinearLayout line=new LinearLayout(c);line.setOrientation(LinearLayout.HORIZONTAL);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(c,9);all.addView(line,lp);
            for(int col=0;col<columns;col++){
                int index=row*columns+col;if(index>=themes.length)break;
                EnvironmentTheme theme=themes[index];boolean chosen=!automatic&&active==theme;MaterialCardView tile=tile(c,theme,chosen,dark);
                LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1f);if(col<columns-1)cell.rightMargin=dp(c,8);line.addView(tile,cell);
                tile.setOnClickListener(v->{v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);EnvironmentVisuals.choose(c,theme);selected.run();if(dialog[0]!=null)dialog[0].dismiss();});
            }
        }
        MaterialCardView auto=new MaterialCardView(c);auto.setRadius(dp(c,12));auto.setCardElevation(0);auto.setCardBackgroundColor(dark?world.darkPaper():world.paper());auto.setStrokeColor(automatic?(dark?current.accent():current.ink()):(dark?world.darkOutline():world.outline()));auto.setStrokeWidth(dp(c,automatic?2:1));auto.setClickable(true);auto.setFocusable(true);auto.setCheckable(true);auto.setCheckedIcon(null);auto.setChecked(automatic);auto.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        auto.setContentDescription("T\u1ef1 \u0111\u1ed9ng theo chuy\u1ebfn \u0111i. Thay \u0111\u1ed5i khi b\u1ea1n kh\u00e1m ph\u00e1 \u0111\u1ecba \u0111i\u1ec3m ph\u00f9 h\u1ee3p.");
        LinearLayout copy=new LinearLayout(c);copy.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);copy.setOrientation(LinearLayout.VERTICAL);copy.setGravity(Gravity.CENTER_VERTICAL);copy.setPadding(dp(c,13),dp(c,11),dp(c,13),dp(c,11));
        TextView main=text(c,(automatic?"\u2713  ":"")+"T\u1ef1 \u0111\u1ed9ng theo chuy\u1ebfn \u0111i",14,body,true),sub=text(c,"Thay \u0111\u1ed5i khi b\u1ea1n kh\u00e1m ph\u00e1 \u0111\u1ecba \u0111i\u1ec3m ph\u00f9 h\u1ee3p.",11,muted,false);copy.addView(main);copy.addView(sub);auto.addView(copy);all.addView(auto,new LinearLayout.LayoutParams(-1,-2));auto.setOnClickListener(v->{v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);EnvironmentVisuals.chooseAutomatic(c);selected.run();if(dialog[0]!=null)dialog[0].dismiss();});
        dialog[0]=new MaterialAlertDialogBuilder(c).setTitle("Ch\u1ee7 \u0111\u1ec1").setView(scroll).setNegativeButton("\u0110\u00f3ng",null).show();
    }
    private static MaterialCardView tile(Context c,EnvironmentTheme theme,boolean chosen,boolean dark){
        EnvironmentVisuals.Profile profile=EnvironmentVisuals.profile(theme);EnvironmentVisuals.World world=EnvironmentVisuals.world(profile);int ink=dark?profile.accent():profile.ink();
        MaterialCardView card=new MaterialCardView(c);card.setRadius(dp(c,12));card.setCardElevation(0);card.setCardBackgroundColor(dark?world.darkPaper():world.paper());card.setStrokeColor(chosen?ink:(dark?world.darkOutline():world.outline()));card.setStrokeWidth(dp(c,chosen?2:1));card.setClickable(true);card.setFocusable(true);card.setCheckable(true);card.setCheckedIcon(null);card.setChecked(chosen);card.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);card.setContentDescription(theme.label);
        LinearLayout content=new LinearLayout(c);content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);content.setOrientation(LinearLayout.VERTICAL);card.addView(content,new FrameLayout.LayoutParams(-1,-2));
        FrameLayout artwork=new FrameLayout(c);content.addView(artwork,new LinearLayout.LayoutParams(-1,dp(c,82)));
        ThemeArtwork preview=new ThemeArtwork(c,EnvironmentWorldDrawable.textureResource(profile.pattern()),world.paper());artwork.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        if(chosen){TextView tick=text(c,"\u2713",14,0xffffffff,true);tick.setGravity(Gravity.CENTER);GradientDrawable circle=new GradientDrawable();circle.setColor(profile.ink());circle.setShape(GradientDrawable.OVAL);tick.setBackground(circle);FrameLayout.LayoutParams mark=new FrameLayout.LayoutParams(dp(c,25),dp(c,25),Gravity.TOP|Gravity.END);mark.setMargins(0,dp(c,6),dp(c,6),0);artwork.addView(tick,mark);}
        LinearLayout info=new LinearLayout(c);info.setOrientation(LinearLayout.VERTICAL);info.setPadding(dp(c,10),dp(c,7),dp(c,10),dp(c,9));content.addView(info);
        TextView label=text(c,theme.label,14,ink,true);label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(label);
        LinearLayout palette=new LinearLayout(c);palette.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);palette.setOrientation(LinearLayout.HORIZONTAL);palette.setPadding(0,dp(c,5),0,0);info.addView(palette);
        for(int color:new int[]{profile.ink(),profile.accent(),world.edge(),world.paper()}){View dot=new View(c);GradientDrawable shape=new GradientDrawable();shape.setColor(color);shape.setStroke(dp(c,1),world.outline());shape.setShape(GradientDrawable.OVAL);dot.setBackground(shape);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(c,13),dp(c,13));lp.rightMargin=dp(c,5);palette.addView(dot,lp);}
        return card;
    }
    /** Show the top of the actual background asset so its distinctive motif is represented. */
    static final class ThemeArtwork extends View {
        final Bitmap bitmap;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);final int paper;final Rect src=new Rect();final RectF dst=new RectF();
        ThemeArtwork(Context c,int resource,int paper){super(c);this.paper=paper;BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=2;bitmap=BitmapFactory.decodeResource(getResources(),resource,options);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(@NonNull Canvas canvas){canvas.drawColor(paper);if(bitmap==null||getWidth()==0||getHeight()==0)return;float scale=Math.max(getWidth()/(float)bitmap.getWidth(),getHeight()/(float)bitmap.getHeight());int w=Math.min(bitmap.getWidth(),Math.round(getWidth()/scale)),h=Math.min(bitmap.getHeight(),Math.round(getHeight()/scale));int x=(bitmap.getWidth()-w)/2;src.set(x,0,x+w,h);dst.set(0,0,getWidth(),getHeight());canvas.drawBitmap(bitmap,src,dst,paint);}
    }
}