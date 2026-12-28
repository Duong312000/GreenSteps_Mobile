package com.greensteps.mobile.ui;

import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.domain.AgentActionLogic;
import java.util.*;

/** Explicit native action launcher. AI never supplies an Android class, URL, account, ID or mutation. */
final class AppActionRouter {
    private AppActionRouter(){}
    private static AgentActionLogic.Action decode(ItineraryModels.AppAction raw,boolean selected){
        if(raw==null)return null;Map<String,String> args=new LinkedHashMap<>();
        if(raw.args!=null)for(var pair:raw.args.entrySet()){
            var value=pair.getValue();if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isString())return null;
            args.put(pair.getKey(),value.getAsString());
        }
        return AgentActionLogic.validate(raw.type,raw.mode,raw.requiresConfirmation,args,selected);
    }
    private static String key(AgentActionLogic.Action action){return action.type()+"|"+action.query()+"|"+action.category();}
    private static Set<String> opened(ItineraryModels.AiChatResponse r){if(r.openedAppActions==null)r.openedAppActions=new HashSet<>();return r.openedAppActions;}
    /** Direct, single, non-sensitive command only; compound or ambiguous plans remain explicit. */
    static boolean executeDirect(AppCompatActivity host,ItineraryModels.AiChatResponse reply,String question,TripWorkspace trip,int day){
        if(reply==null||reply.agentPlan==null||reply.appActions==null||reply.appActions.size()!=1||!"ready".equals(reply.agentPlan.status)||
            !Arrays.asList("local","gemini").contains(reply.agentPlan.source)||!host.hasWindowFocus()||!host.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))return false;
        var a=decode(reply.appActions.get(0),trip!=null&&trip.isCurrent(host));
        if(a==null||a.preview()||a.confirm()||!a.type().equals(AgentActionLogic.directTarget(question))||!a.query().isEmpty()||opened(reply).contains(key(a)))return false;
        if(trip!=null&&!trip.isCurrent(host))return false;
        boolean success=launch(host,a,trip,day);if(success)opened(reply).add(key(a));return success;
    }
    static int render(AppCompatActivity host,LinearLayout root,ItineraryModels.AiChatResponse reply,TripWorkspace trip,int day,Runnable preview){
        if(reply==null||reply.appActions==null)return 0;
        Set<String> seen=new HashSet<>();int count=0;String account=account(host);boolean primaryAssigned=false;
        int dp=Math.round(8*host.getResources().getDisplayMetrics().density);LinearLayout card=new LinearLayout(host);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp,dp,dp,dp);card.setBackgroundResource(R.drawable.bg_surface_hairline);
        android.widget.TextView caption=new android.widget.TextView(host);caption.setText("Thao t\u00e1c \u0111\u1ec1 xu\u1ea5t");caption.setTextColor(host.getColor(R.color.gs_primary));caption.setTextSize(12);caption.setTypeface(caption.getTypeface(),android.graphics.Typeface.BOLD);card.addView(caption);
        for(var raw:reply.appActions){
            var action=decode(raw,trip!=null&&trip.isCurrent(host));
            if(action==null||!seen.add(key(action))||action.preview()&&preview==null)continue;
            String label=label(host,action);if(label==null)continue;
            String prefix=reply.appActions.size()>1?(count+1)+". ":"";
            boolean done=opened(reply).contains(key(action));boolean primary=!done&&!primaryAssigned;if(primary)primaryAssigned=true;MaterialButton button=new MaterialButton(host,null,primary?com.google.android.material.R.attr.materialButtonStyle:com.google.android.material.R.attr.materialButtonOutlinedStyle);button.setAllCaps(false);button.setMinHeight(Math.round(48*host.getResources().getDisplayMetrics().density));button.setText(prefix+(opened(reply).contains(key(action))?"\u0110\u00e3 m\u1edf m\u00e0n h\u00ecnh \u00b7 ":"")+label);button.setTag("agent_action_"+action.type());
            button.setOnClickListener(v->{
                if(!current(host,account,trip))return;
                Runnable run=()->{
                    if(!current(host,account,trip))return;
                    if(action.preview()){preview.run();return;}
                    if(launch(host,action,trip,day)){opened(reply).add(key(action));button.setText(prefix+"\u0110\u00e3 m\u1edf m\u00e0n h\u00ecnh \u00b7 "+label);}
                };
                if(action.confirm())new MaterialAlertDialogBuilder(host).setTitle(label+"?").setMessage("Ch\u1ec9 m\u1edf m\u00e0n h\u00ecnh. AI kh\u00f4ng t\u1ef1 thay \u0111\u1ed5i d\u1eef li\u1ec7u hay giao d\u1ecbch.").setNegativeButton("\u1ede l\u1ea1i",null).setPositiveButton("M\u1edf", (d,w)->run.run()).show();else run.run();
            });
            card.addView(button,new LinearLayout.LayoutParams(-1,-2));if(++count>=4)break;
        }
        if(count>0){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp;root.addView(card,p);root.setVisibility(View.VISIBLE);}return count;
    }

    static String account(AppCompatActivity host){SessionManager s=new SessionManager(host);return s.isLoggedIn()?"account:"+s.getUserId():"guest";}
    private static boolean current(AppCompatActivity host,String account,TripWorkspace trip){
        boolean ok=!host.isDestroyed()&&!host.isFinishing()&&account.equals(account(host))&&(trip==null||trip.isCurrent(host));
        if(!ok&&!host.isDestroyed()&&!host.isFinishing())Toast.makeText(host,"Phi\u00ean ho\u1eb7c quy\u1ec1n truy c\u1eadp \u0111\u00e3 thay \u0111\u1ed5i. H\u1ecfi l\u1ea1i AI.",Toast.LENGTH_LONG).show();return ok;
    }
    private static String label(AppCompatActivity host,AgentActionLogic.Action a){
        boolean member=new SessionManager(host).isLoggedIn();
        return switch(a.type()){
            case "open_explore"->"M\u1edf Kh\u00e1m ph\u00e1";case "search_catalog"->"T\u00ecm "+(a.query().isEmpty()?"s\u1ea3n ph\u1ea9m":a.query());
            case "open_map"->a.query().isEmpty()?"M\u1edf b\u1ea3n \u0111\u1ed3":"T\u00ecm tr\u00ean b\u1ea3n \u0111\u1ed3: "+a.query();
            case "open_trip_hub"->"Ch\u1ecdn chuy\u1ebfn \u0111i";case "open_trip_editor"->"M\u1edf ch\u1ec9nh s\u1eeda l\u1ecbch";case "open_trip_today"->"Xem h\u00f4m nay";
            case "open_trip_expenses"->"M\u1edf chi ti\u00eau chuy\u1ebfn";case "open_trip_checklist"->"M\u1edf checklist";case "open_trip_documents"->"M\u1edf t\u00e0i li\u1ec7u chuy\u1ebfn";case "open_trip_journal"->"M\u1edf nh\u1eadt k\u00fd";
            case "open_favorites"->"M\u1edf y\u00eau th\u00edch";case "open_orders"->member?"M\u1edf \u0111\u01a1n c\u1ee7a t\u00f4i":"Tra c\u1ee9u \u0111\u01a1n kh\u00e1ch";
            case "lookup_booking"->"Tra c\u1ee9u \u0111\u01a1n an to\u00e0n";case "open_vouchers"->member?"M\u1edf m\u00e3 \u01b0u \u0111\u00e3i":"Xem \u01b0u \u0111\u00e3i";
            case "open_profile"->"M\u1edf C\u00e1 nh\u00e2n";case "open_account_security"->member?"M\u1edf b\u1ea3o m\u1eadt t\u00e0i kho\u1ea3n":"M\u1edf C\u00e1 nh\u00e2n \u0111\u1ec3 \u0111\u0103ng nh\u1eadp";
            case "open_support"->"M\u1edf trung t\u00e2m tr\u1ee3 gi\u00fap";case "open_ai"->"M\u1edf chat AI m\u1edbi";case "open_notifications"->member?"M\u1edf th\u00f4ng b\u00e1o":"M\u1edf C\u00e1 nh\u00e2n \u0111\u1ec3 \u0111\u0103ng nh\u1eadp";
            case "open_community"->"M\u1edf c\u1ed9ng \u0111\u1ed3ng";case "open_wallet"->member?"M\u1edf V\u00ed":"M\u1edf C\u00e1 nh\u00e2n \u0111\u1ec3 \u0111\u0103ng nh\u1eadp";
            case "open_promotions"->"M\u1edf \u01b0u \u0111\u00e3i";case "open_food"->"M\u1edf \u1ea9m th\u1ef1c";case "open_transport"->"M\u1edf di chuy\u1ec3n";case "preview_itinerary"->"Xem ph\u01b0\u01a1ng \u00e1n l\u1ecbch tr\u00ecnh";
            default->null;
        };
    }
    private static boolean launch(AppCompatActivity host,AgentActionLogic.Action a,TripWorkspace trip,int day){
        boolean member=new SessionManager(host).isLoggedIn();Intent i=null;Class<?> target=null;
        switch(a.type()){
            case "open_explore":i=new Intent(host,MainActivity.class).putExtra("tab",R.id.nav_explore);break;
            case "open_profile":i=new Intent(host,MainActivity.class).putExtra("tab",R.id.nav_profile);break;
            case "search_catalog":
                int category="tour".equals(a.category())?1:"services".equals(a.category())?2:"stay".equals(a.category())?3:0;
                i=new Intent(host,GlobalSearchActivity.class).putExtra("catalog_type",category).putExtra("query",a.query()).putExtra("browse_catalog",a.query().isEmpty());break;
            case "open_map":i=new Intent(host,InteractiveMapActivity.class);if(!a.query().isEmpty())i.putExtra("placeSearch",a.query());break;
            case "open_trip_hub":target=TripHubActivity.class;break;
            case "open_trip_editor":target=ScheduleEditorActivity.class;break;
            case "open_trip_today":target=TripTodayActivity.class;break;
            case "open_trip_expenses":target=TripExpensesActivity.class;break;
            case "open_trip_checklist":target=TripChecklistActivity.class;break;
            case "open_trip_documents":target=TripDocumentsActivity.class;break;
            case "open_trip_journal":target=TripJournalActivity.class;break;
            case "open_favorites":target=FavoritesActivity.class;break;
            case "open_orders":target=member?MyBookingsActivity.class:BookingLookupActivity.class;break;
            case "lookup_booking":target=BookingLookupActivity.class;break;
            case "open_vouchers":target=member?VouchersActivity.class:PromotionsActivity.class;break;
            case "open_account_security":if(member)target=AccountSecurityActivity.class;else i=new Intent(host,MainActivity.class).putExtra("tab",R.id.nav_profile);break;
            case "open_support":target=HelpCenterActivity.class;break;
            case "open_ai":target=AiChatActivity.class;break;
            case "open_notifications":if(member)target=NotificationsActivity.class;else i=new Intent(host,MainActivity.class).putExtra("tab",R.id.nav_profile);break;
            case "open_community":target=CommunityActivity.class;break;
            case "open_wallet":if(member)target=WalletActivity.class;else i=new Intent(host,MainActivity.class).putExtra("tab",R.id.nav_profile);break;
            case "open_promotions":target=PromotionsActivity.class;break;
            case "open_food":target=LocalFoodActivity.class;break;
            case "open_transport":i=new Intent(host,TransportActivity.class).putExtra("guest_mode",!member);break;
            default:return false;
        }
        if(a.tripScoped()){
            if(trip==null||!trip.isCurrent(host)||target==null)return false;
            if(target==ScheduleEditorActivity.class&&!trip.local&&!com.greensteps.mobile.util.NetworkMonitorReceiver.isConnected(host)){Toast.makeText(host,"C\u1ea7n m\u1ea1ng \u0111\u1ec3 m\u1edf l\u1ecbch t\u00e0i kho\u1ea3n.",Toast.LENGTH_LONG).show();return false;}
            i=TripWorkspace.intent(host,target,trip.id,trip.local);
            if(target==ScheduleEditorActivity.class){i.putExtra("focus_day",day);if(trip.local)i.putExtra("source_tour_id",new LocalTourDraftStore(host).sourceTourFor(trip.id));}
            if(target==TripTodayActivity.class)i.putExtra("initial_day",day);
        }else if(i==null&&target!=null)i=new Intent(host,target);
        if(i!=null)try{host.startActivity(i);return true;}catch(android.content.ActivityNotFoundException|SecurityException error){Toast.makeText(host,"Ch\u01b0a m\u1edf \u0111\u01b0\u1ee3c ch\u1ee9c n\u0103ng n\u00e0y.",Toast.LENGTH_LONG).show();}
        return false;
    }
}
