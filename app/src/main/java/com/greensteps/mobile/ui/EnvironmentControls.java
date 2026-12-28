package com.greensteps.mobile.ui;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioButton;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.CompoundButtonCompat;
import androidx.core.widget.ImageViewCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;
import com.greensteps.mobile.R;
import java.util.WeakHashMap;

/** A shared component palette for app UI. Photographs, the hero banner and semantic colors are not theme roles. */
final class EnvironmentControls {
    private static final int[] CHECKED={android.R.attr.state_checked}, DISABLED={-android.R.attr.state_enabled}, FOCUSED={android.R.attr.state_focused}, DEFAULT={};
    private static final int NONE=0,ACCENT=1,SOFT=2,PAPER=3,SUBTLE=4,OUTLINE=5;
    private record ButtonRole(int fill,int ink,int stroke,int icon,boolean whiteText){}
    private record SurfaceRole(int fill,Drawable drawable){}
    private record CardRole(int fill,int stroke){}
    private record FieldRole(GradientDrawable focused,GradientDrawable idle){}
    private final Activity a;
    private final WeakHashMap<MaterialButton,ButtonRole> buttons=new WeakHashMap<>();
    private final WeakHashMap<Chip,Boolean> filters=new WeakHashMap<>();
    private final WeakHashMap<TextView,Integer> accents=new WeakHashMap<>();
    private final WeakHashMap<TextView,Integer> lastInk=new WeakHashMap<>();
    private final WeakHashMap<View,SurfaceRole> surfaces=new WeakHashMap<>();
    private final WeakHashMap<MaterialCardView,CardRole> cards=new WeakHashMap<>();
    private final WeakHashMap<MaterialSwitch,Boolean> switches=new WeakHashMap<>();
    private final WeakHashMap<android.widget.CompoundButton,Boolean> checks=new WeakHashMap<>();
    private final WeakHashMap<ImageView,Integer> icons=new WeakHashMap<>();
    private final WeakHashMap<EditText,FieldRole> fields=new WeakHashMap<>();
    private final WeakHashMap<TextInputLayout,Boolean> inputs=new WeakHashMap<>();
    private final WeakHashMap<TrailView,Boolean> trails=new WeakHashMap<>();
    private final WeakHashMap<TextView,Boolean> compoundIcons=new WeakHashMap<>(),photoChecks=new WeakHashMap<>();
    EnvironmentControls(Activity a){this.a=a;}
    void clear(){buttons.clear();filters.clear();accents.clear();lastInk.clear();surfaces.clear();cards.clear();switches.clear();checks.clear();icons.clear();fields.clear();inputs.clear();trails.clear();compoundIcons.clear();photoChecks.clear();}
    private int color(int id){return ContextCompat.getColor(a,id);}
    private int role(ColorStateList list){return list==null?NONE:role(list.getDefaultColor());}
    private int role(int c){
        if(c==color(R.color.gs_primary)||c==color(R.color.gs_primary_dark)||c==color(R.color.gs_accent_emerald))return ACCENT;
        if(c==color(R.color.gs_selected)||c==color(R.color.gs_mint_surface)||c==color(R.color.gs_accent_mint_bg))return SOFT;
        if(c==color(R.color.gs_bg_primary))return PAPER;
        if(c==color(R.color.gs_bg_canvas)||c==color(R.color.gs_surface_subtle))return SUBTLE;
        if(c==color(R.color.gs_border_hairline))return OUTLINE;
        return NONE;
    }
    private String name(View v){try{return v.getResources().getResourceEntryName(v.getId()).toLowerCase(java.util.Locale.ROOT);}catch(Exception e){return "";}}
    static boolean isolated(View v){
        View x=v;while(x!=null){int id=x.getId();if(id==R.id.lobbySection||id==R.id.welcome)return true;android.view.ViewParent p=x.getParent();x=p instanceof View?(View)p:null;}return false;
    }
    private boolean semantic(View v){String n=name(v);return n.contains("status")||n.contains("error")||n.contains("warning")||n.contains("verified")||n.contains("pending")||n.contains("success")||n.contains("badge")||n.contains("discount")||n.contains("heart")||n.contains("favorite")||n.contains("logo")||n.contains("avatar")||n.contains("photo");}
    void scan(View v){
        if(isolated(v))return;
        if(v instanceof ImageView icon&&(v.getId()==R.id.heart||v.getId()==R.id.btnFavorite)){icons.put(icon,ACCENT);return;}
        if(v instanceof TrailView trail)trails.put(trail,true);
        if(v instanceof TextView t){int id=v.getId();if(id==R.id.tvRating||id==R.id.detailRating||id==R.id.btnCommNewPost||id==R.id.refine)compoundIcons.put(t,true);if(id==R.id.tripCheck0||id==R.id.tripCheck1||id==R.id.tripCheck2||id==R.id.tripCheck3)photoChecks.put(t,true);}
        if(semantic(v))return;
        if(v instanceof MaterialButton b&&!buttons.containsKey(b)){
            int fill=role(b.getBackgroundTintList()),ink=role(b.getTextColors()),stroke=role(b.getStrokeColor()),icon=role(b.getIconTint());
            boolean white=b.getTextColors().getDefaultColor()==color(R.color.gs_white)||b.getTextColors().getDefaultColor()==color(R.color.gs_on_primary);
            if(fill!=NONE||ink==ACCENT||stroke==ACCENT||stroke==OUTLINE||icon==ACCENT)buttons.put(b,new ButtonRole(fill,ink,stroke,icon,white));
        }
        if(v instanceof Chip chip&&chip.isCheckable()&&!filters.containsKey(chip)){
            ColorStateList tint=chip.getChipBackgroundColor();ColorStateList defaults=ContextCompat.getColorStateList(a,R.color.gs_filter);
            if(tint!=null&&(role(tint)!=NONE||defaults!=null&&tint.getColorForState(CHECKED,tint.getDefaultColor())==defaults.getColorForState(CHECKED,defaults.getDefaultColor())))filters.put(chip,true);
        }
        if(v instanceof MaterialSwitch sw)switches.put(sw,true);
        else if(v instanceof CheckBox||v instanceof RadioButton)checks.put((android.widget.CompoundButton)v,true);
        if(v instanceof TextInputLayout input&&input.getBoxBackgroundMode()!=TextInputLayout.BOX_BACKGROUND_NONE)inputs.put(input,true);
        if(v instanceof TextView text&&!(v instanceof MaterialButton)&&!(v instanceof Chip)&&!(v instanceof EditText)&&!(v instanceof android.widget.CompoundButton)&&!accents.containsKey(text)&&role(text.getTextColors())==ACCENT)accents.put(text,text.getCurrentTextColor());
        if(v instanceof ImageView image&&!icons.containsKey(image)&&role(ImageViewCompat.getImageTintList(image))==ACCENT)icons.put(image,ACCENT);
        if(v instanceof MaterialCardView card&&!cards.containsKey(card)){
            int fill=role(card.getCardBackgroundColor()),stroke=role(card.getStrokeColor());if(fill!=NONE||stroke!=NONE)cards.put(card,new CardRole(fill,stroke));
        }
        if(v instanceof EditText edit&&edit.getBackground() instanceof StateListDrawable&&!fields.containsKey(edit)){
            GradientDrawable focused=new GradientDrawable(),idle=new GradientDrawable();float radius=edit.getResources().getDimension(R.dimen.gs_radius_container);focused.setCornerRadius(radius);idle.setCornerRadius(radius);
            int l=edit.getPaddingLeft(),t=edit.getPaddingTop(),r=edit.getPaddingRight(),b=edit.getPaddingBottom();StateListDrawable selector=new StateListDrawable();selector.addState(FOCUSED,focused);selector.addState(DEFAULT,idle);edit.setBackground(selector);edit.setPadding(l,t,r,b);fields.put(edit,new FieldRole(focused,idle));
        }
        if(!worldLayer(v)&&!(v instanceof MaterialButton)&&!(v instanceof MaterialCardView)&&!(v instanceof Chip)&&!(v instanceof EditText)&&!surfaces.containsKey(v)){
            Drawable d=v.getBackground();int fill=NONE;
            if(d instanceof GradientDrawable g)fill=role(g.getColor());else if(d instanceof ColorDrawable c)fill=role(c.getColor());
            if(fill!=NONE&&fill!=ACCENT){Drawable owned=d.mutate();if(owned!=d)v.setBackground(owned);surfaces.put(v,new SurfaceRole(fill,owned));}
        }
    }
    private boolean worldLayer(View v){
        int id=v.getId();
        if(id==R.id.homeWorldRoot||id==R.id.communityWorldRoot||id==R.id.itineraryWorldRoot||id==R.id.profileWorldRoot||id==R.id.bookingsWorldRoot||id==R.id.detailWorldRoot||id==R.id.chatWorldRoot||id==R.id.worldViewport||id==R.id.fragmentContainer||id==R.id.editorialFeed||id==R.id.homeScroll||id==R.id.swipeRefresh||id==R.id.catalogContent||id==R.id.chat)return true;
        if(v.getParent() instanceof View parent&&parent.getId()==android.R.id.content)return true;
        return v.getParent() instanceof androidx.recyclerview.widget.RecyclerView&&v.findViewById(R.id.ivThumb)!=null;
    }
    private int value(int role,EnvironmentVisuals.Profile p,boolean dark){
        EnvironmentVisuals.World world=EnvironmentVisuals.world(p);
        return switch(role){case ACCENT->dark?p.accent():p.ink();case SOFT->dark?ColorUtils.blendARGB(world.darkPaper(),p.ink(),.42f):p.soft();case PAPER->dark?world.darkPaper():world.paper();case SUBTLE->dark?ColorUtils.blendARGB(world.darkPaper(),world.darkOutline(),.25f):ColorUtils.blendARGB(world.paper(),world.indicator(),.25f);case OUTLINE->dark?world.darkOutline():world.outline();default->0;};
    }
    private int blend(int role,EnvironmentVisuals.Profile old,EnvironmentVisuals.Profile p,float f,boolean dark){return ColorUtils.blendARGB(value(role,old,dark),value(role,p,dark),f);}
    private static int textOn(int fill){return ColorUtils.calculateContrast(Color.WHITE,fill)>=4.5?Color.WHITE:0xff17281f;}
    private static ColorStateList states(int inactive,int active,int normal){return new ColorStateList(new int[][]{DISABLED,CHECKED,DEFAULT},new int[]{inactive,active,normal});}
    private static void set(TextView t,int color){if(t.getTextColors().getDefaultColor()!=color)t.setTextColor(color);}
    void apply(EnvironmentVisuals.Profile old,EnvironmentVisuals.Profile p,float f,boolean dark){
        int accent=blend(ACCENT,old,p,f,dark),soft=blend(SOFT,old,p,f,dark),paper=blend(PAPER,old,p,f,dark),subtle=blend(SUBTLE,old,p,f,dark),outline=blend(OUTLINE,old,p,f,dark);
        int body=dark?0xffe8eee9:0xff202d26,disabledText=dark?0xffaebbb1:0xff68675b;
        for(var e:surfaces.entrySet()){View v=e.getKey();if(v==null)continue;SurfaceRole role=e.getValue();if(v.getBackground()!=role.drawable()||worldLayer(v))continue;if(role.drawable() instanceof ColorDrawable transparent&&Color.alpha(transparent.getColor())==0)continue;int fill=blend(role.fill(),old,p,f,dark);
            if(role.drawable() instanceof GradientDrawable d)d.setColor(fill);else if(role.drawable() instanceof ColorDrawable d)d.setColor(fill);
        }
        for(var e:cards.entrySet()){MaterialCardView c=e.getKey();if(c==null)continue;CardRole role=e.getValue();if(role.fill()!=NONE)c.setCardBackgroundColor(blend(role.fill(),old,p,f,dark));if(role.stroke()!=NONE&&c.getStrokeWidth()>0)c.setStrokeColor(blend(role.stroke(),old,p,f,dark));}
        for(var e:buttons.entrySet()){MaterialButton b=e.getKey();if(b==null)continue;ButtonRole r=e.getValue();
            if(r.fill()!=NONE){int fill=blend(r.fill(),old,p,f,dark);b.setBackgroundTintList(states(subtle,fill,fill));if(r.whiteText()&&r.fill()==ACCENT)b.setTextColor(states(disabledText,textOn(fill),textOn(fill)));}
            if(r.ink()==ACCENT)b.setTextColor(states(disabledText,accent,accent));if(r.stroke()!=NONE&&b.getStrokeWidth()>0)b.setStrokeColor(ColorStateList.valueOf(blend(r.stroke(),old,p,f,dark)));if(r.icon()==ACCENT)b.setIconTint(states(disabledText,accent,accent));
        }
        for(Chip chip:filters.keySet()){if(chip==null)continue;chip.setChipBackgroundColor(states(subtle,soft,paper));chip.setTextColor(states(disabledText,accent,body));if(chip.getChipStrokeWidth()>0)chip.setChipStrokeColor(states(outline,accent,outline));chip.setCheckedIconTint(ColorStateList.valueOf(accent));}
        for(MaterialSwitch sw:switches.keySet())if(sw!=null){sw.setTrackTintList(states(subtle,accent,outline));sw.setThumbTintList(states(outline,textOn(accent),dark?0xffd5ddd6:Color.WHITE));}
        for(android.widget.CompoundButton b:checks.keySet())if(b!=null)CompoundButtonCompat.setButtonTintList(b,states(disabledText,accent,outline));
        for(var e:accents.entrySet()){TextView text=e.getKey();if(text==null)continue;Integer last=lastInk.get(text);int now=text.getCurrentTextColor();if(now==e.getValue()||last!=null&&now==last||now==accent){set(text,accent);lastInk.put(text,accent);}}
        for(ImageView icon:icons.keySet())if(icon!=null)ImageViewCompat.setImageTintList(icon,ColorStateList.valueOf(accent));
        for(TrailView trail:trails.keySet())if(trail!=null)trail.setPalette(accent,soft);
        for(TextView t:compoundIcons.keySet())if(t!=null)t.setCompoundDrawableTintList(ColorStateList.valueOf(accent));
        for(TextView t:photoChecks.keySet())if(t!=null){t.setBackgroundTintList(ColorStateList.valueOf(soft));t.setTextColor(dark?0xffe8eee9:accent);}
        for(var e:fields.entrySet()){EditText edit=e.getKey();if(edit==null)continue;FieldRole r=e.getValue();float d=edit.getResources().getDisplayMetrics().density;r.focused().setColor(paper);r.focused().setStroke(Math.max(1,Math.round(d*2)),accent);r.idle().setColor(paper);r.idle().setStroke(Math.max(1,Math.round(d)),outline);}
        for(TextInputLayout i:inputs.keySet())if(i!=null){i.setBoxStrokeColorStateList(new ColorStateList(new int[][]{DISABLED,FOCUSED,DEFAULT},new int[]{outline,accent,outline}));i.setHintTextColor(new ColorStateList(new int[][]{FOCUSED,DEFAULT},new int[]{accent,disabledText}));}
    }
}