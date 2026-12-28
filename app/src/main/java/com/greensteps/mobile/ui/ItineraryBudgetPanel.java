package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.ItineraryCostPreview;
import com.greensteps.mobile.util.FormatUtils;
import java.util.List;
import java.util.function.IntConsumer;

/** A local trip budget, distinctly separated from estimated partner deposit. */
final class ItineraryBudgetPanel {
    private ItineraryBudgetPanel(){}
    static void show(Context c,String title,String destination,int days,List<ItineraryCostPreview.Line> lines,IntConsumer officialQuote){
        ScrollView scroll=new ScrollView(c);LinearLayout root=new LinearLayout(c);root.setOrientation(LinearLayout.VERTICAL);
        int pad=dp(c,16);root.setPadding(pad,pad,pad,pad);scroll.addView(root);
        heading(root,title+"\n"+destination+" \u00b7 "+days+" ng\u00e0y",18);
        note(root,"D\u1ef1 to\u00e1n t\u1ea1m t\u00ednh tr\u00ean m\u00e1y. Ch\u01b0a gi\u1eef ch\u1ed7, ch\u01b0a thanh to\u00e1n.");
        LinearLayout guestsRow=new LinearLayout(c);guestsRow.setGravity(Gravity.CENTER_VERTICAL);root.addView(guestsRow);
        MaterialButton minus=new MaterialButton(c);minus.setText("\u2212");guestsRow.addView(minus,new LinearLayout.LayoutParams(dp(c,52),dp(c,48)));
        TextView count=new TextView(c);count.setGravity(Gravity.CENTER);count.setTextSize(16);guestsRow.addView(count,new LinearLayout.LayoutParams(0,dp(c,48),1));
        MaterialButton plus=new MaterialButton(c);plus.setText("+");guestsRow.addView(plus,new LinearLayout.LayoutParams(dp(c,52),dp(c,48)));
        LinearLayout body=new LinearLayout(c);body.setOrientation(LinearLayout.VERTICAL);root.addView(body);
        int[] guests={1};
        Runnable render=()->{
            body.removeAllViews();count.setText(guests[0]+" kh\u00e1ch");minus.setEnabled(guests[0]>1);plus.setEnabled(guests[0]<20);
            var e=ItineraryCostPreview.calculate(lines,guests[0]);
            heading(body,"01  NG\u00c2N S\u00c1CH CHUY\u1ebeN \u0110I",14);
            row(body,"D\u1ecbch v\u1ee5 \u0111\u1ed1i t\u00e1c (t\u1ea1m t\u00ednh)",e.partnerCost(),false);
            row(body,"Chi ph\u00ed t\u1ef1 t\u00fac",e.subtotal()-e.partnerCost(),false);
            row(body,"\u01afu \u0111\u00e3i d\u1ef1 ki\u1ebfn",-e.discount(),false);
            row(body,"VAT d\u1ef1 ki\u1ebfn (8%)",e.vat(),false);
            row(body,"T\u1ed5ng ng\u00e2n s\u00e1ch d\u1ef1 ki\u1ebfn",e.total(),true);
            heading(body,"02  THANH TO\u00c1N QUA \u1ee8NG D\u1ee4NG",14);
            row(body,"Chi ph\u00ed \u0111\u1ed1i t\u00e1c d\u1ef1 ki\u1ebfn",e.partnerCost(),false);
            row(body,"C\u1ecdc h\u00f4m nay (\u01b0\u1edbc t\u00ednh 30%)",e.deposit(),true);
            row(body,"Ph\u1ea7n d\u1ecbch v\u1ee5 c\u00f2n l\u1ea1i (tr\u01b0\u1edbc thu\u1ebf/\u01b0u \u0111\u00e3i)",e.partnerCost()-e.deposit(),false);
            note(body,"Ch\u01b0a thanh to\u00e1n g\u1ed9p nhi\u1ec1u \u0111\u1ed1i t\u00e1c. \u0110\u1eb7t ri\u00eang t\u1eebng d\u1ecbch v\u1ee5 \u0111\u1ec3 x\u00e1c minh gi\u00e1 v\u00e0 ch\u1ed7. Ti\u1ec1n c\u1ecdc ch\u1ec9 t\u00ednh tr\u00ean d\u1ecbch v\u1ee5 \u0111\u1ed1i t\u00e1c. Chi ph\u00ed t\u1ef1 t\u00fac kh\u00f4ng thu qua app. S\u1ed1 ti\u1ec1n ch\u00ednh th\u1ee9c c\u1ea7n b\u00e1o gi\u00e1 t\u1eeb m\u00e1y ch\u1ee7.");
            heading(body,"CHI TI\u1ebeT T\u1eeaNG \u0110I\u1ec2M",14);
            for(var line:lines){
                String label=line.title()+"\n"+(line.partner()?"\u0110\u1ed1i t\u00e1c theo b\u1ea3n nh\u00e1p":"T\u1ef1 t\u00fac")+(line.shared()?" \u00b7 Chi ph\u00ed chung":" \u00b7 Theo kh\u00e1ch");
                row(body,label,line.cost(guests[0])==0?"0 \u0111 / ch\u01b0a x\u00e1c minh":FormatUtils.money(line.cost(guests[0])),false);
            }
            note(body,"\u0110i\u1ec3m 0 \u0111 c\u00f3 th\u1ec3 mi\u1ec5n ph\u00ed ho\u1eb7c ch\u01b0a nh\u1eadp gi\u00e1; h\u00e3y x\u00e1c minh tr\u01b0\u1edbc khi \u0111i.");
        };
        minus.setOnClickListener(v->{if(guests[0]>1){guests[0]--;render.run();}});plus.setOnClickListener(v->{if(guests[0]<20){guests[0]++;render.run();}});render.run();
        var dialog=new MaterialAlertDialogBuilder(c).setTitle("Chi ph\u00ed & \u0111\u1eb7t c\u1ecdc").setView(scroll).setNegativeButton("Quay l\u1ea1i",null)
                ;if(officialQuote!=null)dialog.setPositiveButton("\u0110\u1eb7t ri\u00eang d\u1ecbch v\u1ee5",(d,w)->officialQuote.accept(guests[0]));dialog.show();
    }
    private static void heading(LinearLayout p,String label,int size){TextView t=new TextView(p.getContext());t.setText(label);t.setTextSize(size);t.setTypeface(null,Typeface.BOLD);t.setTextColor(androidx.core.content.ContextCompat.getColor(p.getContext(),R.color.gs_text_primary));t.setPadding(0,dp(p.getContext(),14),0,dp(p.getContext(),8));p.addView(t);}
    private static void note(LinearLayout p,String label){TextView t=new TextView(p.getContext());t.setText(label);t.setTextSize(13);t.setTextColor(androidx.core.content.ContextCompat.getColor(p.getContext(),R.color.gs_text_secondary));t.setPadding(0,dp(p.getContext(),6),0,dp(p.getContext(),12));p.addView(t);}
    private static void row(LinearLayout p,String label,long value,boolean bold){row(p,label,value<0?"\u2212"+FormatUtils.money(-value):FormatUtils.money(value),bold);}
    private static void row(LinearLayout p,String label,String value,boolean bold){Context c=p.getContext();LinearLayout line=new LinearLayout(c);line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(0,dp(c,8),0,dp(c,8));TextView a=new TextView(c);a.setText(label);line.addView(a,new LinearLayout.LayoutParams(0,-2,1));TextView b=new TextView(c);b.setText(value);b.setGravity(Gravity.END);b.setPadding(dp(c,8),0,0,0);if(bold){a.setTypeface(null,Typeface.BOLD);b.setTypeface(null,Typeface.BOLD);b.setTextColor(androidx.core.content.ContextCompat.getColor(c,R.color.gs_primary));}line.addView(b,new LinearLayout.LayoutParams(-2,-2));p.addView(line);}
    private static int dp(Context c,int v){return Math.round(v*c.getResources().getDisplayMetrics().density);}
}
