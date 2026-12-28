package com.greensteps.mobile.domain;

import com.greensteps.mobile.domain.TripExpenseLedger.*;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Private aggregate only: no item IDs, labels from users, notes, participant IDs, or images. */
public final class TripExpenseCsv {
    public static final int MAX_ROWS=1000,MAX_BYTES=1024*1024;
    private TripExpenseCsv(){}
    public record Row(String date,String category,long gross,long refunded,long net){}
    public record Preview(List<Row> rows,long gross,long refunded,long net){}
    private record Key(String date,String category){}
    public static Preview preview(Book book){
        book.validate();Map<Key,long[]> rows=new TreeMap<>(Comparator.comparing(Key::date).thenComparing(Key::category));
        long gross=0,refund=0,net=0;
        for(Expense expense:book.expenses){
            if(expense.deleted)continue;
            long returned=book.refundTotal(expense.id),actual=expense.amount-returned;
            long[] values=rows.computeIfAbsent(new Key(expense.date,expense.category),k->new long[3]);
            values[0]=Math.addExact(values[0],expense.amount);values[1]=Math.addExact(values[1],returned);values[2]=Math.addExact(values[2],actual);
            gross=Math.addExact(gross,expense.amount);refund=Math.addExact(refund,returned);net=Math.addExact(net,actual);
        }
        if(rows.size()>MAX_ROWS)throw new IllegalArgumentException("Quá nhiều dòng để xuất CSV.");
        List<Row> result=new ArrayList<>();for(var e:rows.entrySet()){long[] n=e.getValue();result.add(new Row(e.getKey().date,e.getKey().category,n[0],n[1],n[2]));}
        return new Preview(Collections.unmodifiableList(new ArrayList<>(result)),gross,refund,net);
    }
    static String textCell(String raw){
        if(raw==null)raw="";
        // RFC4180 escaping is separate from spreadsheet formula protection.
        // Only trusted labels/date reach production. Still neutralize formula prefixes,
        // including hidden leading whitespace/control characters, defensively.
        String text=raw;int i=0;while(i<raw.length()&&(Character.isWhitespace(raw.charAt(i))||Character.isSpaceChar(raw.charAt(i))||Character.isISOControl(raw.charAt(i))||raw.charAt(i)=='\uFEFF'))i++;
        boolean unsafe=(!raw.isEmpty()&&(raw.charAt(0)=='\t'||raw.charAt(0)=='\r'||raw.charAt(0)=='\n'))||
                (i<raw.length()&&"=+-@".indexOf(raw.charAt(i))>=0);
        if(unsafe)text="'"+text;
        if(text.indexOf('"')>=0||text.indexOf(',')>=0||text.indexOf('\r')>=0||text.indexOf('\n')>=0)text="\""+text.replace("\"","\"\"")+"\"";
        return text;
    }
    public static byte[] encode(Preview preview){
        if(preview==null||preview.rows()==null||preview.rows().isEmpty()||preview.rows().size()>MAX_ROWS)throw new IllegalArgumentException("Chưa có dữ liệu để xuất CSV.");
        StringBuilder csv=new StringBuilder("\uFEFFngay,nhom_chi,gross_vnd,refund_vnd,net_vnd\r\n");
        long gross=0,refund=0,net=0;Set<Key> seen=new HashSet<>();
        for(Row row:preview.rows()){
            if(row==null||!TripExpenseLedger.validDate(row.date())||!TripExpenseLedger.CATEGORIES.contains(row.category())||
                    row.gross()<=0||row.refunded()<0||row.net()<0||row.refunded()>row.gross()||row.net()!=row.gross()-row.refunded()||!seen.add(new Key(row.date(),row.category())))throw new IllegalArgumentException("Dữ liệu CSV không hợp lệ.");
            gross=Math.addExact(gross,row.gross());refund=Math.addExact(refund,row.refunded());net=Math.addExact(net,row.net());
            csv.append(textCell(row.date())).append(',').append(textCell(row.category())).append(',').append(row.gross()).append(',').append(row.refunded()).append(',').append(row.net()).append("\r\n");
        }
        if(gross!=preview.gross()||refund!=preview.refunded()||net!=preview.net())throw new IllegalArgumentException("Tổng CSV không khớp sổ.");
        byte[] bytes=csv.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES)throw new IllegalArgumentException("Tệp CSV vượt giới hạn 1 MB.");
        return bytes;
    }
}
