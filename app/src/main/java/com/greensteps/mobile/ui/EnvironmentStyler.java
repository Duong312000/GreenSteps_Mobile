package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.chip.Chip;
import com.greensteps.mobile.R;
import java.util.WeakHashMap;

/** Applies a landscape identity to UI chrome, never replacing content photos or semantic statuses. */
public final class EnvironmentStyler implements Application.ActivityLifecycleCallbacks {
    private static final int[] CHECKED={android.R.attr.state_checked};
    private static final int[] DISABLED={-android.R.attr.state_enabled};
    private static final int[] DEFAULT={};
    private final WeakHashMap<Activity,Session> sessions=new WeakHashMap<>();
    @Override public void onActivityCreated(@NonNull Activity a,@Nullable Bundle state){
        // These are intentionally isolated photo/custom transparency surfaces.
        if(a instanceof AuthActivity || a instanceof SplashActivity || a instanceof ForgotPasswordActivity)return;
        Session session=new Session(a);sessions.put(a,session);session.attach();
    }
    @Override public void onActivityResumed(@NonNull Activity a){Session s=sessions.get(a);if(s!=null)s.resume();}
    @Override public void onActivityPaused(@NonNull Activity a){Session s=sessions.get(a);if(s!=null)s.pause();}
    @Override public void onActivityDestroyed(@NonNull Activity a){Session s=sessions.remove(a);if(s!=null)s.close();}
    @Override public void onActivityStarted(@NonNull Activity a){}
    @Override public void onActivityStopped(@NonNull Activity a){}
    @Override public void onActivitySaveInstanceState(@NonNull Activity a,@NonNull Bundle b){}

    private static final class Session implements SharedPreferences.OnSharedPreferenceChangeListener {
        final Activity activity; final SharedPreferences preferences;
        final EnvironmentControls controls;
        final WeakHashMap<CinematicButton,ColorStateList> buttons=new WeakHashMap<>();
        final WeakHashMap<CinematicButton,Boolean> secondaryButtons=new WeakHashMap<>();
        final WeakHashMap<com.google.android.material.button.MaterialButton,Boolean> contextualOutlines=new WeakHashMap<>();
        final WeakHashMap<Chip,ColorStateList> chips=new WeakHashMap<>();
        final WeakHashMap<BottomNavigationView,Boolean> navs=new WeakHashMap<>();
        final WeakHashMap<View,Integer> surfaces=new WeakHashMap<>();
        final WeakHashMap<View,Drawable> worldSurfaces=new WeakHashMap<>();
        record Panel(Drawable background,float elevation,int left,int top,int right,int bottom,int paddingLeft,int paddingTop,int paddingRight,int paddingBottom){}
        final WeakHashMap<View,Panel> worldPanels=new WeakHashMap<>();
        final WeakHashMap<View,Integer> panelKinds=new WeakHashMap<>();
        final WeakHashMap<View,Integer> catalogCards=new WeakHashMap<>();
        final WeakHashMap<android.widget.ImageView,Boolean> catalogPhotos=new WeakHashMap<>();
        final WeakHashMap<View,Boolean> editorialSurfaces=new WeakHashMap<>();
        final WeakHashMap<View,Integer> engravedPapers=new WeakHashMap<>();
        final WeakHashMap<android.widget.TextView,ColorStateList> worldInks=new WeakHashMap<>();
        final WeakHashMap<RecyclerView,RecyclerView.OnChildAttachStateChangeListener> lists=new WeakHashMap<>();
        final WeakHashMap<CinematicButton,ColorStateList> buttonTints=new WeakHashMap<>();
        final WeakHashMap<Chip,ColorStateList> chipTints=new WeakHashMap<>();
        EnvironmentVisuals.Profile profile,previousProfile;
        android.animation.ValueAnimator paletteAnimation;
        float fraction=1f;
        boolean active; boolean dark; boolean pendingApply;
        final FragmentManager.FragmentLifecycleCallbacks fragments=new FragmentManager.FragmentLifecycleCallbacks(){
            @Override public void onFragmentViewCreated(@NonNull FragmentManager fm,@NonNull Fragment fragment,@NonNull View view,@Nullable Bundle saved){
                view.post(()->{if(active){scan(view,true);scheduleApply();}});
            }
        };
        Session(Activity a){activity=a;preferences=a.getSharedPreferences("display",Context.MODE_PRIVATE);controls=new EnvironmentControls(a);}
        void attach(){if(activity instanceof FragmentActivity)((FragmentActivity)activity).getSupportFragmentManager().registerFragmentLifecycleCallbacks(fragments,true);}
        void resume(){active=true;preferences.registerOnSharedPreferenceChangeListener(this);updateProfile();previousProfile=profile;fraction=1f;View content=activity.findViewById(android.R.id.content);if(content!=null)content.post(()->{if(active){scan(content,true);scheduleApply();}});}
        void pause(){active=false;if(paletteAnimation!=null){paletteAnimation.cancel();paletteAnimation=null;}fraction=1f;preferences.unregisterOnSharedPreferenceChangeListener(this);}
        void close(){pause();controls.clear();if(activity instanceof FragmentActivity)((FragmentActivity)activity).getSupportFragmentManager().unregisterFragmentLifecycleCallbacks(fragments);for(var entry:lists.entrySet())if(entry.getKey()!=null)entry.getKey().removeOnChildAttachStateChangeListener(entry.getValue());lists.clear();buttons.clear();secondaryButtons.clear();contextualOutlines.clear();chips.clear();navs.clear();surfaces.clear();buttonTints.clear();chipTints.clear();worldPanels.clear();panelKinds.clear();worldSurfaces.clear();worldInks.clear();catalogCards.clear();catalogPhotos.clear();editorialSurfaces.clear();engravedPapers.clear();}
        @Override public void onSharedPreferenceChanged(SharedPreferences p,String key){
            if(!active||!"landscape_theme".equals(key))return;
            activity.runOnUiThread(()->{
                if(!active)return;
                EnvironmentVisuals.Profile next=EnvironmentVisuals.profile(EnvironmentVisuals.last(activity));
                if(next==profile)return;
                if(paletteAnimation!=null)paletteAnimation.cancel();
                previousProfile=profile==null?next:profile;
                profile=next;
                View content=activity.findViewById(android.R.id.content);
                if(content==null||!Motion.ambientAllowed(content)){fraction=1;apply();return;}
                fraction=0f;
                paletteAnimation=android.animation.ValueAnimator.ofFloat(0f,1f);
                paletteAnimation.setDuration(700);
                paletteAnimation.setInterpolator(new android.view.animation.DecelerateInterpolator());
                paletteAnimation.addUpdateListener(a->{if(active){fraction=(float)a.getAnimatedValue();scheduleApply();}});
                paletteAnimation.start();
            });
        }
        void scheduleApply(){if(pendingApply)return;View content=activity.findViewById(android.R.id.content);if(content==null)return;pendingApply=true;content.postOnAnimation(()->{pendingApply=false;if(active)apply();});}
        void updateProfile(){profile=EnvironmentVisuals.profile(EnvironmentVisuals.last(activity));dark=(activity.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
        private int color(int id){return ContextCompat.getColor(activity,id);}
        private boolean same(ColorStateList a,ColorStateList b,int[] state){return a!=null&&b!=null&&a.getDefaultColor()==b.getDefaultColor()&&a.getColorForState(state,a.getDefaultColor())==b.getColorForState(state,b.getDefaultColor());}
        private boolean explicitBackdrop(View v){
            int id=v.getId();
            return id==R.id.bundleWorldRoot||id==R.id.homeWorldRoot||id==R.id.communityWorldRoot||id==R.id.itineraryWorldRoot||id==R.id.profileWorldRoot||id==R.id.bookingsWorldRoot||id==R.id.detailWorldRoot||id==R.id.chatWorldRoot;
        }
        private boolean mainChrome(View v){return activity instanceof MainActivity&&v.getParent() instanceof View parent&&parent.getId()==android.R.id.content;}
        private boolean hasBackdrop(View v){
            android.view.ViewParent cursor=v.getParent();
            while(cursor instanceof View ancestor){
                if(worldSurfaces.containsKey(ancestor)&&!mainChrome(ancestor))return true;
                cursor=ancestor.getParent();
            }
            return false;
        }
        private void scan(View v,boolean rootSurface){
            if(v.getId()==R.id.welcome){editorialSurfaces.put(v,false);engravedPapers.put(v,PaperEngraving.INTRO);android.widget.TextView eyebrow=v.findViewById(R.id.plannerIntroEyebrow);if(eyebrow!=null&&!worldInks.containsKey(eyebrow))worldInks.put(eyebrow,eyebrow.getTextColors());return;}
            if(EnvironmentControls.isolated(v))return;
            controls.scan(v);
            if(v instanceof CinematicButton button && !buttons.containsKey(button)){
                ColorStateList tint=button.getBackgroundTintList(), def=ContextCompat.getColorStateList(activity,R.color.gs_button_fill);
                if(button.getStrokeWidth()==0 && same(tint,def,DISABLED) && button.getTextColors().getDefaultColor()==color(R.color.gs_on_primary))buttons.put(button,tint);
            }
            if(v instanceof CinematicButton button&&button.getStrokeWidth()==0&&button.getBackgroundTintList()!=null&&button.getBackgroundTintList().getDefaultColor()==color(R.color.gs_selected))secondaryButtons.put(button,true);
            if(v instanceof com.google.android.material.button.MaterialButton button&&v.getId()==R.id.btnEditTour)contextualOutlines.put(button,true);
            if(v instanceof Chip chip && chip.isCheckable() && !chips.containsKey(chip)){
                ColorStateList tint=chip.getChipBackgroundColor(), def=ContextCompat.getColorStateList(activity,R.color.gs_filter);
                if(same(tint,def,CHECKED))chips.put(chip,tint);
            }
            if(v instanceof BottomNavigationView nav && v.getId()==R.id.bottomNav)navs.put(nav,true);
            boolean scroll=v instanceof ScrollView || v instanceof NestedScrollView;
            Drawable current=v.getBackground();
            boolean special=explicitBackdrop(v); if(v.getId()==R.id.editorialFeed||v.getId()==R.id.homeScroll||v.getId()==R.id.swipeRefresh){v.setBackgroundColor(Color.TRANSPARENT);}
            if(v.getId()==R.id.welcome||v.getId()==R.id.passportCover)editorialSurfaces.put(v,v.getId()==R.id.passportCover);
            if(v.getId()==R.id.passportCover)engravedPapers.put(v,PaperEngraving.PASSPORT);
            else if(v.getId()==R.id.profileBookingPaper)engravedPapers.put(v,PaperEngraving.BOOKING);
            else if(v.getId()==R.id.profileQuickPaper)engravedPapers.put(v,PaperEngraving.QUICK);
            else if(v.getId()==R.id.profileMenuPaper)engravedPapers.put(v,PaperEngraving.MENU);
            else if(v.getId()==R.id.continueLastDraft)engravedPapers.put(v,PaperEngraving.SMALL);
            boolean panel=v.getId()==R.id.catalogContent||v.getId()==R.id.scheduleSheet||v.getId()==R.id.panelPlacePreview||v.getId()==R.id.chat||v.getId()==R.id.detailContentPanel||v.getId()==R.id.detailActionBar||v.getId()==R.id.communityHeaderSurface||v.getId()==R.id.itineraryHeaderSurface||v.getId()==R.id.communityPostSurface||v.getId()==R.id.tripOverviewIntro||v.getId()==R.id.tripExpensesChrome||v.getId()==R.id.catalogFilterSurface||v.getId()==R.id.catalogCountSurface||v.getId()==R.id.catalogSavedActionsSurface;
            if(panel&&!worldPanels.containsKey(v)){
                int l=0,t=0,r=0,b=0;
                if(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams m){l=m.leftMargin;t=m.topMargin;r=m.rightMargin;b=m.bottomMargin;}
                worldPanels.put(v,new Panel(current,v.getElevation(),l,t,r,b,v.getPaddingLeft(),v.getPaddingTop(),v.getPaddingRight(),v.getPaddingBottom()));
            }
            boolean simple=current instanceof ColorDrawable plain&&(plain.getColor()==color(R.color.gs_bg_canvas)||plain.getColor()==color(R.color.gs_bg_primary));
                        if(!panel&&(special||((rootSurface||scroll)&&simple))&&!worldSurfaces.containsKey(v)){
                if(activity instanceof MainActivity&&!mainChrome(v)){
                    if(special||simple)v.setBackgroundColor(Color.TRANSPARENT);
                }else if(special||!hasBackdrop(v))worldSurfaces.put(v,current);
                else if(simple)v.setBackgroundColor(Color.TRANSPARENT);
            }
            if(v.getParent() instanceof RecyclerView && v.findViewById(R.id.ivThumb)!=null && simple)catalogCards.put(v,((ColorDrawable)current).getColor());
            if(v.getId()==R.id.ivThumb&&v instanceof android.widget.ImageView image){
                android.view.ViewParent parent=v.getParent();
                // The full card nests the photo one level deeper than the compact card.
                if(parent instanceof CinematicActionLayout
                        ||(parent instanceof View photoFrame&&photoFrame.getParent() instanceof CinematicActionLayout))
                    catalogPhotos.put(image,true);
            }
            if(v instanceof android.widget.TextView t&&(v.getId()==R.id.tvPrice||v.getId()==R.id.tvBadgeGstc||v.getId()==R.id.tvDetailPrice||v.getId()==R.id.tvDetailBadge||v.getId()==R.id.detailRating||v.getId()==R.id.seeSchedule||v.getId()==R.id.emptyTitle||v.getId()==R.id.catalogNotice||v.getId()==R.id.plannerIntroEyebrow||v.getId()==R.id.passportTitle)&&!worldInks.containsKey(t))worldInks.put(t,t.getTextColors());

            if(v instanceof RecyclerView list){
                if(!lists.containsKey(list)){
                    RecyclerView.OnChildAttachStateChangeListener listener=new RecyclerView.OnChildAttachStateChangeListener(){
                        @Override public void onChildViewAttachedToWindow(@NonNull View child){if(active){scan(child,false);scheduleApply();}}
                        @Override public void onChildViewDetachedFromWindow(@NonNull View child){}
                    };lists.put(list,listener);list.addOnChildAttachStateChangeListener(listener);
                }
            }
            if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
                View child=group.getChildAt(i);scan(child,(rootSurface && group.getId()==android.R.id.content) || scroll);
            }
        }
        void apply(){
            if(profile==null)return;
            EnvironmentVisuals.Profile before=previousProfile==null?profile:previousProfile;
            int accent=ColorUtils.blendARGB(dark?before.accent():before.ink(),dark?profile.accent():profile.ink(),fraction), base=color(R.color.gs_bg_canvas);
            int fromSelection=dark?ColorUtils.blendARGB(color(R.color.gs_surface_subtle),before.ink(),.42f):before.soft();
            int toSelection=dark?ColorUtils.blendARGB(color(R.color.gs_surface_subtle),profile.ink(),.42f):profile.soft();
            int selection=ColorUtils.blendARGB(fromSelection,toSelection,fraction);
            int disabled=color(R.color.gs_surface_subtle), muted=color(R.color.gs_text_muted);
            ColorStateList fill=new ColorStateList(new int[][]{DISABLED,DEFAULT},new int[]{disabled,accent});
            for(var entry:buttons.entrySet()){
                CinematicButton b=entry.getKey();if(b==null)continue;ColorStateList current=b.getBackgroundTintList(), last=buttonTints.get(b);
                if(!same(current,fill,DISABLED)&&(same(current,entry.getValue(),DISABLED)||same(current,last,DISABLED))){b.setBackgroundTintList(fill);buttonTints.put(b,fill);}
            }
            ColorStateList checked=new ColorStateList(new int[][]{CHECKED,DEFAULT},new int[]{selection,color(R.color.gs_surface_subtle)});
            for(var entry:chips.entrySet()){
                Chip chip=entry.getKey();if(chip==null)continue;ColorStateList current=chip.getChipBackgroundColor(),last=chipTints.get(chip);
                if(!same(current,checked,CHECKED)&&(same(current,entry.getValue(),CHECKED)||same(current,last,CHECKED))){chip.setChipBackgroundColor(checked);chipTints.put(chip,checked);}
            }
            EnvironmentVisuals.World prevWorld=EnvironmentVisuals.world(before),world=EnvironmentVisuals.world(profile);
            int editorialPaper=ColorUtils.blendARGB(dark?prevWorld.darkPaper():prevWorld.paper(),dark?world.darkPaper():world.paper(),fraction);
            int editorialOutline=ColorUtils.blendARGB(dark?prevWorld.darkOutline():prevWorld.outline(),dark?world.darkOutline():world.outline(),fraction);
            for(var item:editorialSurfaces.entrySet()){
                View v=item.getKey();if(v==null)continue;
                Drawable drawable=v.getBackground();
                if(drawable instanceof PaperEngraving engraving)drawable=engraving.paper;
                if(item.getValue()&&drawable instanceof android.graphics.drawable.LayerDrawable layers){
                    if(layers.getDrawable(0) instanceof android.graphics.drawable.GradientDrawable sheet){
                        sheet.setColor(editorialPaper);sheet.setStroke(Math.max(1,Math.round(v.getResources().getDisplayMetrics().density)),editorialOutline);
                    }
                    if(layers.getDrawable(1) instanceof android.graphics.drawable.GradientDrawable spine)spine.setColor(accent);
                }else if(drawable instanceof android.graphics.drawable.GradientDrawable intro)intro.setColor(editorialPaper);
            }
            ColorStateList secondaryFill=new ColorStateList(new int[][]{DISABLED,DEFAULT},new int[]{disabled,selection});
            ColorStateList secondaryInk=new ColorStateList(new int[][]{DISABLED,DEFAULT},new int[]{muted,dark?world.text():profile.ink()});
            for(CinematicButton b:secondaryButtons.keySet()){if(b!=null){if(!same(b.getBackgroundTintList(),secondaryFill,DISABLED))b.setBackgroundTintList(secondaryFill);if(!same(b.getTextColors(),secondaryInk,DISABLED)){b.setTextColor(secondaryInk);b.setIconTint(secondaryInk);}}}
            for(var button:contextualOutlines.keySet())if(button!=null){button.setStrokeColor(ColorStateList.valueOf(accent));button.setTextColor(accent);}
            int navColor=ColorUtils.blendARGB(prevWorld.nav(),world.nav(),fraction);
            int navText=ColorUtils.blendARGB(prevWorld.text(),world.text(),fraction),navMuted=ColorUtils.blendARGB(prevWorld.muted(),world.muted(),fraction);
                        int indicator=ColorUtils.blendARGB(prevWorld.indicator(),world.indicator(),fraction);
            if(dark){
                navColor=ColorUtils.blendARGB(prevWorld.darkPaper(),world.darkPaper(),fraction);
                indicator=ColorUtils.blendARGB(prevWorld.darkOutline(),world.darkOutline(),fraction);
                navText=ColorUtils.blendARGB(before.accent(),profile.accent(),fraction);
                navMuted=ColorUtils.blendARGB(0xffe1ece9,profile.accent(),.35f);
            }
            for(BottomNavigationView nav:navs.keySet()){
                if(nav==null)continue;
                if(!(nav.getBackground() instanceof ColorDrawable plain)||plain.getColor()!=navColor)nav.setBackgroundColor(navColor);
                ColorStateList colors=new ColorStateList(new int[][]{CHECKED,DEFAULT},new int[]{navText,navMuted});
                if(!same(nav.getItemIconTintList(),colors,CHECKED)){nav.setItemIconTintList(colors);nav.setItemTextColor(colors);}
                if(nav.getItemActiveIndicatorColor()==null||nav.getItemActiveIndicatorColor().getDefaultColor()!=indicator)nav.setItemActiveIndicatorColor(ColorStateList.valueOf(indicator));
            }
            for(var item:worldPanels.entrySet()){
                View v=item.getKey();if(v==null)continue;Panel state=item.getValue();float dp=v.getResources().getDisplayMetrics().density;
                boolean framed=v.getId()==R.id.catalogContent||v.getId()==R.id.profileActionsPanel||v.getId()==R.id.detailContentPanel;
                EnvironmentVisuals.Composition design=EnvironmentVisuals.composition(profile);
                WorldPanel panel;
                boolean created=!(v.getBackground() instanceof WorldPanel);
                if(v.getBackground() instanceof WorldPanel existing)panel=existing;
                else{
                    panel=new WorldPanel(dp);v.setBackground(panel);v.setElevation(dp*(v.getId()==R.id.tripOverviewIntro?2:framed?5:9));
                }
                if(framed&&created&&v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams m){
                    int side=v.getId()==R.id.catalogContent?Math.round(design.sideMarginDp()*dp):v.getId()==R.id.detailContentPanel?Math.round(7*dp):0;
                    int top=v.getId()==R.id.catalogContent?Math.round(design.topMarginDp()*dp):Math.round(5*dp);
                    m.setMargins(state.left+side,state.top+top,state.right+side,state.bottom+Math.round(9*dp));v.setLayoutParams(m);
                    int inset=v.getId()==R.id.profileActionsPanel?Math.round(11*dp):0;
                    v.setPadding(state.paddingLeft+inset,state.paddingTop+Math.round(9*dp),state.paddingRight+inset,state.paddingBottom+Math.round(9*dp));
                }
                panelKinds.put(v,profile.pattern());
                int id=v.getId();
                boolean taskChrome=id==R.id.tripExpensesChrome||id==R.id.catalogFilterSurface||id==R.id.catalogCountSurface||id==R.id.catalogSavedActionsSurface;
                boolean flat=taskChrome||id==R.id.catalogContent||id==R.id.chat||id==R.id.communityHeaderSurface||id==R.id.itineraryHeaderSurface||id==R.id.communityPostSurface;
                boolean translucent=(flat&&!taskChrome)||id==R.id.profileActionsPanel||id==R.id.detailContentPanel;
                panel.shape(flat?0:12*dp);
                if(translucent||taskChrome)v.setElevation(0);
                int oldPaper=dark?prevWorld.darkPaper():prevWorld.paper(),newPaper=dark?world.darkPaper():world.paper();
                int oldOutline=dark?prevWorld.darkOutline():prevWorld.outline(),newOutline=dark?world.darkOutline():world.outline();
                if(translucent){
                    int alpha=id==R.id.chat?0:id==R.id.catalogContent?(dark?80:24):(id==R.id.communityHeaderSurface||id==R.id.itineraryHeaderSurface)?(dark?233:184):id==R.id.communityPostSurface?(dark?220:143):id==R.id.profileActionsPanel?(dark?212:115):(dark?220:150);
                    oldPaper=ColorUtils.setAlphaComponent(oldPaper,alpha);newPaper=ColorUtils.setAlphaComponent(newPaper,alpha);
                    oldOutline=Color.TRANSPARENT;newOutline=Color.TRANSPARENT;
                }
                if(id==R.id.catalogContent||id==R.id.chat){panel.change(Color.TRANSPARENT,Color.TRANSPARENT);}else if(id==R.id.itineraryHeaderSurface){panel.change(editorialPaper,Color.TRANSPARENT);}else panel.change(ColorUtils.blendARGB(oldPaper,newPaper,fraction),ColorUtils.blendARGB(oldOutline,newOutline,fraction));
            }
            for(var entry:worldSurfaces.entrySet()){
                View v=entry.getKey();if(v==null)continue;
                if(mainChrome(v)&&!explicitBackdrop(v)){v.setBackgroundColor(color(R.color.gs_bg_primary));continue;}
                // Money, identity and map forms use theme paper, not moving artwork behind fields.
                if(activity instanceof BookingCheckoutActivity||activity instanceof BookingResultActivity||activity instanceof SepayPaymentActivity||activity instanceof WalletActivity||activity instanceof AccountSecurityActivity||activity instanceof ScheduleEditorActivity){
                    v.setBackgroundColor(ColorUtils.blendARGB(dark?prevWorld.darkPaper():prevWorld.paper(),dark?world.darkPaper():world.paper(),fraction));continue;
                }
                Drawable d=v.getBackground();EnvironmentWorldDrawable surface;
                if(d instanceof EnvironmentWorldDrawable old)surface=old;
                else {surface=new EnvironmentWorldDrawable(v,dark,false,before);v.setBackground(surface);}
                surface.change(profile,fraction);
            }
            for(var entry:worldInks.entrySet()){
                android.widget.TextView text=entry.getKey();if(text!=null&&text.getCurrentTextColor()!=accent)text.setTextColor(accent);
            }
            for(var entry:catalogCards.entrySet()){
                View v=entry.getKey();if(v!=null){Drawable d=v.getBackground();if(!(d instanceof ColorDrawable)||((ColorDrawable)d).getColor()!=Color.TRANSPARENT)v.setBackgroundColor(Color.TRANSPARENT);}
            }
            EnvironmentTheme photoTheme=EnvironmentVisuals.themeFor(profile);
            for(var photo:catalogPhotos.keySet()){
                if(photo!=null&&photo.getDrawable() instanceof CatalogPhotoPlaceholder placeholder)
                    placeholder.setTheme(photoTheme);
            }
            for(var entry:surfaces.entrySet()){
                View v=entry.getKey();if(v==null||worldSurfaces.containsKey(v)||worldPanels.containsKey(v))continue;Drawable old=v.getBackground();if(!(old instanceof MotifDrawable)&&!(old instanceof ColorDrawable && ((ColorDrawable)old).getColor()==entry.getValue()))continue;
                MotifDrawable motif;
                if(old instanceof MotifDrawable prev){motif=prev;}
                else {motif=new MotifDrawable(base,accent,profile.soft(),profile.pattern(),dark,v.getResources().getDisplayMetrics().density);v.setBackground(motif);}
                motif.change(before.pattern(),profile.pattern(),dark?before.accent():before.ink(),dark?profile.accent():profile.ink(),
                    ColorUtils.blendARGB(before.soft(),profile.soft(),fraction),fraction);
            }
            controls.apply(before,profile,fraction,dark);
            for(var item:engravedPapers.entrySet()){
                View v=item.getKey();if(v==null)continue;
                PaperEngraving paper=PaperEngraving.install(v,item.getValue());
                paper.theme(before.pattern(),profile.pattern(),dark?before.accent():before.ink(),dark?profile.accent():profile.ink(),fraction,dark);
            }
        }
    }

    /** Raised, opaque task surface. Atmospheric animation never sits behind labels or controls. */
    private static final class WorldPanel extends android.graphics.drawable.GradientDrawable {
        final int strokeWidth;int lastFill=0,lastStroke=0;float lastCorner=-1;
        WorldPanel(float dp){
            strokeWidth=Math.max(1,Math.round(dp));
            setCornerRadii(new float[]{11*dp,11*dp,11*dp,11*dp,5*dp,5*dp,5*dp,5*dp});
        }
        void shape(float corner){if(lastCorner!=corner){lastCorner=corner;setCornerRadii(new float[]{corner,corner,corner,corner,corner*.5f,corner*.5f,corner*.5f,corner*.5f});}}
        void change(int fill,int stroke){if(lastFill!=fill){setColor(fill);lastFill=fill;}if(lastStroke!=stroke){setStroke(strokeWidth,stroke);lastStroke=stroke;}}
    }
    /** Edge-only decorative linework, no scrolling animation or bitmap allocation. */
    private static final class MotifDrawable extends Drawable {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG); final Path path=new Path();
        final int base; final boolean dark; final float dp;
        int startAccent,endAccent,soft,startPattern,endPattern;float blend=1f;
        MotifDrawable(int base,int accent,int soft,int pattern,boolean dark,float dp){this.base=base;this.startAccent=this.endAccent=accent;this.soft=soft;this.startPattern=this.endPattern=pattern;this.dark=dark;this.dp=dp;}
        void change(int start,int end,int a,int b,int s,float f){
            if(startPattern==start&&endPattern==end&&startAccent==a&&endAccent==b&&soft==s&&blend==f)return;
            startPattern=start;endPattern=end;startAccent=a;endAccent=b;soft=s;blend=f;invalidateSelf();
        }
        @Override public void draw(@NonNull Canvas canvas){
            int accent=ColorUtils.blendARGB(startAccent,endAccent,blend);
            paint.setStyle(Paint.Style.FILL);paint.setColor(ColorUtils.blendARGB(base,dark?accent:soft,dark?.025f:.12f));canvas.drawRect(getBounds(),paint);
            float w=getBounds().width(), h=getBounds().height();if(w<=0||h<=0)return;
            int save=canvas.save();canvas.translate(getBounds().left,getBounds().top);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp);
            if(startPattern!=endPattern&&blend<1f)drawPattern(canvas,w,h,startPattern,startAccent,1-blend);
            drawPattern(canvas,w,h,endPattern,endAccent,startPattern==endPattern?1f:blend);
            canvas.restoreToCount(save);
        }
        private void drawPattern(Canvas canvas,float w,float h,int pattern,int accent,float alpha){
            paint.setColor(ColorUtils.setAlphaComponent(accent,Math.round((dark?30:32)*alpha)));
            float x=w*.89f,y=Math.min(h*.32f,100*dp),s=Math.min(140*dp,w*.32f);
            for(int i=0;i<5;i++){
                float offset=i*9*dp;path.reset();
                switch(pattern){
                    case 0: path.moveTo(x-s,y+offset);path.cubicTo(x-s*.55f,y+offset-16*dp,x+s*.12f,y+offset+18*dp,x+s,y+offset-4*dp);break;
                    case 1: path.moveTo(x-s,y+offset+s*.36f);path.lineTo(x-s*.35f,y+offset-s*.3f);path.lineTo(x+s*.09f,y+offset+s*.12f);path.lineTo(x+s*.56f,y+offset-s*.18f);path.lineTo(x+s,y+offset+s*.36f);break;
                    case 2: path.moveTo(x-s*.25f,y+offset+s*.48f);path.quadTo(x+s*.25f,y+offset,x+s*.4f,y+offset-s*.38f);path.moveTo(x+s*.04f,y+offset+s*.17f);path.quadTo(x-s*.52f,y+offset-s*.04f,x-s*.35f,y+offset-s*.26f);break;
                    case 3: path.moveTo(x-s,y+offset);path.quadTo(x+s*.15f,y+offset+s*.58f,x+s,y+offset+s*.24f);break;
                    case 4: for(int k=0;k<5;k++){double angle=k*Math.PI*2/5;float cx=x+(float)Math.cos(angle)*(14+i*5)*dp,cy=y+(float)Math.sin(angle)*(14+i*5)*dp;path.addCircle(cx,cy,7*dp,Path.Direction.CW);}break;
                    default:path.moveTo(x-s*.57f,y+offset+s*.23f);path.lineTo(x-s*.57f,y+offset);path.quadTo(x,y+offset-s*.72f,x+s*.57f,y+offset);path.lineTo(x+s*.57f,y+offset+s*.23f);break;
                }canvas.drawPath(path,paint);
            }
        }
        @Override public void setAlpha(int alpha){}
        @Override public void setColorFilter(@Nullable ColorFilter filter){}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
}
