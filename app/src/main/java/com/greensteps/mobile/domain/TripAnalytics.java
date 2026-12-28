package com.greensteps.mobile.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import com.greensteps.mobile.domain.TripExpenseLedger.*;

/** Descriptive statistics only. Amounts are from the user's own ledger, never payment records. */
public final class TripAnalytics {
    private TripAnalytics(){}
    public static final class Spending {
        public long gross,refunds,net,personal,group,planned;
        public int entries;
        public final Map<String,Long> categories=new LinkedHashMap<>(),days=new TreeMap<>();
        public boolean budgetKnown(){return planned>=0;}
        public long remaining(){if(!budgetKnown())throw new IllegalStateException();return planned-net;}
        public int budgetProgress(){return planned<=0?(net>0?100:0):bar(net,planned);}
    }
    public static Spending spending(Book book,long planned){
        book.validate();Spending result=new Spending();result.planned=planned;
        for(String c:TripExpenseLedger.CATEGORIES)result.categories.put(c,0L);
        for(Expense e:book.expenses){
            if(e.deleted)continue;
            long refund=book.refundTotal(e.id),net=e.amount-refund;
            result.entries++;result.gross=Math.addExact(result.gross,e.amount);result.refunds=Math.addExact(result.refunds,refund);
            result.net=Math.addExact(result.net,net);
            if(e.personal)result.personal=Math.addExact(result.personal,net);else result.group=Math.addExact(result.group,net);
            result.categories.merge(e.category,net,Math::addExact);result.days.merge(e.date,net,Math::addExact);
        }
        return result;
    }
    public static int bar(long value,long max){if(value<=0||max<=0)return 0;if(value>=max)return 100;return (int)Math.round(100.0*value/max);}
    /** GreenSteps v1 seed factors, internal demonstration parameters, NOT independently validated. */
    public enum Fuel {
        PETROL("Xăng",192),DIESEL("Diesel",780),ELECTRIC("Điện",82),HUMAN("Đi bộ/xe đạp",8);
        public final String label;public final long gramsPerKm;
        Fuel(String label,long gramsPerKm){this.label=label;this.gramsPerKm=gramsPerKm;}
    }
    public static final String SOURCE="Bộ thông số kỹ thuật nội bộ GreenSteps v1 (seed-transport), chỉ để minh họa phép tính.";
    public static final String SCOPE="Ước tính năng lượng vận hành và cung ứng năng lượng; không gồm sản xuất xe và hạ tầng. Không phải chứng nhận môi trường hoặc phát thải thực đo.";
    public static final class Leg {
        public String id,title;
        public Fuel fuel;
        public long metres;
        public Leg(){}
        public Leg(String id,String title,Fuel fuel,long metres){this.id=id;this.title=title;this.fuel=fuel;this.metres=metres;}
    }
    public static final class Scenario {
        public int schema=1; public List<Leg> legs=new ArrayList<>();
        public void validate(){
            if(schema!=1||legs==null||legs.size()>100)throw new IllegalArgumentException("Kịch bản không hợp lệ.");
            Set<String> ids=new HashSet<>();
            for(Leg l:legs)if(l==null||l.id==null||!l.id.matches("[A-Za-z0-9_-]{1,100}")||!ids.add(l.id)||l.title==null||l.title.trim().isEmpty()||l.title.length()>120||l.fuel==null||l.metres<=0||l.metres>5_000_000L)throw new IllegalArgumentException("Chặng ước tính không hợp lệ.");
        }
        public void put(Leg leg){
            for(int i=0;i<legs.size();i++)if(Objects.equals(legs.get(i).id,leg.id)){legs.set(i,leg);validate();return;}
            legs.add(leg);validate();
        }
        public void remove(String id){legs.removeIf(leg->Objects.equals(leg.id,id));validate();}
        public long metres(){validate();long sum=0;for(Leg l:legs)sum=Math.addExact(sum,l.metres);return sum;}
        public Map<Fuel,Long> gramsByFuel(){validate();Map<Fuel,Long> result=new EnumMap<>(Fuel.class);for(Leg l:legs)result.merge(l.fuel,TripAnalytics.grams(l),Math::addExact);return result;}
        public long grams(){long total=0;for(long v:gramsByFuel().values())total=Math.addExact(total,v);return total;}
    }
    public static long grams(Leg l){return Math.addExact(Math.multiplyExact(l.metres,l.fuel.gramsPerKm),500)/1000;}
    public static long parseKm(String raw){
        if(raw==null||!raw.trim().matches("[0-9]{1,4}([.,][0-9]{1,3})?"))throw new IllegalArgumentException("Nhập km, tối đa 3 chữ số thập phân.");
        long metres=new BigDecimal(raw.trim().replace(',','.')).movePointRight(3).longValueExact();
        if(metres<=0||metres>5_000_000L)throw new IllegalArgumentException("Khoảng cách phải >0 và tối đa 5000 km/chặng.");
        return metres;
    }
    public static String km(long metres){return BigDecimal.valueOf(metres,3).stripTrailingZeros().toPlainString();}
    public static String kg(long grams){return BigDecimal.valueOf(grams,3).setScale(3,RoundingMode.UNNECESSARY).toPlainString();}
}
