package com.greensteps.mobile.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.Gravity;
import android.widget.*;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.*;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.domain.TripCompanionLogic;
import com.greensteps.mobile.domain.TripTodayLogic;
import com.greensteps.mobile.util.CompatText;
import com.greensteps.mobile.util.InsetsHelper;
import java.util.*;
import retrofit2.*;

/** Isolated trip companion session. Only explicit sends attach the consented, minimal context. */
final class TripCompanionPanel {
    static final String MODE="trip_companion", DAY="companion_day";
    private static final int VOICE_REQUEST=591;
    private final AiChatActivity host;
    private TripWorkspace trip;
    private TripCompanionLogic.Snapshot snapshot,consented;
    private int day,version;
    private boolean busy,disposed,resumed;
    private String sessionId=UUID.randomUUID().toString();
    private Call<FullApiModels.ItineraryDetailResponse> verify;
    private Call<ItineraryModels.AiChatResponse> chat;
    private final List<Map<String,String>> history=new ArrayList<>();
    private final List<Runnable> nav=new ArrayList<>();
    private LinearLayout root,messages;
    private TextView title,dayLabel,hint,status; private View intro;
    private MaterialButton previous,next,attach,send,mic,read;
    private EditText input;
    private ScrollView thread;
    private String lastAnswer;
    private TextToSpeech tts;
    private boolean ttsReady,ttsPending;
    static Intent intent(android.content.Context host,String id,boolean local,int day){
        return TripWorkspace.intent(host,AiChatActivity.class,id,local).putExtra(MODE,true).putExtra(DAY,day);
    }
    TripCompanionPanel(AiChatActivity host){this.host=host;day=host.getIntent().getIntExtra(DAY,0);build();}
    private int dp(float n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private LinearLayout col(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String label,int size,boolean strong){TextView t=new TextView(host);t.setText(label);t.setTextSize(size);t.setTextColor(host.getColor(R.color.gs_text_primary));if(strong)t.setTypeface(t.getTypeface(),android.graphics.Typeface.BOLD);t.setPadding(0,dp(3),0,dp(3));return t;}
    private MaterialButton button(String label,Runnable action){MaterialButton b=new MaterialButton(host,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setAllCaps(false);b.setText(label);b.setMinHeight(dp(48));b.setOnClickListener(v->action.run());return b;}
    /** Fixed-size icon controls leave the composer field room at small widths and large font scales. */
    private MaterialButton composerIcon(int icon,String description,Runnable action){
        MaterialButton b=button("",action);
        b.setMinWidth(dp(48));b.setMinHeight(dp(48));
        b.setInsetTop(0);b.setInsetBottom(0);
        b.setPadding(0,0,0,0);b.setIconPadding(0);
        b.setIconResource(icon);b.setIconSize(dp(24));b.setIconTint(b.getTextColors());
        b.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        b.setGravity(Gravity.CENTER);b.setSingleLine(true);
        b.setContentDescription(description);
        androidx.appcompat.widget.TooltipCompat.setTooltipText(b,description);
        return b;
    }
    private LinearLayout.LayoutParams composerIconParams(){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(52),dp(52));
        p.setMarginStart(dp(4));return p;
    }
    private void build(){
        root=col();root.setPadding(dp(12),dp(4),dp(12),dp(8));root.setBackgroundColor(host.getColor(R.color.gs_bg_canvas));
        LinearLayout header=row();MaterialButton back=composerIcon(R.drawable.ic_arrow_back,"Quay l\u1ea1i",host::finish);back.setTag("companion_back");header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout heading=col();heading.addView(text("AI \u0111\u1ed3ng h\u00e0nh",19,true));title=text("",13,false);heading.addView(title);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));header.setBackgroundResource(R.drawable.bg_surface_hairline);header.setPadding(dp(4),0,dp(8),0);root.addView(header);
        LinearLayout days=row();previous=composerIcon(R.drawable.ic_chevron_right,"Ng\u00e0y tr\u01b0\u1edbc",()->selectDay(day-1));previous.setRotation(180f);previous.setTag("companion_previous_day");days.addView(previous,new LinearLayout.LayoutParams(dp(48),dp(48)));dayLabel=text("",15,true);dayLabel.setGravity(Gravity.CENTER);days.addView(dayLabel,new LinearLayout.LayoutParams(0,-2,1));next=composerIcon(R.drawable.ic_chevron_right,"Ng\u00e0y sau",()->selectDay(day+1));next.setTag("companion_next_day");days.addView(next,new LinearLayout.LayoutParams(dp(48),dp(48)));root.addView(days);
        hint=text("",13,false);hint.setTag("companion_local_hint");hint.setBackgroundResource(R.drawable.bg_surface_hairline);hint.setPadding(dp(10),dp(7),dp(10),dp(7));root.addView(hint);
        LinearLayout local=row();MaterialButton today=button("H\u00f4m nay",()->openTool("open_trip_today"));today.setTag("companion_today");local.addView(today,new LinearLayout.LayoutParams(0,-2,1));MaterialButton editor=button("L\u1ecbch tr\u00ecnh",()->openTool("open_trip_editor"));local.addView(editor,new LinearLayout.LayoutParams(0,-2,1));root.addView(local);
        status=text("Ch\u01b0a chia s\u1ebb chuy\u1ebfn \u0111i",12,false);status.setTag("companion_context_status");status.setTextColor(host.getColor(R.color.gs_text_secondary));status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        attach=button("D\u00f9ng th\u00f4ng tin chuy\u1ebfn \u0111i",this::confirmContext);attach.setTag("companion_context");LinearLayout contextCard=row();contextCard.setBackgroundResource(R.drawable.bg_surface_hairline);contextCard.setPadding(dp(10),dp(2),dp(6),dp(2));contextCard.addView(status,new LinearLayout.LayoutParams(0,-2,1));contextCard.addView(attach,new LinearLayout.LayoutParams(-2,-2));root.addView(contextCard);
        thread=new ScrollView(host);thread.setFillViewport(true);messages=col();thread.addView(messages);root.addView(thread,new LinearLayout.LayoutParams(-1,0,1));
                LinearLayout starters=col();
        starters.setPadding(dp(4),dp(12),dp(4),dp(6));
        starters.addView(text("Bạn muốn hỏi gì về chuyến này?",16,true));
        MaterialButton plan=button("Hôm nay đi đâu?",()->fillStarter("Hôm nay tôi nên đi đâu theo lịch?"));
        plan.setTag("companion_quick_today");plan.setBackgroundTintList(android.content.res.ColorStateList.valueOf(host.getColor(R.color.gs_bg_primary)));starters.addView(plan);
        MaterialButton check=button("Lịch này đã hợp lý chưa?",()->fillStarter("Kiểm tra lịch trình và gợi ý chỗ cần điều chỉnh."));
        check.setTag("companion_quick_check");check.setBackgroundTintList(android.content.res.ColorStateList.valueOf(host.getColor(R.color.gs_bg_primary)));starters.addView(check);
        intro=starters;messages.addView(intro);
        LinearLayout composer=row();input=new EditText(host);input.setTag("companion_input");input.setHint("H\u1ecfi AI\u2026");input.setMinWidth(dp(96));input.setMinHeight(dp(48));input.setMaxLines(4);input.setBackgroundResource(R.drawable.gs_field);input.setPadding(dp(12),dp(10),dp(12),dp(10));input.setTextSize(14);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1000)});composer.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        mic=composerIcon(R.drawable.ic_companion_mic,"Nh\u1eadp c\u00e2u h\u1ecfi b\u1eb1ng gi\u1ecdng n\u00f3i",this::recognize);mic.setTag("companion_mic");composer.addView(mic,composerIconParams());send=composerIcon(R.drawable.ic_companion_send,"G\u1eedi c\u00e2u h\u1ecfi",this::beginSend);send.setTag("companion_send");
        send.setStrokeWidth(0);
        int[][] states={{-android.R.attr.state_enabled},{}};
        send.setBackgroundTintList(new android.content.res.ColorStateList(states,new int[]{host.getColor(R.color.gs_mint_surface),host.getColor(R.color.gs_primary_dark)}));
        send.setIconTint(new android.content.res.ColorStateList(states,new int[]{host.getColor(R.color.gs_text_secondary),host.getColor(R.color.gs_white)}));
        composer.addView(send,composerIconParams());root.addView(composer);
        read=button("Nghe tr\u1ea3 l\u1eddi",this::readAnswer);read.setTag("companion_read");read.setVisibility(View.GONE);root.addView(read);
        host.setContentView(root);InsetsHelper.applyTopAndBottomInsets(root);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){updateControls();}
            public void afterTextChanged(android.text.Editable s){}
        });
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);input.setOnEditorActionListener((v,a,e)->{if(a==android.view.inputmethod.EditorInfo.IME_ACTION_SEND){if(send.isEnabled())beginSend();return true;}return false;});
        updateControls();
    }
    private void fillStarter(String question){
        Runnable apply=()->{input.setText(question);input.setSelection(input.length());input.requestFocus();};
        if(input.length()==0)apply.run();
        else new MaterialAlertDialogBuilder(host).setTitle("Thay câu hỏi đang viết?").setNegativeButton("Giữ lại",null).setPositiveButton("Thay", (d,w)->apply.run()).show();
    }
    void resume(){resumed=true;loadLocal();}
    void pause(){
        resumed=false;version++;if(verify!=null){verify.cancel();verify=null;}if(chat!=null){chat.cancel();chat=null;}if(busy){busy=false;status.setText("\u0110\u00e3 d\u1eebng y\u00eau c\u1ea7u khi r\u1eddi m\u00e0n h\u00ecnh. C\u00e2u h\u1ecfi v\u1eabn \u0111ang ch\u1edd.");}
        if(tts!=null)tts.stop();ttsPending=false;updateControls();
    }
    void dispose(){disposed=true;pause();if(tts!=null){tts.shutdown();tts=null;}}
    private boolean active(){return resumed&&!disposed&&!host.isFinishing()&&!host.isDestroyed();}
    private boolean scopeCurrent(){return trip!=null&&trip.isCurrent(host);}
    private void lost(){consented=null;history.clear();messages.removeAllViews();status.setText("Chuy\u1ebfn \u0111i kh\u00f4ng c\u00f2n \u0111\u01b0\u1ee3c ph\u00e9p truy c\u1eadp.");host.finish();}
    private boolean loadLocal(){
        TripWorkspace fresh=TripWorkspace.open(host,host.getIntent());
        if(fresh==null||trip!=null&&(!scopeCurrent()||!Objects.equals(fresh.id,trip.id)||!Objects.equals(fresh.scope,trip.scope))){lost();return false;}
        trip=fresh;snapshot=localSnapshot(host,trip,day);day=snapshot.selectedDay();
        title.setText(trip.title);dayLabel.setText("Ng\u00e0y "+day+" / "+trip.days);
        hint.setText(localHint(snapshot));
        if(consented!=null&&!consented.sameData(snapshot))status.setText("Lịch đã đổi");
        else if(consented!=null)status.setText("Đã cho phép dùng lịch");
        else status.setText("Chưa chia sẻ lịch");
        updateControls();return true;
    }
    static TripCompanionLogic.Snapshot localSnapshot(android.content.Context host,TripWorkspace trip,int selectedDay){
        List<TripTodayLogic.Visit> visits=new ArrayList<>();
        for(var s:trip.stops)if(s!=null)visits.add(new TripTodayLogic.Visit(s.id(),s.day(),s.time(),s.name(),null));
        TripTodayLogic.Progress p=trip.read("today_progress_v1",TripTodayLogic.Progress.class);boolean known=p!=null||!trip.exists("today_progress_v1");if(p==null)p=new TripTodayLogic.Progress();
        return TripCompanionLogic.snapshot(trip.destination,trip.startDate,trip.endDate,trip.days,visits,p,trip.hasDetail,known,selectedDay,System.currentTimeMillis());
    }
    static String localHint(TripCompanionLogic.Snapshot s){
        String next=s.nextName()==null?"":s.nextName()+(s.nextTime()==null?" \u00b7 Ch\u01b0a x\u1ebfp gi\u1edd":" \u00b7 "+s.nextTime());
        return switch(s.hint()){
            case NO_DETAIL -> "Ch\u01b0a c\u00f3 chi ti\u1ebft l\u1ecbch \u0111\u00e3 l\u01b0u.";
            case PROGRESS_UNAVAILABLE -> "Ch\u01b0a \u0111\u1ecdc \u0111\u01b0\u1ee3c ti\u1ebfn \u0111\u1ed9";
            case EMPTY_DAY -> "Ng\u00e0y n\u00e0y ch\u01b0a c\u00f3 \u0111i\u1ec3m d\u1eebng.";
            case FINISHED -> "Chuy\u1ebfn \u0111i \u0111\u00e3 t\u1ed5ng k\u1ebft";
            case ALL_DONE -> "\u0110\u00e3 ghi nh\u1eadn h\u1ebft \u0111i\u1ec3m d\u1eebng";
            case ARRIVED -> "\u0110\u00e3 \u0111\u00e1nh d\u1ea5u \u0111\u1ebfn: "+next+"";
            case LATE -> "Theo gi\u1edd l\u1ecbch, \u0111i\u1ec3m ti\u1ebfp theo \u0111\u00e3 qua "+s.lateMinutes()+" ph\u00fat: "+next+". Ki\u1ec3m tra th\u1ef1c t\u1ebf; kh\u00f4ng theo d\u00f5i GPS.";
            case UNDATED -> "Tiếp theo: "+next+" · Chưa chốt ngày";
            case NEXT -> "Ti\u1ebfp theo: "+next+".";
        };
    }
    private void selectDay(int selected){if(busy||trip==null||selected<1||selected>trip.days)return;day=selected;loadLocal();}
    private void updateControls(){
        boolean allowed=active()&&scopeCurrent(),ready=allowed&&!busy&&snapshot!=null;
        boolean multipleDays=trip!=null&&trip.days>1;dayLabel.setVisibility(multipleDays?View.VISIBLE:View.GONE);previous.setVisibility(multipleDays?View.VISIBLE:View.GONE);next.setVisibility(multipleDays?View.VISIBLE:View.GONE);previous.setEnabled(ready&&day>1);next.setEnabled(ready&&multipleDays&&day<trip.days);
                boolean approved=ready&&consented!=null&&consented.sameData(snapshot);
        attach.setEnabled(ready);attach.setText(consented==null?"Dùng lịch":approved?"Quyền riêng tư":"Xem lịch mới");
        send.setEnabled(ready&&snapshot.attachable()&&(approved||input.length()>0));
        input.setEnabled(allowed&&!busy);mic.setEnabled(allowed&&!busy);read.setEnabled(allowed&&!busy&&lastAnswer!=null);
    }
    private String blocked(TripCompanionLogic.Snapshot s){
        return switch(s.blockedReason()==null?"":s.blockedReason()){
            case "DAY_LIMIT","STOP_LIMIT" -> "Ng\u1eef c\u1ea3nh v\u01b0\u1ee3t gi\u1edbi h\u1ea1n 14 ng\u00e0y, 12 \u0111i\u1ec3m/ng\u00e0y. Kh\u00f4ng c\u1eaft b\u1edbt l\u1ecbch m\u1ed9t c\u00e1ch \u00e2m th\u1ea7m.";
            case "PROGRESS_UNAVAILABLE" -> "Ch\u01b0a \u0111\u1ecdc \u0111\u01b0\u1ee3c ti\u1ebfn \u0111\u1ed9 tr\u00ean m\u00e1y.";
            case "NO_DETAIL" -> "Ch\u01b0a c\u00f3 chi ti\u1ebft l\u1ecbch.";
            default -> "Thi\u1ebfu ho\u1eb7c c\u00f3 d\u1eef li\u1ec7u \u0111i\u1ec3m \u0111\u1ebfn, t\u00ean \u0111i\u1ec3m ho\u1eb7c ng\u00e0y kh\u00f4ng h\u1ee3p l\u1ec7.";
        };
    }
    private void verifyFresh(Runnable success){
        if(!active()||!scopeCurrent()){lost();return;}
        if(trip.local){if(loadLocal())success.run();return;}
        if(!com.greensteps.mobile.util.NetworkMonitorReceiver.isConnected(host)){busy=false;status.setText("C\u1ea7n m\u1ea1ng \u0111\u1ec3 x\u00e1c minh \u00b7 Ch\u01b0a g\u1eedi");updateControls();return;}
        int token=++version;busy=true;updateControls();status.setText("\u0110ang x\u00e1c minh chuy\u1ebfn \u0111i\u2026");
        TripWorkspace original=trip;verify=ApiClient.get(host).getItineraryDetail(original.id);
        verify.enqueue(new Callback<FullApiModels.ItineraryDetailResponse>(){
            public void onResponse(Call<FullApiModels.ItineraryDetailResponse> c,Response<FullApiModels.ItineraryDetailResponse> r){
                if(token!=version||!active()||c.isCanceled())return;verify=null;busy=false;
                if(!original.isCurrent(host)){lost();return;}
                if(r.code()==401||r.code()==403||r.code()==404){new TripHubCache(host).invalidateTrip(original.scope,original.id);lost();return;}
                if(!r.isSuccessful()||r.body()==null||!original.id.equals(r.body().id)){failure();return;}
                var detail=TripHubData.remote(r.body());if(detail==null||!new TripHubCache(host).writeChecked(original.scope,"detail:"+original.id,detail)){failure();return;}if(loadLocal())success.run();
            }
            public void onFailure(Call<FullApiModels.ItineraryDetailResponse> c,Throwable error){if(token!=version||!active()||c.isCanceled())return;verify=null;busy=false;failure();}
            private void failure(){status.setText("Ch\u01b0a x\u00e1c minh \u0111\u01b0\u1ee3c \u00b7 Kh\u00f4ng g\u1eedi");updateControls();}
        });
    }
    private void confirmContext(){confirmContext(null);}
    private void confirmContext(String pendingQuestion){
        if(busy||!active())return;
        verifyFresh(()->{
            TripCompanionLogic.Snapshot candidate=snapshot;
            if(candidate==null||!candidate.attachable()){status.setText(candidate==null?"Ch\u01b0a c\u00f3 d\u1eef li\u1ec7u.":blocked(candidate));updateControls();return;}
            StringBuilder preview=new StringBuilder();
            preview.append("\u0110i\u1ec3m \u0111\u1ebfn: ").append(candidate.destination()).append("\nNg\u00e0y \u0111ang xem: ").append(candidate.selectedDay()).append('\n');
            if(candidate.currentDay()!=null)preview.append("Ng\u00e0y hi\u1ec7n t\u1ea1i: ").append(candidate.currentDay()).append(" \u00b7 ").append(candidate.currentLocalTime()).append('\n');
            for(int n=0;n<candidate.days().size();n++){preview.append("\nNg\u00e0y ").append(n+1).append('\n');for(var s:candidate.days().get(n))preview.append(s.time()==null?"Ch\u01b0a x\u1ebfp gi\u1edd":s.time()).append(" \u00b7 ").append(s.name()).append(" \u00b7 ").append(statusLabel(s.status())).append('\n');}
            ScrollView review=new ScrollView(host);review.setFillViewport(false);LinearLayout details=col();details.setPadding(dp(22),dp(6),dp(22),dp(12));review.addView(details);
            details.addView(text(candidate.destination()+" \u00b7 "+candidate.days().size()+" ng\u00e0y",16,true));
            details.addView(text("AI nhận lịch, tiến độ, ngày/giờ và đoạn chat này khi bạn gửi câu hỏi.",14,false));
            details.addView(text("Kh\u00f4ng g\u1eedi m\u00e3 chuy\u1ebfn, t\u00e0i kho\u1ea3n, \u0111\u1ecba ch\u1ec9, GPS, ghi ch\u00fa, ch\u1ee9ng t\u1eeb hay thanh to\u00e1n.",13,false));
            TextView data=text(preview.toString(),13,false);data.setTag("companion_context_detail");data.setVisibility(View.GONE);
            MaterialButton expand=button("Xem t\u1eebng \u0111i\u1ec3m d\u1eebng",()->{});expand.setTag("companion_context_expand");
            expand.setOnClickListener(v->{boolean show=data.getVisibility()!=View.VISIBLE;data.setVisibility(show?View.VISIBLE:View.GONE);expand.setText(show?"Thu g\u1ecdn":"Xem t\u1eebng \u0111i\u1ec3m d\u1eebng");});
            details.addView(expand);details.addView(data);
            new MaterialAlertDialogBuilder(host).setTitle("D\u00f9ng l\u1ecbch tr\u00ecnh cho AI?").setView(review).setNegativeButton("Kh\u00f4ng g\u1eedi",(d,w)->{consented=null;status.setText("Chưa chia sẻ lịch");updateControls();}).setPositiveButton(pendingQuestion==null?"Cho ph\u00e9p":"Cho phép và gửi",(d,w)->{
                if(!active()||!loadLocal()||!candidate.sameData(snapshot)){status.setText("D\u1eef li\u1ec7u \u0111\u00e3 thay \u0111\u1ed5i. Vui l\u00f2ng xem l\u1ea1i.");return;}
                                consented=snapshot;status.setText("Đã cho phép dùng lịch");updateControls();
                if(pendingQuestion!=null&&pendingQuestion.equals(input.getText().toString().trim())&&scopeCurrent())send(pendingQuestion,snapshot);
            }).show();
        });
    }
    private String statusLabel(String s){return switch(s){case "pending"->"Ch\u01b0a th\u1ef1c hi\u1ec7n";case "arrived"->"\u0110\u00e3 \u0111\u1ebfn";case "completed"->"Ho\u00e0n th\u00e0nh";case "skipped"->"B\u1ecf qua";default->"Ch\u01b0a x\u00e1c \u0111\u1ecbnh";};}
    private void beginSend(){
        String question=input.getText().toString().trim();if(question.isEmpty()||busy||!active())return;if(consented==null||snapshot==null||!consented.sameData(snapshot)){confirmContext(question);return;}
        verifyFresh(()->{
            if(!active()||!scopeCurrent()||consented==null||snapshot==null||!consented.sameData(snapshot)||!snapshot.attachable()){status.setText("Lịch đã đổi");updateControls();if(active()&&scopeCurrent()&&snapshot!=null&&snapshot.attachable())confirmContext(question);return;}
            // Do not send an edited draft without another deliberate tap.
            if(!question.equals(input.getText().toString().trim())){status.setText("C\u00e2u h\u1ecfi \u0111\u00e3 thay \u0111\u1ed5i. B\u1ea5m G\u1eedi l\u1ea1i.");updateControls();return;}
            send(question,snapshot);
        });
    }
    private void send(String question,TripCompanionLogic.Snapshot context){
        int token=++version;busy=true;updateControls();status.setText("\u0110ang g\u1eedi\u2026");
        var req=new ItineraryModels.AiChatRequest(question,new ArrayList<>(history));req.sessionId=sessionId;req.agentMode=true;req.companionContext=context.payload();
        chat=ApiClient.get(host).planChat(req);
        chat.enqueue(new Callback<ItineraryModels.AiChatResponse>(){
            public void onResponse(Call<ItineraryModels.AiChatResponse> c,Response<ItineraryModels.AiChatResponse> r){
                if(token!=version||!active()||c.isCanceled())return;chat=null;busy=false;
                if(!scopeCurrent()){lost();return;}
                if(!loadLocal()||!context.sameData(snapshot)){status.setText("L\u1ecbch \u0111\u00e3 thay \u0111\u1ed5i; kh\u00f4ng d\u00f9ng c\u00e2u tr\u1ea3 l\u1eddi c\u0169. C\u1eadp nh\u1eadt l\u1ea1i.");updateControls();return;}
                var result=r.body();
                if(!r.isSuccessful()||result==null||!result.success){failure();return;}boolean used=Boolean.TRUE.equals(result.contextUsed);
                String reply=result.reply!=null?result.reply:result.answer;if(CompatText.isBlank(reply))reply=result.message;
                if(CompatText.isBlank(reply)){failure();return;}
                reply=reply.trim();appendTurn("B\u1ea1n",question,true);appendTurn(used?"AI \u00b7 Tham kh\u1ea3o":"AI \u00b7 Tr\u1ea3 l\u1eddi chung",reply,false);remember("user",question);remember("assistant",reply);
                lastAnswer=reply;read.setVisibility(View.VISIBLE);input.setText("");AppActionRouter.executeDirect(host,result,question,used?trip:null,day);renderActions(result,used);status.setText(used?"D\u1ef1a tr\u00ean l\u1ecbch \u0111\u00e3 duy\u1ec7t":"Tr\u1ea3 l\u1eddi chung \u00b7 Ch\u01b0a x\u00e1c nh\u1eadn d\u00f9ng l\u1ecbch");updateControls();thread.post(()->thread.fullScroll(View.FOCUS_DOWN));
            }
            public void onFailure(Call<ItineraryModels.AiChatResponse> c,Throwable error){if(token!=version||!active()||c.isCanceled())return;chat=null;busy=false;failure();}
            private void failure(){status.setText("Ch\u01b0a c\u00f3 ph\u1ea3n h\u1ed3i \u00b7 Th\u1eed l\u1ea1i");updateControls();}
        });
    }
    private void remember(String role,String value){
        Map<String,String> row=new LinkedHashMap<>();row.put("role",role);row.put("content",value.length()>4000?value.substring(0,4000):value);history.add(row);while(history.size()>8)history.remove(0);
    }
    private void appendTurn(String who,String value,boolean user){
        if(intro!=null){messages.removeView(intro);intro=null;}
        LinearLayout bubble=col();bubble.setPadding(dp(12),dp(8),dp(12),dp(8));bubble.setBackgroundResource(user?R.drawable.bg_chat_user:R.drawable.bg_chat_ai);
        TextView sender=text(who,11,true);sender.setTextColor(host.getColor(user?R.color.gs_accent_mint_bg:R.color.gs_primary));bubble.addView(sender);
        TextView body=text(value,14,false);body.setTextIsSelectable(true);body.setLineSpacing(dp(2),1f);if(user)body.setTextColor(host.getColor(R.color.gs_white));bubble.addView(body);
        if(!user){LinearLayout extras=col();AgentReplyUi.bind(body,extras,true,false,v->{});if(extras.getChildCount()>0)bubble.addView(extras);}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);messages.addView(bubble,lp);
    }
    private void renderActions(ItineraryModels.AiChatResponse r,boolean used){
        Runnable preview=used&&r.itinerary!=null&&r.itinerary.usable()?()->previewPlan(r.itinerary):null;
        int typed=AppActionRouter.render(host,messages,r,used?trip:null,day,preview);if(typed>0||!used)return;
        if(r.companionActions!=null){
            Set<String> seen=new HashSet<>();
            for(var action:r.companionActions)if(action!=null&&seen.add(action.type)){
                String label=actionLabel(action.type);if(label!=null)messages.addView(button(label,()->openTool(action.type)));
            }
        }
        if(r.itinerary!=null&&r.itinerary.usable())messages.addView(button("Xem ph\u01b0\u01a1ng \u00e1n AI (ch\u1ec9 tham kh\u1ea3o)",()->previewPlan(r.itinerary)));
    }
    private String actionLabel(String key){
        if(key==null)return null;return switch(key){
            case "open_trip_editor" -> "M\u1edf ch\u1ec9nh s\u1eeda l\u1ecbch";case "open_trip_today" -> "Xem h\u00f4m nay";case "open_trip_expenses" -> "Xem chi ti\u00eau";
            case "open_trip_checklist" -> "Xem chu\u1ea9n b\u1ecb";case "open_trip_documents" -> "Xem t\u00e0i li\u1ec7u";case "lookup_booking" -> "Tra c\u1ee9u \u0111\u01a1n";
            default -> null;
        };
    }
    private void previewPlan(ItineraryModels.Plan plan){
        if(!scopeCurrent()||!active())return;
        StringBuilder b=new StringBuilder("Ph\u01b0\u01a1ng \u00e1n tham kh\u1ea3o, ch\u01b0a \u00e1p d\u1ee5ng v\u00e0o chuy\u1ebfn hi\u1ec7n t\u1ea1i. Kh\u00f4ng thay \u0111\u1ed5i gi\u1edd \u0111\u00e3 \u0111\u1eb7t.\n");
        for(int d=0;d<plan.days.size();d++){b.append("\nNg\u00e0y ").append(d+1).append('\n');for(var stop:plan.days.get(d))b.append(stop.time==null?"":stop.time+" \u00b7 ").append(stop.name).append('\n');}
        new MaterialAlertDialogBuilder(host).setTitle("Xem ph\u01b0\u01a1ng \u00e1n AI").setMessage(b.toString()).setNegativeButton("\u0110\u00f3ng",null).setPositiveButton("M\u1edf l\u1ecbch \u0111\u1ec3 t\u1ef1 ch\u1ec9nh",(x,w)->openTool("open_trip_editor")).show();
    }
    private void openTool(String key){
        if(!active()||!scopeCurrent()){lost();return;}
        Class<?> target=switch(key){
            case "open_trip_editor"->ScheduleEditorActivity.class;case "open_trip_today"->TripTodayActivity.class;case "open_trip_expenses"->TripExpensesActivity.class;
            case "open_trip_checklist"->TripChecklistActivity.class;case "open_trip_documents"->TripDocumentsActivity.class;case "lookup_booking"->BookingLookupActivity.class;default->null;
        };
        if(target==null)return;
        if(target==BookingLookupActivity.class){host.startActivity(new Intent(host,target));return;}
        Intent intent=TripWorkspace.intent(host,target,trip.id,trip.local);
        if(target==ScheduleEditorActivity.class){intent.putExtra("focus_day",day);if(trip.local)intent.putExtra("source_tour_id",new LocalTourDraftStore(host).sourceTourFor(trip.id));}
        if(target==TripTodayActivity.class)intent.putExtra("initial_day",day);
        host.startActivity(intent);
    }
    private void recognize(){
        if(!active()||busy)return;
        new MaterialAlertDialogBuilder(host).setTitle("Nh\u1eadp b\u1eb1ng gi\u1ecdng n\u00f3i?").setMessage("D\u00f9ng tr\u00ecnh nh\u1eadn d\u1ea1ng gi\u1ecdng n\u00f3i c\u1ee7a thi\u1ebft b\u1ecb Android. Nh\u00e0 cung c\u1ea5p nh\u1eadn d\u1ea1ng c\u00f3 th\u1ec3 x\u1eed l\u00fd \u00e2m thanh tr\u1ef1c tuy\u1ebfn. \u1ee8ng d\u1ee5ng ch\u1ec9 nh\u1eadn b\u1ea3n ch\u00e9p \u0111\u1ec3 b\u1ea1n s\u1eeda, kh\u00f4ng t\u1ef1 g\u1eedi \u00e2m thanh hay c\u00e2u h\u1ecfi cho AI.").setNegativeButton("D\u00f9ng b\u00e0n ph\u00edm",null).setPositiveButton("M\u1edf nh\u1eadn d\u1ea1ng",(d,w)->{
            if(!active()||!scopeCurrent())return;
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"vi-VN").putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
            try{host.startActivityForResult(i,VOICE_REQUEST);}catch(android.content.ActivityNotFoundException|SecurityException e){Toast.makeText(host,"Thi\u1ebft b\u1ecb kh\u00f4ng c\u00f3 nh\u1eadn d\u1ea1ng gi\u1ecdng n\u00f3i kh\u1ea3 d\u1ee5ng. D\u00f9ng b\u00e0n ph\u00edm.",Toast.LENGTH_LONG).show();}
        }).show();
    }
    boolean voiceResult(int request,int result,Intent data){
        if(request!=VOICE_REQUEST)return false;
        if(result==Activity.RESULT_OK&&data!=null&&!disposed&&scopeCurrent()){
            ArrayList<String> words=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(words!=null&&!words.isEmpty()&&!CompatText.isBlank(words.get(0))){
                String draft=words.get(0).trim();String old=input.getText().toString().trim();input.setText(old.isEmpty()?draft:old+" "+draft);input.setSelection(input.length());status.setText("B\u1ea3n ch\u00e9p ch\u01b0a g\u1eedi. Ki\u1ec3m tra v\u00e0 s\u1eeda c\u00e2u h\u1ecfi r\u1ed3i b\u1ea5m G\u1eedi.");
            }
        }
        return true;
    }
    private void readAnswer(){
        if(!active()||lastAnswer==null)return;
        if(ttsReady){speak();return;}
        if(ttsPending)return;ttsPending=true;
        if(tts!=null){tts.shutdown();tts=null;}
        tts=new TextToSpeech(host,code->host.runOnUiThread(()->{
            ttsPending=false;if(disposed||tts==null||!active()||code!=TextToSpeech.SUCCESS){ttsReady=false;return;}
            java.util.Set<android.speech.tts.Voice> voices=tts.getVoices();android.speech.tts.Voice chosen=null;
            if(voices!=null)for(var voice:voices)if(voice!=null&&!voice.isNetworkConnectionRequired()&&voice.getLocale()!=null&&"vi".equals(voice.getLocale().getLanguage())){chosen=voice;break;}
            if(chosen==null||tts.setVoice(chosen)!=TextToSpeech.SUCCESS){Toast.makeText(host,"Ch\u01b0a c\u00f3 gi\u1ecdng ti\u1ebfng Vi\u1ec7t ngo\u1ea1i tuy\u1ebfn. B\u1ea1n v\u1eabn \u0111\u1ecdc \u0111\u01b0\u1ee3c v\u0103n b\u1ea3n.",Toast.LENGTH_LONG).show();return;}
            ttsReady=true;speak();
        }));
    }
    private void speak(){if(active()&&ttsReady&&lastAnswer!=null){String value=lastAnswer.substring(0,Math.min(lastAnswer.length(),TextToSpeech.getMaxSpeechInputLength()));tts.speak(value,TextToSpeech.QUEUE_FLUSH,null,"trip-companion-reply");}}
}
