package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.Color;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.model.CatalogItem;

/** Visual identity is keyed by landscape, not an administrative province. */
final class EnvironmentVisuals {
    static final EnvironmentTheme[] ORDER={EnvironmentTheme.FOREST,EnvironmentTheme.SEA,EnvironmentTheme.MOUNTAIN,EnvironmentTheme.COUNTRYSIDE,EnvironmentTheme.FLOWERS,EnvironmentTheme.HERITAGE};
    record Profile(int image,int accent,int ink,int soft,int pattern,float tempo,float[] tint,float[] atmosphere) {}
    private static final Profile FOREST=new Profile(R.drawable.gs_theme_forest,0xffd3ead0,0xff245b3b,0xffdeefd9,2,.88f,new float[]{.87f,1.08f,.89f},new float[]{.63f,.79f,.66f});
    private static final Profile SEA=new Profile(R.drawable.gs_coast,0xffd2f4f0,0xff08647b,0xffddf4ef,0,.75f,new float[]{.83f,1.03f,1.12f},new float[]{.54f,.79f,.87f});
    private static final Profile MOUNTAIN=new Profile(R.drawable.img_hero_greensteps,0xffd7e4ff,0xff294d7e,0xffdce7fa,1,.72f,new float[]{.94f,.98f,1.11f},new float[]{.72f,.76f,.88f});
    private static final Profile COUNTRYSIDE=new Profile(R.drawable.gs_theme_fields,0xfff6e3a5,0xff794d17,0xfff7e9c4,3,.93f,new float[]{1.15f,1.02f,.79f},new float[]{.88f,.78f,.57f});
    private static final Profile FLOWERS=new Profile(R.drawable.gs_theme_flowers,0xfff5cbe1,0xff96355e,0xfff8e1ee,4,1.02f,new float[]{1.12f,.93f,1.02f},new float[]{.91f,.71f,.81f});
    private static final Profile HERITAGE=new Profile(R.drawable.gs_hoian,0xfff6cccb,0xffa32336,0xfff6dcdb,5,.8f,new float[]{1.15f,.99f,.77f},new float[]{.86f,.68f,.48f});
    private static final Profile BANNER=new Profile(R.drawable.gs_coast,0xffffc97a,0xff315b3b,0xffe4edda,-1,1f,new float[]{.94f,1.02f,.96f},new float[]{.73f,.83f,.77f});
    /** Palette for raised paper, navigation chrome and readable foreground. */
    record World(int nav,int indicator,int text,int muted,int paper,int outline,int darkPaper,int darkOutline,int edge) {}
    private static final World[] WORLDS={
        new World(0xfff0fbfa,0xffd1f2ee,0xff07536a,0xff225f70,0xfff8fdfa,0xffe4f5f2,0xff173e49,0xff3a7987,0xffcaefeb),
        new World(0xfff0f3fb,0xffdce6fa,0xff29477a,0xff475e83,0xfff9faff,0xffe3e9f3,0xff26334d,0xff53617f,0xffbec8e6),
        new World(0xfff2f8ef,0xffd9ebd2,0xff265336,0xff42634b,0xfffbfdf8,0xffe3eddc,0xff253c30,0xff4d6958,0xffbbd7b6),
        new World(0xfffdf9ed,0xfff6e4b3,0xff71460f,0xff795723,0xfffffcf4,0xfff1e9d6,0xff403525,0xff77613a,0xffecd19a),
        new World(0xfffff3f7,0xfff5dce9,0xff8a2b55,0xff8b5069,0xfffff9fb,0xfff3e3eb,0xff412c3a,0xff79536a,0xffe8bccf),
        new World(0xfffff4f1,0xfff5d7d4,0xff922538,0xff864d50,0xfffffaf6,0xfff1e1dc,0xff3c2b23,0xff765744,0xffe0bda4)
    };
    static World world(Profile p){return WORLDS[Math.max(0,Math.min(WORLDS.length-1,p.pattern()))];}
    record Composition(int headerDp,int rightInsetDp,int seamDp,int sideMarginDp,int topMarginDp,int cornerDp,boolean centered){}
    private static final Composition BACKDROP_ONLY=new Composition(0,0,0,0,0,12,false);
    static Composition composition(Profile p){return BACKDROP_ONLY;}
    static EnvironmentTheme themeFor(Profile p){for(EnvironmentTheme t:ORDER)if(profile(t)==p)return t;return EnvironmentTheme.FOREST;}
    static int scenicImage(Profile p){return p.pattern()==0?R.drawable.gs_phuyen:p.image();}
    static Profile bannerProfile(){return BANNER;}
    static Profile profile(EnvironmentTheme theme){return switch(theme==null?EnvironmentTheme.FOREST:theme){
        case SEA->SEA;case MOUNTAIN->MOUNTAIN;case FOREST->FOREST;case COUNTRYSIDE->COUNTRYSIDE;case FLOWERS->FLOWERS;case HERITAGE->HERITAGE;};}
    static int page(EnvironmentTheme theme){for(int i=0;i<ORDER.length;i++)if(ORDER[i]==theme)return i;return 0;}
    static EnvironmentTheme selectedTheme(String mode,String theme){
        // Legacy automatic assignments were never a user's explicit choice. Default to forest on first launch/update.
        return "manual".equals(mode)||"auto".equals(mode)?restored(theme):EnvironmentTheme.FOREST;
    }
    static EnvironmentTheme last(Context c){
        var prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        return selectedTheme(prefs.getString("landscape_mode",null),prefs.getString("landscape_theme","FOREST"));
    }
    static boolean autoEnabled(Context c){return "auto".equals(c.getSharedPreferences("display",Context.MODE_PRIVATE).getString("landscape_mode","manual"));}
    static void initializeChoice(Context c){
        var prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        if(!prefs.contains("landscape_mode"))prefs.edit().putString("landscape_mode","manual").putString("landscape_theme",EnvironmentTheme.FOREST.name()).apply();
    }
    static void choose(Context c,EnvironmentTheme theme){
        if(theme==null)return;
        c.getSharedPreferences("display",Context.MODE_PRIVATE).edit().putString("landscape_mode","manual").putString("landscape_theme",theme.name()).apply();
    }
    static void chooseAutomatic(Context c){
        EnvironmentTheme current=last(c);
        c.getSharedPreferences("display",Context.MODE_PRIVATE).edit().putString("landscape_mode","auto").putString("landscape_theme",current.name()).apply();
    }
    static EnvironmentTheme restored(String value){
        try{return EnvironmentTheme.valueOf(value);}catch(Exception ignored){return EnvironmentTheme.FOREST;}
    }
    static EnvironmentTheme itineraryContext(String title,String destination){
        EnvironmentTheme t=EnvironmentTheme.detect(title);
        return t!=null?t:EnvironmentTheme.explicitAmbiguous(title)?null:EnvironmentTheme.detect(destination);
    }
    static void activateContext(Context c,EnvironmentTheme theme){
        if(!autoEnabled(c)||theme==null||theme==last(c))return;
        interest(c,theme);observed(c,theme);
    }
    static void remember(Context c,EnvironmentTheme theme){
        if(autoEnabled(c)&&theme!=null)c.getSharedPreferences("display",Context.MODE_PRIVATE).edit().putString("landscape_theme",theme.name()).apply();
    }
    static void interest(Context c,EnvironmentTheme theme) {recordInterest(c,theme,2,true);}
    static void recordInterest(Context c,EnvironmentTheme theme,int weight,boolean prioritize){
        if(theme==null||!autoEnabled(c))return;
        var prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        String key="landscape_interest_"+theme.name();
        var editor=prefs.edit().putInt(key,Math.min(16,Math.min(16,prefs.getInt(key,0))+Math.max(0,weight)));
        if(prioritize)for(EnvironmentTheme other:ORDER)if(other!=theme){String k="landscape_interest_"+other.name();editor.putInt(k,Math.max(0,Math.min(16,prefs.getInt(k,0))-2));}
        if(prioritize)editor.putString("landscape_latest_interest",theme.name()).putBoolean("landscape_recent_interest",true);
        editor.apply();
    }
    static void observed(Context c,EnvironmentTheme theme){
        if(theme==null||!autoEnabled(c))return;
        var prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        String key="landscape_seen_"+theme.name();
        prefs.edit().putInt(key,prefs.getInt(key,0)+1).putString("landscape_theme",theme.name()).apply();
    }
    private static boolean entered;
    static EnvironmentTheme entry(Context c){
        // Restart, return to app and an idle home are not contextual interactions.
        // Restore the actual last identity, rather than randomly exposing a new theme.
        entered=true;initializeChoice(c);
        return last(c);
    }
    static int leastSeen(int[] counts){
        int winner=0;for(int i=1;i<counts.length;i++)if(counts[i]<counts[winner])winner=i;return winner;
    }
    static EnvironmentTheme dominant(java.util.List<CatalogItem> items) {
        int[] count=new int[ORDER.length];int known=0;
        for(CatalogItem item:items){EnvironmentTheme t=ofItem(item);if(t!=null){count[page(t)]++;known++;}}
        if(known==0 || known*2<items.size())return null;
        int winner=0;for(int i=1;i<count.length;i++)if(count[i]>count[winner])winner=i;
        if(count[winner]*3<known*2)return null;
        return ORDER[winner];
    }
    static float[] rgb(int value){return new float[]{Color.red(value)/255f,Color.green(value)/255f,Color.blue(value)/255f};}
    /** Resolve a mixed landscape only from strong accumulated relevant engagement.
     * No evidence means no switch. A clicked unambiguous item always wins over history. */
    static EnvironmentTheme selectRelevant(java.util.Set<EnvironmentTheme> candidates,int[] scores){
        if(candidates==null||candidates.size()<2||scores==null||scores.length!=ORDER.length)return null;
        EnvironmentTheme winner=null;int best=0,runner=0;
        for(EnvironmentTheme t:candidates){int value=scores[page(t)];if(value>best){runner=best;best=value;winner=t;}else runner=Math.max(runner,value);}
        return best>=4&&best-runner>=3?winner:null;
    }
    private static void addGroup(int[] total,int weight,String... fields){
        int[] group=new int[ORDER.length];
        for(String field:fields){int[] raw=EnvironmentTheme.evidence(field);for(int i=0;i<ORDER.length;i++)group[i]=Math.max(group[i],raw[ORDER[i].ordinal()]);}
        for(int i=0;i<total.length;i++)total[i]+=weight*group[i];
    }
    private static void addGroupList(int[] total,int weight,java.util.List<String> fields){if(fields!=null)addGroup(total,weight,fields.toArray(new String[0]));}
    static int[] itemEvidence(CatalogItem item){
        int[] scores=new int[ORDER.length];if(item==null)return scores;
        addGroup(scores,3,item.getDisplayTitle());
        addGroup(scores,2,item.style,item.type);
        addGroup(scores,2,item.description);
        addGroupList(scores,2,item.highlights);addGroupList(scores,1,item.tags);
        addGroup(scores,1,item.destination,item.address);
        // Service list responses often lack a top-level description; the actual neighborhood lives in current_data.
        if(item.currentData!=null){
            addGroup(scores,2,item.currentData.areaDescription,item.currentData.address);
            java.util.List<String> context=new java.util.ArrayList<>();
            if(item.currentData.nearby!=null)context.addAll(item.currentData.nearby);
            if(item.currentData.nearbyGroups!=null)for(var g:item.currentData.nearbyGroups)if(g!=null&&g.items!=null)for(var place:g.items)if(place!=null)context.add(place.name);
            if(item.currentData.greenFeatures!=null)for(var f:item.currentData.greenFeatures)if(f!=null){context.add(f.title);context.add(f.description);}
            addGroupList(scores,1,context);
        }
        return scores;
    }
    static EnvironmentTheme bestEvidence(int[] scores){
        int best=-1,second=0;for(int i=0;i<scores.length;i++){if(best<0||scores[i]>scores[best]){if(best>=0)second=scores[best];best=i;}else second=Math.max(second,scores[i]);}
        return best>=0&&scores[best]>=6&&scores[best]-second>=3?ORDER[best]:null;
    }
    static java.util.EnumSet<EnvironmentTheme> relevantCandidates(int[] scores){
        int max=0;for(int x:scores)max=Math.max(max,x);var set=java.util.EnumSet.noneOf(EnvironmentTheme.class);
        if(max>=6)for(int i=0;i<scores.length;i++)if(scores[i]>=6&&max-scores[i]<=2)set.add(ORDER[i]);return set;
    }
    static EnvironmentTheme balancedRelevant(java.util.Set<EnvironmentTheme> candidates,int[] history,int[] seen,EnvironmentTheme current){
        if(candidates==null||candidates.isEmpty())return null;
        if(candidates.size()==1)return candidates.iterator().next();
        EnvironmentTheme preferred=selectRelevant(candidates,history);if(preferred!=null)return preferred;
        // Do not change a relevant theme just to balance statistics. Only balance a genuine tie on a new deliberate choice.
        EnvironmentTheme winner=null;
        for(EnvironmentTheme t:ORDER)if(candidates.contains(t)&&(winner==null||seen[page(t)]<seen[page(winner)]))winner=t;
        if(candidates.contains(current)&&seen[page(current)]<=seen[page(winner)]+1)return current;
        return winner;
    }
    static EnvironmentTheme resolveItem(Context c,CatalogItem item){
        if(item==null||!autoEnabled(c))return null;int[] evidence=itemEvidence(item);EnvironmentTheme direct=bestEvidence(evidence);if(direct!=null)return direct;
        var candidates=relevantCandidates(evidence);
        if(candidates.isEmpty()&&(item.isTour||item.isLodging()||"attraction".equals(item.type)||"food".equals(item.type)))candidates=destinationOptions(item.destination);
        var prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        int[] scores=new int[ORDER.length],seen=new int[ORDER.length];for(int i=0;i<ORDER.length;i++){scores[i]=prefs.getInt("landscape_interest_"+ORDER[i].name(),0);seen[i]=prefs.getInt("landscape_seen_"+ORDER[i].name(),0);}
        return balancedRelevant(candidates,scores,seen,last(c));
    }
    static EnvironmentTheme ofItem(CatalogItem item){return bestEvidence(itemEvidence(item));}
    /** Normal travel phrasing like 'tour Da Lat' is a destination request, not a theme keyword. */
    static String travelQuery(String value){
        String q=EnvironmentTheme.normalize(value);
        return q.replaceFirst("^(?:tour du lich|tour|du lich|chuyen di|dia diem du lich|dia diem)\\s+", "");
    }
    static EnvironmentTheme destinationContext(String place){
        String q=travelQuery(place);
        return switch(q){
            case "phu yen","phu quoc","nha trang","ha long","ly son","con dao" -> EnvironmentTheme.SEA;
            case "sa pa","sapa","ha giang","dong van","fansipan" -> EnvironmentTheme.MOUNTAIN;
            case "hoi an","pho co hoi an","hue","co do hue" -> EnvironmentTheme.HERITAGE;
            case "can tho","cho noi cai rang","tra que" -> EnvironmentTheme.COUNTRYSIDE;
            case "can gio","cuc phuong","cat tien","u minh" -> EnvironmentTheme.FOREST;
            default -> EnvironmentTheme.detect(place);
        };
    }
    /** A locality can support several environments. Never force a province into one nature theme. */
    static java.util.EnumSet<EnvironmentTheme> destinationOptions(String place){
        String q=travelQuery(place);
        return switch(q){
            case "da lat","dalat" -> java.util.EnumSet.of(EnvironmentTheme.FOREST,EnvironmentTheme.MOUNTAIN,EnvironmentTheme.FLOWERS,EnvironmentTheme.COUNTRYSIDE);
            case "ninh binh" -> java.util.EnumSet.of(EnvironmentTheme.MOUNTAIN,EnvironmentTheme.COUNTRYSIDE,EnvironmentTheme.HERITAGE,EnvironmentTheme.FOREST);
            case "sa pa","sapa","ha giang","dong van","cao bang" -> java.util.EnumSet.of(EnvironmentTheme.MOUNTAIN,EnvironmentTheme.COUNTRYSIDE,EnvironmentTheme.FOREST);
            case "buon ma thuot" -> java.util.EnumSet.of(EnvironmentTheme.MOUNTAIN,EnvironmentTheme.COUNTRYSIDE,EnvironmentTheme.FOREST);
            case "hoi an","da nang hoi an","da nang" -> java.util.EnumSet.of(EnvironmentTheme.HERITAGE,EnvironmentTheme.SEA,EnvironmentTheme.COUNTRYSIDE);
            case "cat ba" -> java.util.EnumSet.of(EnvironmentTheme.SEA,EnvironmentTheme.FOREST,EnvironmentTheme.MOUNTAIN);
            case "an giang" -> java.util.EnumSet.of(EnvironmentTheme.COUNTRYSIDE,EnvironmentTheme.MOUNTAIN,EnvironmentTheme.HERITAGE);
            case "ben tre","can tho" -> java.util.EnumSet.of(EnvironmentTheme.COUNTRYSIDE,EnvironmentTheme.FOREST);
            case "moc chau" -> java.util.EnumSet.of(EnvironmentTheme.FLOWERS,EnvironmentTheme.COUNTRYSIDE,EnvironmentTheme.MOUNTAIN);
            default -> {EnvironmentTheme t=destinationContext(place);yield t==null?java.util.EnumSet.noneOf(EnvironmentTheme.class):java.util.EnumSet.of(t);}
        };
    }
    static java.util.EnumSet<EnvironmentTheme> resultCandidates(java.util.List<CatalogItem> rows){
        float[] count=new float[ORDER.length];int known=0;java.util.HashSet<String> seen=new java.util.HashSet<>();
        for(CatalogItem item:rows){if(item==null)continue;String key=EnvironmentTheme.normalize(item.getDisplayTitle()).replace(" ban sao","")+":"+EnvironmentTheme.normalize(item.destination);if(!seen.add(key))continue;
            int[] evidence=itemEvidence(item);EnvironmentTheme strong=bestEvidence(evidence);if(strong!=null){count[page(strong)]+=1f;known++;continue;}
            var options=relevantCandidates(evidence);if(!options.isEmpty()){known++;for(EnvironmentTheme option:options)count[page(option)]+=1f/options.size();}
        }
        var set=java.util.EnumSet.noneOf(EnvironmentTheme.class);if(known==0)return set;
        float max=0;for(float x:count)max=Math.max(max,x);
        // If several genuinely relevant environments have comparable support, retain/tie-break using interaction history.
        for(int i=0;i<count.length;i++)if(count[i]>0&&count[i]>=max*.70f&&count[i]>=known*.20f)set.add(ORDER[i]);
        return set;
    }
    static EnvironmentTheme searchTheme(Context c,String query,java.util.List<CatalogItem> rows){
        if(!autoEnabled(c)||query==null||travelQuery(query).isEmpty()||rows==null||rows.isEmpty()||EnvironmentTheme.explicitAmbiguous(query))return null;
        EnvironmentTheme intent=EnvironmentTheme.detect(query);if(intent!=null)return intent;
        var candidates=resultCandidates(rows);EnvironmentTheme place=destinationContext(query);
        // An explicitly selected destination is real context even when its catalog has fewer tours for one theme.
        String named=travelQuery(query);boolean locationSearch=false;
        for(CatalogItem item:rows)if(item!=null&&item.destination!=null&&EnvironmentTheme.normalize(item.destination).equals(named)){locationSearch=true;break;}
        if(locationSearch)candidates.addAll(destinationOptions(query));
        if(place!=null&&(!locationSearch||destinationOptions(query).size()<=1)&&(candidates.isEmpty()||candidates.contains(place)))return place;
        if(candidates.isEmpty())return null;
        var prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);int[] history=new int[ORDER.length],seen=new int[ORDER.length];
        for(int i=0;i<ORDER.length;i++){history[i]=prefs.getInt("landscape_interest_"+ORDER[i].name(),0);seen[i]=prefs.getInt("landscape_seen_"+ORDER[i].name(),0);}
        return balancedRelevant(candidates,history,seen,last(c));
    }
    static boolean matches(CatalogItem item,String query){
        if(item==null)return false;
        EnvironmentTheme q=EnvironmentTheme.detect(query);
        String normalized=travelQuery(query);
        for(String value:new String[]{item.getDisplayTitle(),item.destination,item.description,item.style}){
            if(value==null)continue;
            if(q==null&&EnvironmentTheme.normalize(value).contains(normalized))return true;
            if(q!=null&&(EnvironmentTheme.matches(query,value)||(!normalized.equals(EnvironmentTheme.normalize(query))&&EnvironmentTheme.normalize(value).contains(normalized))))return true;
        }
        if(item.highlights!=null)for(String value:item.highlights)if(EnvironmentTheme.matches(query,value)||(value!=null&&!normalized.isEmpty()&&EnvironmentTheme.normalize(value).contains(normalized)))return true;
        if(item.tags!=null)for(String value:item.tags)if(EnvironmentTheme.matches(query,value))return true;
        if(item.currentData!=null&&item.currentData.areaDescription!=null&&q==null&&EnvironmentTheme.normalize(item.currentData.areaDescription).contains(normalized))return true;
        return false;
    }
}
