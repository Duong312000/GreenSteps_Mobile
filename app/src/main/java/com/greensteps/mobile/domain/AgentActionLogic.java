package com.greensteps.mobile.domain;
import java.util.*;

/** Untrusted AI response can select only known native navigation/preview actions. */
public final class AgentActionLogic {
    private AgentActionLogic(){}
    private static final Set<String> NAV=Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "open_explore","search_catalog","open_map","open_trip_hub","open_trip_editor","open_trip_today","open_trip_expenses","open_trip_checklist","open_trip_documents","open_trip_journal",
        "open_favorites","open_orders","lookup_booking","open_vouchers","open_profile","open_account_security","open_support","open_ai","open_notifications","open_community","open_wallet","open_promotions","open_food","open_transport")));
    private static final Set<String> TRIP=Collections.unmodifiableSet(new HashSet<>(Arrays.asList("open_trip_editor","open_trip_today","open_trip_expenses","open_trip_checklist","open_trip_documents","open_trip_journal")));
    private static final Set<String> SENSITIVE=Collections.unmodifiableSet(new HashSet<>(Arrays.asList("open_orders","lookup_booking","open_vouchers","open_account_security","open_wallet","open_notifications")));
    public record Action(String type,String query,String category,boolean confirm,boolean preview,boolean tripScoped){}
    public static Action validate(String type,String mode,Boolean confirmation,Map<String,String> args,boolean selectedTrip){
        if(type==null||mode==null)return null;
        boolean preview="preview_itinerary".equals(type);
        if(preview?!"preview".equals(mode):!NAV.contains(type)||!"navigate".equals(mode))return null;
        if(TRIP.contains(type)&&!selectedTrip)return null;
        Map<String,String> safe=args==null?Collections.emptyMap():args;
        String query="",category="all";
        if("search_catalog".equals(type)){
            if(safe.size()!=2||!safe.containsKey("query")||!safe.containsKey("category"))return null;
            query=clean(safe.get("query"));category=safe.get("category");
            if(query==null||!Arrays.asList("all","tour","stay","services").contains(category))return null;
        }else if("open_map".equals(type)){
            if(safe.size()>1||!safe.isEmpty()&&!safe.containsKey("query"))return null;
            if(safe.containsKey("query")){query=clean(safe.get("query"));if(query==null)return null;}
        }else if(!safe.isEmpty())return null;
        return new Action(type,query,category,Boolean.TRUE.equals(confirmation)||SENSITIVE.contains(type),preview,TRIP.contains(type));
    }
    /** Only exact direct navigation commands may bypass an extra tap. Model interpretation alone is insufficient. */
    public static String directTarget(String question){
        if(question==null)return null;
        String q=java.text.Normalizer.normalize(question,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replace('\u0111','d').trim().replaceAll("[.!?]+$","").trim();
        q=q.replaceAll("\\s+"," ");
        String target;
        if(q.startsWith("mo "))target=q.substring(3);else if(q.startsWith("vao "))target=q.substring(4);else if(q.startsWith("cho toi xem "))target=q.substring(12);else if(q.startsWith("xem "))target=q.substring(4);else return null;
        return switch(target){
            case "kham pha"->"open_explore";case "ban do"->"open_map";case "yeu thich","danh sach yeu thich"->"open_favorites";
            case "chuyen di cua toi","chuyen di"->"open_trip_hub";case "lich trinh","chinh sua lich trinh"->"open_trip_editor";
            case "hom nay"->"open_trip_today";case "chi tieu"->"open_trip_expenses";case "checklist","chuan bi"->"open_trip_checklist";
            case "tai lieu"->"open_trip_documents";case "nhat ky"->"open_trip_journal";case "ca nhan"->"open_profile";
            case "ho tro","trung tam tro giup"->"open_support";case "cong dong"->"open_community";
            case "uu dai"->"open_promotions";case "am thuc"->"open_food";case "di chuyen"->"open_transport";
            default->null;
        };
    }

    private static String clean(String q){
        if(q==null||q.length()>100||java.util.regex.Pattern.compile("[\\p{Cntrl}]").matcher(q).find())return null;
        String trimmed=q.trim();return trimmed.matches("[\\p{L}\\p{N}\\p{M} .,'\\u2019()\\-]*")?trimmed:null;
    }
}