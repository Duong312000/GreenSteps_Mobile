package com.greensteps.mobile.ui;

import java.text.Normalizer;
import java.util.Locale;

/** Landscape preference, independent of graphics/UI or Android. */
public enum EnvironmentTheme {
    SEA("Bi\u1ec3n", "H\u01a1i th\u1edf c\u1ee7a bi\u1ec3n", "bi\u1ec3n", new String[]{"bien", "bai bien", "bo bien", "ven bien", "dao", "vinh", "bai cat", "san ho"}, new String[]{"phu quoc", "ly son", "con dao", "vinh ha long", "cu lao cham", "mui dien", "ganh da dia", "bai mon", "bai xep", "hon yen", "dam o loan", "vinh lan ha", "nhat tu son", "my khe", "cat ba", "an bang", "bai san ho"}),
    MOUNTAIN("N\u00fai", "Qua nh\u1eefng tri\u1ec1n n\u00fai", "n\u00fai", new String[]{"nui", "doi nui", "cao nguyen", "deo", "dinh nui", "thung lung"}, new String[]{"fansipan", "deo ma pi leng", "langbiang", "ba na hills", "cau vang", "cau dat", "doi may", "cao nguyen da dong van", "hem tu san", "ngu hanh son", "ban gioc", "nui cam", "nui sap"}),
    FOREST("R\u1eebng", "L\u1eafng nghe r\u1eebng xanh", "r\u1eebng", new String[]{"rung", "rung thong", "rung nguyen sinh", "rung ngap man", "vuon quoc gia", "tan cay", "rung tre"}, new String[]{"cuc phuong", "cat tien", "u minh", "can gio", "rung dua bay mau", "thac datanla", "rung thong linh kien"}),
    COUNTRYSIDE("\u0110\u1ed3ng qu\u00ea", "B\u00ecnh y\u00ean gi\u1eefa \u0111\u1ed3ng qu\u00ea", "\u0111\u1ed3ng qu\u00ea", new String[]{"dong que", "canh dong", "ruong lua", "ruong bac thang", "lang que", "nong thon", "lang nong nghiep", "nong trai", "doi che", "mien que", "mua vang"}, new String[]{"ruong bac thang mu cang chai", "lang nong nghiep", "tra que", "cho noi cai rang", "lang thuy bieu"}),
    HERITAGE("L\u1ec5 h\u1ed9i", "D\u1ea5u x\u01b0a c\u00f2n l\u01b0u", "di s\u1ea3n", new String[]{"di san", "pho co", "co do", "di tich", "lang co", "kien truc co", "thanh co", "den chua", "le hoi", "den long", "hoa dang", "le hoi van hoa", "hoi xuan", "tet truyen thong"}, new String[]{"pho co hoi an", "co do hue", "thanh dia my son", "lang co duong lam", "kinh thanh hue", "thap nhan", "chua linh phuoc", "thien vien truc lam", "pho hoi", "ca hue"}),
    FLOWERS("M\u00f9a hoa", "Ch\u1ea1m v\u00e0o m\u00f9a hoa n\u1edf", "m\u00f9a hoa", new String[]{"canh dong hoa", "hoa anh dao", "mai anh dao", "cam tu cau", "vuon hoa", "hoa dao", "mua hoa", "vuon hong", "hoa tam giac mach", "hoa cai", "hoa da quy", "da quy", "lavender", "sac hoa", "hoa no", "flower garden", "bloom"}, new String[]{});

    public final String label;
    public final String caption;
    public final String genericQuery;
    private final String[] landscapeWords, places;
    EnvironmentTheme(String label,String caption,String genericQuery,String[] landscapeWords,String[] places){
        this.label=label;this.caption=caption;this.genericQuery=genericQuery;this.landscapeWords=landscapeWords;this.places=places;
    }

    static String normalize(String value){
        if(value==null)return "";
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT),Normalizer.Form.NFD)
            .replaceAll("\\p{M}+","").replace('\u0111','d').replaceAll("[^a-z0-9]+"," ").trim();
    }
    private static boolean phrase(String normalized,String words){return !words.isEmpty()&&(" "+normalized+" ").contains(" "+words+" ");}
    private static String removePhrase(String normalized,String words){return (" "+normalized+" ").replace(" "+words+" "," ").trim();}
    private static String explicitText(String input){
        if(input==null)return "";
        // 'bi?n' (border, not bi?n), 'bi?n' and ASCII names are not sea signals.
        String raw=Normalizer.normalize(input.toLowerCase(Locale.ROOT),Normalizer.Form.NFC);
        raw=raw.replaceAll("(?<![\\p{L}])(?:bi\u00ean|bi\u1ebfn|bi\u1ebfn)(?![\\p{L}])"," ");
        raw=raw.replaceAll("(?<![\\p{L}])(?:h\u00f2a|ho\u00e0)(?![\\p{L}])"," ");
        String text=normalize(raw);
        for(String name:new String[]{"bien hoa","dien bien","ha bien","bien gioi","bien ban","bien phap","bien dong","bien tap","dao tao","dao dien","dao duc","deo khau trang"})text=removePhrase(text,name);
        return text;
    }
    private static EnvironmentTheme uniqueLandscape(String normalized){
        EnvironmentTheme found=null;
        String remaining=normalized;
        // A complete flower phrase is more specific than its constituent words, e.g. fields and peach blossoms.
        for(String word:FLOWERS.landscapeWords)if(phrase(remaining,word)){found=FLOWERS;remaining=removePhrase(remaining,word);}
        for(EnvironmentTheme t:values())if(t!=FLOWERS)for(String word:t.landscapeWords)if(phrase(remaining,word)){
            if(found!=null&&found!=t)return null;found=t;break;
        }
        return found;
    }
    static java.util.EnumSet<EnvironmentTheme> explicitCandidates(String input){
        String remaining=explicitText(input);
        java.util.EnumSet<EnvironmentTheme> result=java.util.EnumSet.noneOf(EnvironmentTheme.class);
        for(String word:FLOWERS.landscapeWords)if(phrase(remaining,word)){result.add(FLOWERS);remaining=removePhrase(remaining,word);}
        for(EnvironmentTheme theme:values())if(theme!=FLOWERS)for(String word:theme.landscapeWords)if(phrase(remaining,word)){result.add(theme);break;}
        return result;
    }
    static boolean explicitAmbiguous(String input){return explicitCandidates(input).size()>1;}
    public static EnvironmentTheme detect(String query){
        String text=explicitText(query), normal=normalize(query);
        EnvironmentTheme explicit=uniqueLandscape(text);
        if(explicit!=null)return explicit;
        // Mixed landscape terms remain ambiguous, rather than guessing from a province.
        for(EnvironmentTheme t:values())for(String word:t.landscapeWords)if(phrase(text,word))return null;
        // Every environment uses the same confidence rule: high-specificity
        // spatial/experience evidence may stand alone; weaker activity cues must
        // accumulate and beat the next best alternative. No province-only guessing.
        EnvironmentTheme best=null;
        int highest=0,second=0;
        for(EnvironmentTheme t:values()){
            int score=0;
            for(String name:t.places)if(phrase(normal,name)){score+=3;break;}
            for(String signal:t.strongExperience())if(phrase(text,signal)){score+=3;break;}
            for(String signal:t.weakExperience())if(phrase(text,signal))score++;
            if(score>highest){second=highest;highest=score;best=t;}else if(score>second)second=score;
        }
        return highest>=3&&highest-second>=2?best:null;
    }
    private String[] strongExperience(){
        return switch(this){
            case SEA->new String[]{"lan san ho","lan bien","tam bien","luot song","du thuyen ven bo","tau ra dao","ngam san ho","nghi duong ven nuoc","lang chai","ven bo bien","hai dang","snorkeling","coastal retreat","beach resort","dao ngoc","ghenh da ven bien"};
            case MOUNTAIN->new String[]{"san may","chinh phuc dinh","leo nui","vuot deo","trekking cao nguyen","ngam binh minh tren dinh","duong nui","canh doi nui","ruong bac thang tren nui","hem nui","vach da","view nui","doi may","mountain view","cao nguyen da"};
            case FOREST->new String[]{"di bo giua tan cay","kham pha he sinh thai","canh rung xanh","tham thac trong rung","quan sat dong vat hoang da","duong mon","tham hiem thien nhien","forest retreat","pine hill","pine forest","rung dua","rung ngap man","tham rung","du lich vuon quoc gia","eco forest","tham thac","forest resort","khu bao ton thien nhien","eco lodge giua rung","tram giua rung","tham quan thac","duong di bo thien nhien"};
            case COUNTRYSIDE->new String[]{"farmstay","hai trai cay","thu hoach lua","lam nong","trai nghiem lang nghe","vuon trai cay","hai dau","mua lua chin","mien vuon","cho noi","lang rau","vuon sinh hoc","workshop ca phe","nong trai ca phe","lam vuon","vuon dau","vuon rau","nong nghiep dia phuong","miệt vườn","lang gom","cho noi song nuoc","lang rau truyen thong","workshop nong nghiep","countryside homestay","vuon huu co","trai nghiem song nuoc"};
            case FLOWERS->new String[]{"ngam hoa","ngam sac hoa","chup anh vuon hoa","le hoi hoa","mua hoa no","san hoa","chup anh hoa","canh hoa","lang hoa","vuon hoa thanh pho","vuon hoa hong","ngam mai anh dao","flower festival","flower field","du lich lang man","hen ho","cap doi","honeymoon","tour sinh thai da lat lang man","san anh","chup anh ky niem","vuon hoa anh dao","hoa vien","danh thang hoa"};
            case HERITAGE->new String[]{"bao tang","lich su kien truc","tham chua","kham pha lich su","tham den","khu pho co","kham pha kien truc","le hoi truyen thong","nghe ca hue","cho dem van hoa","van hoa ban dia","van hoa cham","van hoa dan toc","di bo pho co","kien truc di san","nghe nhac dan toc","am nhac truyen thong","hoa dang","den long","cho dem","am thuc truyen thong","lang van hoa","pho di bo","workshop thu cong","le hoi dia phuong","cho truyen thong"};
        };
    }
    private String[] weakExperience(){
        return switch(this){
            case SEA->new String[]{"hai san","tau thuyen","cheo sup","hoang hon","tam nang","sailing","ven nuoc","bo cat","du thuyen","san ho","sea view"};
            case MOUNTAIN->new String[]{"trekking","leo doi","do cao","cam trai","binh minh","chinh phuc","hang dong","view doi","duong deo","may som","doi"};
            case FOREST->new String[]{"cam trai","di suoi","thac nuoc","thien nhien","da ngoai","duong mon","sinh thai","ven ho","tan cay","tram quan sat"};
            case COUNTRYSIDE->new String[]{"homestay","nha vuon","nong san","lang nghe","nong nghiep","trai cay","ca phe","san vuon","huu co","song nuoc","lang"};
            case FLOWERS->new String[]{"chup anh","check in","mua xuan","hoa no","vuon","canh sac","lang man","mua hoa","hoa vien","khoi sac","chup anh ky niem"};
            case HERITAGE->new String[]{"le hoi","van hoa","lich su","lang nghe","kien truc","am thuc dia phuong","cho dem","bao tang","nghe thuat","ban dia","truyen thong"};
        };
    }
    /** Independent evidence for item metadata. At most one strong score per field prevents keyword spam. */
    static int[] evidence(String input){
        int[] out=new int[values().length];if(input==null||input.trim().isEmpty())return out;
        String text=explicitText(input),plain=normalize(input);
        java.util.EnumSet<EnvironmentTheme> explicit=explicitCandidates(input);
        for(EnvironmentTheme t:values()){
            int score=explicit.contains(t)?4:0;
            for(String p:t.places)if(phrase(plain,p)){score=Math.max(score,4);break;}
            for(String p:t.strongExperience())if(phrase(text,p)){score=Math.max(score,3);break;}
            if(score==0){int weak=0;for(String p:t.weakExperience())if(phrase(text,p))weak++;score=Math.min(2,weak);}
            out[t.ordinal()]=score;
        }
        return out;
    }
    private boolean generic(String query){String clean=explicitText(query);for(String word:landscapeWords)if(word.equals(clean))return true;return false;}
    /** Plain phrase match first; expand only a generic landscape query, never a specific place/query. */
    public static boolean matches(String query,String haystack){
        String q=normalize(query), hay=normalize(haystack);if(q.isEmpty())return true;
        if(phrase(hay,q)) {
            // Accent-aware distinction for the common sea/border false positive.
            if("bien".equals(q)&&detect(query)==SEA&&detect(haystack)!=SEA)return false;
            if(FLOWERS.generic(query)&&detect(query)==FLOWERS&&detect(haystack)!=FLOWERS&& !phrase(explicitText(haystack),explicitText(query)))return false;
            return true;
        }
        EnvironmentTheme theme=detect(query);
        return theme!=null&&theme.generic(query)&&detect(haystack)==theme;
    }
}
