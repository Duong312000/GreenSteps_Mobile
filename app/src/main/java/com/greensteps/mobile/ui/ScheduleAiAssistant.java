package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.widget.*;
import android.text.InputType;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.greensteps.mobile.data.model.ItineraryModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.util.FormatUtils;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Editor-context assistant. Never writes a trip until a validated proposal is confirmed. */
final class ScheduleAiAssistant {
    private static final Gson GSON = new Gson();

    record Snapshot(String title, String destination, String startDate, String endDate, int days,
                    List<ScheduleEditorActivity.StopItem> stops) {
        Snapshot {
            List<ScheduleEditorActivity.StopItem> copy = new ArrayList<>();
            for (var stop:stops) copy.add(copyStop(stop));
            stops = copy;
        }
        String fingerprint() { return GSON.toJson(this); }
    }

    record Proposal(String destination, int days, List<ScheduleEditorActivity.StopItem> stops,
                    String startDate, String endDate) {}

    private static ScheduleEditorActivity.StopItem copyStop(ScheduleEditorActivity.StopItem source) {
        var stop = new ScheduleEditorActivity.StopItem();
        stop.dayNumber=source.dayNumber; stop.day=source.day; stop.title=source.title; stop.time=source.time;
        stop.location=source.location; stop.cost=source.cost; stop.carbon=source.carbon;
        stop.lat=source.lat; stop.lng=source.lng;
        for (var entry:source.metadata.entrySet()) {
            Object value=entry.getValue();
            stop.metadata.put(entry.getKey(), value==null?null:GSON.toJsonTree(value).deepCopy());
        }
        return stop;
    }

    private static String tidy(String text) { return text == null ? "" : text.trim(); }
    private static String normalized(String text) {
        return java.text.Normalizer.normalize(tidy(text).toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}","").replace('đ','d').replaceAll("\\s+"," ");
    }
    private static String meta(ScheduleEditorActivity.StopItem stop,String... keys) {
        for(String key:keys){
            Object raw=stop.metadata.get(key);
            if(raw instanceof JsonElement x && x.isJsonPrimitive()) return x.getAsString();
            if(raw instanceof String s && !s.isBlank()) return s;
        }
        return "";
    }
    private static boolean verified(ScheduleEditorActivity.StopItem stop) { return !meta(stop,"serviceId","service_id","greenServiceId").isBlank(); }
    private static double positive(Double n) { return n==null||!Double.isFinite(n)||n<0?0:n; }

    static ItineraryModels.Plan planner(Snapshot snap) {
        var plan = new ItineraryModels.Plan();
        plan.name=snap.title; plan.destination=snap.destination;
        plan.startDate=snap.startDate; plan.endDate=snap.endDate; plan.days=new ArrayList<>();
        for(int day=1;day<=Math.min(14,Math.max(1,snap.days));day++) {
            List<ItineraryModels.Stop> rows=new ArrayList<>();
            for(var stop:snap.stops) if(stop.dayNumber==day && rows.size()<12){
                var row=new ItineraryModels.Stop();
                row.name=stop.title;row.time=stop.time;row.cost=positive(stop.cost);row.carbon=stop.carbon;
                row.serviceId=meta(stop,"serviceId","service_id","greenServiceId");row.verified=verified(stop);row.type=meta(stop,"type");
                rows.add(row);
            }
            plan.days.add(rows);
        }
        return plan;
    }

    /** Existing structured endpoint discards plannerState for a new plan. Explicit current-plan
     * context is therefore included in the edit request, never silently truncated. */
    static String proposalPrompt(Snapshot snap,String request) {
        StringBuilder b=new StringBuilder("Hãy lập đề xuất lịch trình du lịch cá nhân đã chỉnh sửa theo yêu cầu sau; trả về toàn bộ các ngày để có thể xem trước, kể cả các điểm giữ nguyên. Chỉ thay đổi theo yêu cầu. Điểm đến: ")
            .append(snap.destination).append(". Lịch hiện tại có ").append(snap.days).append(" ngày. Yêu cầu: ").append(request.trim())
            .append("\nLịch hiện tại (không phải yêu cầu bổ sung):");
        for(int day=1;day<=snap.days;day++){
            b.append("\nNgày ").append(day).append(": ");
            for(var stop:snap.stops) if(stop.dayNumber==day)
                b.append(tidy(stop.time)).append(" ").append(tidy(stop.title)).append("; ");
        }
        return b.length()<=3650?b.toString():null;
    }

    static Proposal proposal(Snapshot old, ItineraryModels.Plan plan) {
        if(plan==null || !plan.usable() || !normalized(old.destination).equals(normalized(plan.destination))) return null;
        if(plan.days.size()>14) return null;
        List<ScheduleEditorActivity.StopItem> result=new ArrayList<>();
        Set<Integer> consumed=new HashSet<>();
        for(int day=0;day<plan.days.size();day++) for(var row:plan.days.get(day)){
            if(row.time==null || !row.time.matches("([01]\\d|2[0-3]):[0-5]\\d")) return null;
            int best=-1,score=-1;
            for(int i=0;i<old.stops.size();i++){
                if(consumed.contains(i))continue;
                var s=old.stops.get(i);
                String existingId=meta(s,"serviceId","service_id","greenServiceId");
                boolean sameService=row.serviceId!=null&&!row.serviceId.isBlank()&&row.serviceId.equals(existingId);
                boolean nameMatch=normalized(s.title).equals(normalized(row.name));
                // Do not retain coordinates or partner identity when AI substitutes a different entity.
                if(!sameService && (!nameMatch || (row.serviceId!=null&&!row.serviceId.isBlank()&&!existingId.isBlank())))continue;
                int rank=(sameService?8:0)+(s.dayNumber==day+1?4:0)+(Objects.equals(s.time,row.time)?2:0);
                if(rank>score){best=i;score=rank;}
            }
            ScheduleEditorActivity.StopItem next;
            if(best>=0) { consumed.add(best); next=copyStop(old.stops.get(best)); }
            else {
                next=new ScheduleEditorActivity.StopItem();
                next.title=row.name; next.location=old.destination;
                if(row.verified && row.serviceId!=null && !row.serviceId.isBlank()) {
                    next.metadata.put("serviceId",row.serviceId); next.metadata.put("verified",true);
                    next.cost=positive(row.cost); next.carbon=row.carbon;
                } else {
                    // No model-invented price or coordinates. Unknown price is explicitly marked.
                    next.cost=0; next.carbon=null;next.metadata.put("ai_unpriced",true);
                }
                next.metadata.put("type", row.type==null?"attraction":row.type);
                next.metadata.put("source","ai");
            }
            next.dayNumber=day+1; next.day="Ngày "+(day+1);next.time=row.time;
            result.add(next);
        }
        return new Proposal(old.destination,plan.days.size(),result,plan.startDate,plan.endDate);
    }

    static void show(Activity host, Supplier<Snapshot> current, Consumer<Proposal> apply, Runnable adjustTime) {
        final Snapshot original=current.get();
        final LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(18*host.getResources().getDisplayMetrics().density);
        content.setPadding(pad,pad/2,pad,pad);
        TextView context=new TextView(host);context.setText(original.title+" · "+original.days+" ngày · "+original.stops.size()+" điểm dừng");
        content.addView(context);
        TextView intro=new TextView(host);intro.setText("AI biết lịch trình hiện tại. Bạn có thể hỏi hoặc yêu cầu chỉnh sửa. Đề xuất không được áp dụng tự động.");
        intro.setPadding(0,pad/2,0,pad/2);content.addView(intro);
        final EditText input=new EditText(host);input.setHint("Ví dụ: Thêm quán ăn vào ngày 2");
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);input.setMaxLines(4);content.addView(input);
        LinearLayout quick=new LinearLayout(host);quick.setOrientation(LinearLayout.VERTICAL);content.addView(quick);
        for(String q: new String[]{"Sắp xếp lại thời gian để di chuyển hợp lý","Thêm hoặc thay thế một điểm dừng","Viết lại toàn bộ lịch trình"}) {
            Button b=new Button(host);b.setText(q);b.setAllCaps(false);b.setOnClickListener(v->{input.setText(q); input.setSelection(q.length());});quick.addView(b);
        }
        final TextView responseText=new TextView(host); responseText.setTextIsSelectable(true);responseText.setVisibility(View.GONE);content.addView(responseText);
        final ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);scroll.addView(content);
        final Button accept=new Button(host);accept.setText("Xem và áp dụng đề xuất");accept.setVisibility(View.GONE);content.addView(accept);
        final AlertDialog dialog=new AlertDialog.Builder(host).setTitle("Trợ lý AI · Lịch trình").setView(scroll)
                .setNegativeButton("Đóng",null).setNeutralButton("Hỏi AI",null).setPositiveButton("Đề xuất chỉnh sửa",null).create();
        final Call<?>[] pending={null};
        final String session=UUID.randomUUID().toString();
        final List<Map<String,String>> history=new ArrayList<>();
        dialog.setOnDismissListener(d->{if(pending[0]!=null)pending[0].cancel();});
        dialog.show();
        Runnable unlock=()->{pending[0]=null;dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);};
        Consumer<Boolean> requestAction = change -> {
            if(pending[0]!=null)return;
            String question=tidy(input.getText().toString());
            if(question.isBlank()){input.setError("Nhập câu hỏi hoặc yêu cầu.");return;}
            if(!current.get().fingerprint().equals(original.fingerprint())){
                responseText.setVisibility(View.VISIBLE);
                responseText.setText("Lịch trình đã thay đổi. Đóng trợ lý và mở lại để dùng dữ liệu mới nhất.");return;
            }
            String prompt=change?proposalPrompt(original,question):question;
            if(prompt==null||question.length()>3000){input.setError("Yêu cầu quá dài. Hãy chỉnh sửa từng ngày.");return;}
            ItineraryModels.AiChatRequest req=new ItineraryModels.AiChatRequest(prompt,new ArrayList<>(history));
            req.destination=original.destination;req.sessionId=session;req.plannerState=planner(original);
            if(!change) {
                req.currentActivities=new ArrayList<>();
                for(var stop:original.stops){Map<String,Object> row=new LinkedHashMap<>();row.put("day",stop.dayNumber);row.put("title",stop.title);row.put("name",stop.title);row.put("time",stop.time);row.put("cost",positive(stop.cost));req.currentActivities.add(row);}
            }
            Call<ItineraryModels.AiChatResponse> call=change?ApiClient.get(host).planChat(req):ApiClient.get(host).chatAi(req);
            pending[0]=call;accept.setVisibility(View.GONE);responseText.setVisibility(View.VISIBLE);responseText.setText("Đang phân tích lịch trình…");
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
            call.enqueue(new Callback<>(){
                @Override public void onResponse(Call<ItineraryModels.AiChatResponse> c,Response<ItineraryModels.AiChatResponse> r){
                    if(!dialog.isShowing()||pending[0]!=c||host.isFinishing())return;
                    unlock.run();
                    var body=r.body();if(!r.isSuccessful()||body==null){responseText.setText("AI chưa phản hồi được. Lịch trình vẫn nguyên vẹn; vui lòng thử lại.");return;}
                    String reply=body.getBestReply();responseText.setText(reply);history.add(Map.of("role","user","content",question));history.add(Map.of("role","assistant","content",reply.substring(0,Math.min(reply.length(),4000))));while(history.size()>14)history.remove(0);
                    Proposal preview=proposal(original,body.itinerary);
                    if(change && preview!=null) {
                        accept.setVisibility(View.VISIBLE);
                        accept.setText("So sánh và áp dụng");
                        accept.setOnClickListener(v->confirm(host,original,current,preview,()->{dialog.dismiss();apply.accept(preview);}));
                    } else if(change) {
                        responseText.append("\n\nAI chưa trả về một bản lịch đầy đủ, hợp lệ. Không thay đổi lịch trình.");
                    } else if("auto_adjust_times".equals(body.action)&&adjustTime!=null){
                        accept.setVisibility(View.VISIBLE);accept.setText("Kiểm tra và xem đề xuất giờ");accept.setOnClickListener(v->{dialog.dismiss();adjustTime.run();});
                    }
                    scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
                }
                @Override public void onFailure(Call<ItineraryModels.AiChatResponse> c,Throwable t){
                    if(!dialog.isShowing()||pending[0]!=c||host.isFinishing())return;unlock.run();
                    responseText.setText("Không kết nối được AI. Lịch trình chưa thay đổi. Bạn có thể thử lại.");
                }
            });
        };
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->requestAction.accept(true));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->requestAction.accept(false));
    }

    private static void confirm(Activity host,Snapshot initial,Supplier<Snapshot> get,Proposal result,Runnable apply){
        StringBuilder body=new StringBuilder();
        body.append("TRƯỚC · ").append(initial.days).append(" ngày, ").append(initial.stops.size()).append(" điểm\n");
        for(var stop:initial.stops)body.append("Ngày ").append(stop.dayNumber).append(" · ").append(stop.time).append("  ").append(stop.title).append("\n");
        body.append("\nĐỀ XUẤT · ").append(result.days).append(" ngày, ").append(result.stops.size()).append(" điểm\n");
        double known=0;
        for(var stop:result.stops){
            body.append("Ngày ").append(stop.dayNumber).append(" · ").append(stop.time).append("  ").append(stop.title);
            if(stop.metadata.containsKey("ai_unpriced"))body.append(" (chưa xác minh giá/vị trí)");
            else if(stop.cost>0){known+=stop.cost;body.append(" · ").append(FormatUtils.money(stop.cost));}
            body.append("\n");
        }
        body.append("\nTổng chi phí điểm đã biết: ").append(FormatUtils.money(known)).append(". Chi phí chưa xác minh chưa được tính; không phải báo giá.");
        new AlertDialog.Builder(host).setTitle("Xem trước thay đổi").setMessage(body.toString()).setNegativeButton("Giữ lịch cũ",null)
                .setPositiveButton("Áp dụng",(d,w)->{
                    if(!initial.fingerprint().equals(get.get().fingerprint())){Toast.makeText(host,"Lịch đã thay đổi; vui lòng mở lại AI.",Toast.LENGTH_LONG).show();return;}
                    apply.run();
                }).show();
    }
}
