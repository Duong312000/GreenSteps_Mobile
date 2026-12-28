package com.greensteps.mobile.domain;

import java.math.BigInteger;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.*;

/** Device-local travel accounting; never a payment API or an authoritative order record.
 * Each change is persisted as one document by TripWorkspace. Positive VND integers only. */
public final class TripExpenseLedger {
    public static final String SELF = "self";
    public static final long MAX_AMOUNT = 1_000_000_000_000L;
    public static final int MAX_ROWS = 1000, MAX_PEOPLE = 50;
    public static final List<String> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            "Ăn uống", "Lưu trú", "Đi lại", "Vé & trải nghiệm", "Mua sắm", "Khác"));
    public enum Split { EQUAL, FIXED, WEIGHT }
    public enum OrderStage { DEPOSIT, BALANCE, FULL }
    public enum SettlementState { PENDING, CONFIRMED, REJECTED, VOID }

    public static final class Person {
        public String id, label;
        public boolean archived;
        public Person() {}
        Person(String id,String label){this.id=id;this.label=label;}
    }
    public static final class Share {
        public String person;
        public long amount;
        public Share(){}
        public Share(String person,long amount){this.person=person;this.amount=amount;}
    }
    public static final class Expense {
        public String id, title, date, time, category, payer, note, stopId, stopName, orderRef, receiptId;
        public OrderStage orderStage;
        public boolean orderManuallyConfirmed;
        public long amount;
        public boolean personal, deleted;
        public Split method = Split.EQUAL;
        public int version = 1;
        public List<Share> shares = new ArrayList<>();
        public Expense(){}
    }
    public static final class Refund {
        public String id, expenseId, date, note;
        public long amount;
        public boolean voided;
        public int version=1;
        public Refund(){}
    }
    public static final class Settlement {
        public String id, from, to, date, note;
        public long amount;
        public boolean overpayment;
        public int version=1;
        public SettlementState state=SettlementState.PENDING;
        public Settlement(){}
    }
    public static final class Audit {
        public String action,id;
        public long at;
        public int version;
        public Audit(){}
        Audit(String action,String id,int version){this.action=action;this.id=id;this.version=version;this.at=System.currentTimeMillis();}
    }
    public static final class Transfer {
        public final String from,to;
        public final long amount;
        Transfer(String from,String to,long amount){this.from=from;this.to=to;this.amount=amount;}
    }
    public static final class Book {
        public int schema = 1;
        public List<Person> people = new ArrayList<>();
        public List<Expense> expenses = new ArrayList<>();
        public List<Refund> refunds = new ArrayList<>();
        public List<Settlement> settlements = new ArrayList<>();
        public List<Audit> audit = new ArrayList<>();
        public Book(){}
        public static Book fresh(){Book b=new Book();b.people.add(new Person(SELF,"Tôi"));return b;}
        /** Missing/corrupt docs are never silently treated as empty in UI. */
        public void validate(){
            if(schema!=1||people==null||expenses==null||refunds==null||settlements==null||audit==null) fail("Sổ chi tiêu không hợp lệ.");
            if(people.size()>MAX_PEOPLE||expenses.size()>MAX_ROWS||refunds.size()>MAX_ROWS||settlements.size()>MAX_ROWS) fail("Sổ đã vượt giới hạn.");
            Set<String> ids=new HashSet<>();
            for(Person p:people){
                if(p==null||!validId(p.id)||!ids.add(p.id)||!validText(p.label,80))fail("Danh sách thành viên không hợp lệ.");
            }
            Person me=findPerson(SELF);if(me==null||me.archived)fail("Thiếu thành viên Tôi.");
            ids.clear();
            Set<String> receiptIds=new HashSet<>();
            for(Expense e:expenses){if(e==null||!ids.add(e.id))fail("Khoản chi trùng.");validateExpense(e,false);validateOrderReference(e,e.id);if(e.receiptId!=null&&!receiptIds.add(e.receiptId))fail("Ảnh hóa đơn trùng liên kết.");}
            for(Refund r:refunds){if(r==null||!validId(r.id)||!ids.add(r.id)||findExpense(r.expenseId)==null||r.amount<=0||r.amount>MAX_AMOUNT||!validDate(r.date)||r.version<1||!optionalText(r.note,500))fail("Khoản hoàn không hợp lệ.");}
            for(Expense e:expenses){long refunded=refundTotal(e.id);if(refunded>e.amount||e.deleted&&refunded!=0)fail("Tổng hoàn vượt khoản gốc.");}
            for(Settlement s:settlements){if(s==null||!validId(s.id)||!ids.add(s.id)||findPerson(s.from)==null||findPerson(s.to)==null||Objects.equals(s.from,s.to)||s.amount<=0||s.amount>MAX_AMOUNT||s.version<1||s.state==null||!validDate(s.date)||!optionalText(s.note,500))fail("Hoàn trả không hợp lệ.");}
            balances();
        }
        public Person findPerson(String id){if(id==null)return null;for(Person p:people)if(id.equals(p.id))return p;return null;}
        public Expense findExpense(String id){if(id==null)return null;for(Expense e:expenses)if(id.equals(e.id))return e;return null;}
        public Refund findRefund(String id){if(id==null)return null;for(Refund r:refunds)if(id.equals(r.id))return r;return null;}
        public Settlement findSettlement(String id){if(id==null)return null;for(Settlement s:settlements)if(id.equals(s.id))return s;return null;}
        public String label(String id){Person p=findPerson(id);return p==null?"Thành viên không xác định":p.label+(p.archived?" (đã rời)":"");}
        public List<Person> activePeople(){List<Person> out=new ArrayList<>();for(Person p:people)if(!p.archived)out.add(p);return out;}
        public void addPerson(String id,String label){
            if(!validId(id)||SELF.equals(id))fail("Mã thành viên không hợp lệ.");
            label=clean(label,80,"Nhập tên thành viên.");
            Person prior=findPerson(id);if(prior!=null){if(prior.label.equals(label))return;fail("Mã thành viên đã tồn tại.");}
            if(people.size()>=MAX_PEOPLE)fail("Tối đa "+MAX_PEOPLE+" thành viên.");
            for(Person p:people)if(p.label.equalsIgnoreCase(label))fail("Tên này đã được dùng; hãy phân biệt tên để tránh nhầm.");
            people.add(new Person(id,label));audit("person-add",id,1);
        }
        public void archivePerson(String id,boolean archive){
            Person p=findPerson(id);if(p==null||SELF.equals(id))fail("Không thể thay đổi thành viên này.");
            if(p.archived==archive)return;p.archived=archive;audit(archive?"person-archive":"person-restore",id,1);
        }
        private void validateExpense(Expense e,boolean activeRequired){
            if(e==null||!validId(e.id)||!validText(e.title,120)||!validDate(e.date)||!validTime(e.time)||!CATEGORIES.contains(e.category)||e.amount<=0||e.amount>MAX_AMOUNT||e.version<1||e.method==null||!optionalText(e.note,500)||!optionalText(e.stopId,150)||!optionalText(e.stopName,150))fail("Kiểm tra mô tả, ngày giờ và số tiền.");
            Person payer=findPerson(e.payer);
            if(payer==null||activeRequired&&payer.archived)fail("Người trả không hợp lệ.");
            if(e.shares==null||e.shares.isEmpty()||e.shares.size()>MAX_PEOPLE)fail("Chọn ít nhất một người chịu khoản chi.");
            long sum=0;Set<String> used=new HashSet<>();
            for(Share s:e.shares){
                if(s==null||s.person==null||s.amount<0||!used.add(s.person))fail("Phần chia không hợp lệ.");
                Person person=findPerson(s.person);
                if(person==null||activeRequired&&person.archived)fail("Thành viên không hợp lệ.");
                sum=Math.addExact(sum,s.amount);
            }
            if(sum!=e.amount)fail("Tổng các phần chia phải bằng số tiền.");
            if(!optionalText(e.receiptId,100)||e.receiptId!=null&&!validId(e.receiptId))fail("Ảnh hóa đơn không hợp lệ.");
            if(e.orderRef!=null&&!e.orderRef.isEmpty()){if(!e.orderRef.matches("[A-Za-z0-9._:-]{1,120}")||e.orderStage==null||!e.orderManuallyConfirmed)fail("Mã đơn và xác nhận số tiền thực trả không hợp lệ.");}
            else if(e.orderStage!=null||e.orderManuallyConfirmed)fail("Thiếu mã đơn.");
            if(e.personal&&(!SELF.equals(e.payer)||e.shares.size()!=1||!SELF.equals(e.shares.get(0).person)))fail("Khoản riêng chỉ dành cho Tôi.");
        }
        private void validateOrderReference(Expense e,String ignoreId){
            if(e.orderRef==null||e.orderRef.isEmpty())return;
            for(Expense prior:expenses){
                if(prior==null||Objects.equals(prior.id,ignoreId)||prior.orderRef==null||!e.orderRef.equalsIgnoreCase(prior.orderRef))continue;
                // Even a soft-deleted record retains its reference: restore or edit it instead of duplicating.
                if(prior.orderStage==e.orderStage||prior.orderStage==OrderStage.FULL||e.orderStage==OrderStage.FULL)
                    fail("Mã đơn và phần thanh toán đã có trong sổ; mở hoặc khôi phục khoản đó để tránh tính hai lần.");
            }
        }
        public Set<String> receiptRefs(){
            Set<String> refs=new HashSet<>();for(Expense e:expenses)if(e.receiptId!=null)refs.add(e.receiptId);return refs;
        }
        public void setReceipt(String id,int version,String mediaId){
            Expense e=findExpense(id);
            if(e==null||e.deleted||e.version!=version)fail("Khoản đã thay đổi; hãy mở lại.");
            if(mediaId!=null&&!validId(mediaId))fail("Ảnh không hợp lệ.");
            if(Objects.equals(e.receiptId,mediaId))return;
            if(mediaId!=null)for(Expense prior:expenses)if(!prior.id.equals(id)&&mediaId.equals(prior.receiptId))fail("Ảnh đã được liên kết.");
            e.receiptId=mediaId;e.version=Math.addExact(e.version,1);audit(mediaId==null?"receipt-remove":"receipt-set",id,e.version);
        }
        public void addExpense(Expense e){
            validateExpense(e,true);
            Expense old=findExpense(e.id);
            if(old!=null){if(sameExpense(old,e))return;fail("Khoản chi trùng mã.");}
            if(findRefund(e.id)!=null||findSettlement(e.id)!=null)fail("Mã đã được sử dụng.");
            validateOrderReference(e,null);
            if(e.receiptId!=null)fail("Hãy lưu khoản rồi gắn ảnh hóa đơn riêng.");
            if(expenses.size()>=MAX_ROWS)fail("Sổ đã đủ "+MAX_ROWS+" khoản.");
            if(e.deleted||e.version!=1)fail("Trạng thái khoản mới không hợp lệ.");
            expenses.add(e);audit("expense-add",e.id,e.version);
        }
        public void editExpense(Expense e,int expectedVersion){
            Expense old=findExpense(e.id);
            if(old==null||old.deleted||old.version!=expectedVersion)fail("Khoản chi đã thay đổi; hãy mở lại.");
            // Historical parties remain valid, but archived people cannot be added to an edited expense.
            e.receiptId=old.receiptId;
            validateExpense(e,false);validateOrderReference(e,e.id);
            if(!Objects.equals(old.payer,e.payer)&&findPerson(e.payer).archived)fail("Không thêm người đã rời vào khoản chi.");
            Set<String> previous=new HashSet<>();for(Share sh:old.shares)previous.add(sh.person);
            for(Share sh:e.shares)if(!previous.contains(sh.person)&&findPerson(sh.person).archived)fail("Không thêm người đã rời vào khoản chi.");
            if(refundTotal(e.id)>0&&(!sameAllocation(old,e)))fail("Khoản đã có tiền hoàn; chỉ sửa thông tin mô tả, không đổi phân bổ hoặc số tiền.");
            e.deleted=false;e.version=Math.addExact(old.version,1);
            expenses.set(expenses.indexOf(old),e);audit("expense-edit",e.id,e.version);
        }
        public void setExpenseDeleted(String id,int version,boolean deleted){
            Expense e=findExpense(id);if(e==null||e.version!=version)fail("Khoản chi đã thay đổi.");
            if(e.deleted==deleted)return;
            if(deleted&&refundTotal(id)>0)fail("Khoản đã có tiền hoàn. Hãy hủy bút toán hoàn trước.");
            e.deleted=deleted;e.version=Math.addExact(e.version,1);audit(deleted?"expense-delete":"expense-restore",id,e.version);
        }
        public long refundTotal(String expenseId){long n=0;for(Refund r:refunds)if(!r.voided&&Objects.equals(expenseId,r.expenseId))n=Math.addExact(n,r.amount);return n;}
        public void addRefund(Refund r){
            if(r==null||!validId(r.id)||r.amount<=0||r.amount>MAX_AMOUNT||!validDate(r.date)||!optionalText(r.note,500)||r.voided||r.version!=1)fail("Kiểm tra khoản hoàn.");
            Refund prior=findRefund(r.id);
            if(prior!=null){if(Objects.equals(prior.expenseId,r.expenseId)&&prior.amount==r.amount&&Objects.equals(prior.date,r.date)&&Objects.equals(prior.note,r.note))return;fail("Khoản hoàn trùng mã.");}
            if(findExpense(r.id)!=null||findSettlement(r.id)!=null)fail("Mã đã được sử dụng.");
            Expense e=findExpense(r.expenseId);
            if(e==null||e.deleted)fail("Khoản chi gốc không còn hiệu lực.");
            if(r.amount>e.amount-refundTotal(e.id))fail("Tiền hoàn không được vượt số tiền còn lại của khoản gốc.");
            if(refunds.size()>=MAX_ROWS)fail("Sổ đã đủ bút toán hoàn.");
            refunds.add(r);audit("refund-add",r.id,r.version);
        }
        public void voidRefund(String id,int version){
            Refund r=findRefund(id);if(r==null||r.version!=version)fail("Bút toán đã thay đổi.");
            if(r.voided)return;r.voided=true;r.version=Math.addExact(r.version,1);audit("refund-void",id,r.version);
        }
        public long allowableSettlement(String from,String to){
            Map<String,Long> balances=balances();
            if(!balances.containsKey(from)||!balances.containsKey(to)||Objects.equals(from,to))return 0;
            return Math.min(Math.max(0,-balances.get(from)),Math.max(0,balances.get(to)));
        }
        public void addSettlement(Settlement s,boolean allowOverpayment){
            if(s==null||!validId(s.id)||findPerson(s.from)==null||findPerson(s.to)==null||Objects.equals(s.from,s.to)||s.amount<=0||s.amount>MAX_AMOUNT||!validDate(s.date)||!optionalText(s.note,500)||s.version!=1||s.state!=SettlementState.PENDING)fail("Kiểm tra người trả, người nhận, số tiền.");
            Settlement prior=findSettlement(s.id);
            if(prior!=null){if(Objects.equals(prior.from,s.from)&&Objects.equals(prior.to,s.to)&&prior.amount==s.amount&&Objects.equals(prior.date,s.date)&&Objects.equals(prior.note,s.note))return;fail("Hoàn trả trùng mã.");}
            if(findExpense(s.id)!=null||findRefund(s.id)!=null)fail("Mã đã được sử dụng.");
            if(settlements.size()>=MAX_ROWS)fail("Sổ đã đủ bút toán hoàn trả.");
            // Archived people may settle historical debts. Pending never changes balances.
            s.overpayment=s.amount>allowableSettlement(s.from,s.to);
            if(s.overpayment&&!allowOverpayment)fail("Vượt số cần trả; chỉ ghi nếu thực sự trả trước hoặc trả dư.");
            settlements.add(s);audit("settlement-pending",s.id,s.version);
        }
        public void transitionSettlement(String id,int version,SettlementState next,boolean allowOverpayment){
            Settlement s=findSettlement(id);if(s==null||s.version!=version||next==null)fail("Bút toán đã thay đổi.");
            if(s.state==next)return;
            boolean permitted=s.state==SettlementState.PENDING&&(next==SettlementState.CONFIRMED||next==SettlementState.REJECTED||next==SettlementState.VOID)
                    ||s.state==SettlementState.CONFIRMED&&next==SettlementState.VOID;
            if(!permitted)fail("Không thể đổi trạng thái này.");
            if(next==SettlementState.CONFIRMED&&s.amount>allowableSettlement(s.from,s.to)){
                if(!allowOverpayment)fail("Số dư đã thay đổi; hãy xác nhận khoản trả dư.");
                s.overpayment=true;
            }
            s.state=next;s.version=Math.addExact(s.version,1);audit("settlement-"+next.name().toLowerCase(Locale.ROOT),id,s.version);
        }
        public long actual(){long n=0;for(Expense e:expenses)if(!e.deleted)n=Math.addExact(n,e.amount-refundTotal(e.id));return n;}
        public long personalActual(){long n=0;for(Expense e:expenses)if(!e.deleted&&e.personal)n=Math.addExact(n,e.amount-refundTotal(e.id));return n;}
        public Map<String,Long> categoryTotals(){
            Map<String,Long> totals=new LinkedHashMap<>();for(String c:CATEGORIES)totals.put(c,0L);
            for(Expense e:expenses)if(!e.deleted)totals.put(e.category,Math.addExact(totals.get(e.category),e.amount-refundTotal(e.id)));
            return totals;
        }
        public Map<String,Long> balances(){
            Map<String,Long> net=new TreeMap<>();for(Person p:people)net.put(p.id,0L);
            for(Expense e:expenses)if(!e.deleted&&!e.personal){
                long returned=refundTotal(e.id);
                adjust(net,e.payer,e.amount-returned);
                // Allocate aggregate refunds proportionally to original exact shares once, not
                // per refund (which could accumulate round-off beyond someone's original share).
                Map<String,Long> refunded=new HashMap<>();
                if(returned>0){Map<String,Long> original=new LinkedHashMap<>();for(Share sh:e.shares)original.put(sh.person,sh.amount);
                    for(Share sh:allocate(returned,original,Split.WEIGHT))refunded.put(sh.person,sh.amount);}
                for(Share sh:e.shares)adjust(net,sh.person,-(sh.amount-refunded.getOrDefault(sh.person,0L)));
            }
            for(Settlement s:settlements)if(s.state==SettlementState.CONFIRMED){adjust(net,s.from,s.amount);adjust(net,s.to,-s.amount);}
            long sum=0;for(long amount:net.values())sum=Math.addExact(sum,amount);
            if(sum!=0)fail("Tổng số dư không cân bằng.");
            return net;
        }
        public List<Transfer> transfers(){
            Map<String,Long> net=balances();List<Transfer> result=new ArrayList<>();
            for(String debtor:net.keySet()){
                if(net.get(debtor)>=0)continue;
                for(String creditor:net.keySet()){
                    if(net.get(creditor)<=0)continue;
                    long amount=Math.min(-net.get(debtor),net.get(creditor));
                    if(amount>0){result.add(new Transfer(debtor,creditor,amount));adjust(net,debtor,amount);adjust(net,creditor,-amount);}
                    if(net.get(debtor)==0)break;
                }
            }
            return result;
        }
        private void audit(String action,String id,int version){
            if(audit.size()>=3000)audit.remove(0);
            audit.add(new Audit(action,id,version));
        }
    }
    private static void adjust(Map<String,Long> net,String id,long amount){
        Long value=net.get(id);if(value==null)fail("Thành viên không tồn tại.");
        net.put(id,Math.addExact(value,amount));
    }
    private static boolean sameAllocation(Expense a,Expense b){
        if(a.amount!=b.amount||a.personal!=b.personal||!Objects.equals(a.payer,b.payer))return false;
        return sharesMap(a.shares).equals(sharesMap(b.shares));
    }
    private static Map<String,Long> sharesMap(List<Share> shares){Map<String,Long> result=new HashMap<>();for(Share s:shares)result.put(s.person,s.amount);return result;}
    private static boolean sameExpense(Expense a,Expense b){
        return !a.deleted&&sameAllocation(a,b)&&Objects.equals(a.title,b.title)&&Objects.equals(a.date,b.date)&&Objects.equals(a.time,b.time)&&Objects.equals(a.category,b.category)&&Objects.equals(a.note,b.note)&&Objects.equals(a.stopId,b.stopId)&&Objects.equals(a.stopName,b.stopName)&&Objects.equals(a.orderRef,b.orderRef)&&a.orderStage==b.orderStage&&a.orderManuallyConfirmed==b.orderManuallyConfirmed;
    }
    public static List<Share> allocate(long amount,Map<String,Long> amountsOrWeights,Split split){
        if(amount<=0||amount>MAX_AMOUNT||amountsOrWeights==null||amountsOrWeights.isEmpty()||amountsOrWeights.size()>MAX_PEOPLE||split==null)fail("Chọn cách chia hợp lệ.");
        TreeMap<String,Long> input=new TreeMap<>();
        for(Map.Entry<String,Long> entry:amountsOrWeights.entrySet()){
            if(!validId(entry.getKey())||entry.getValue()==null||entry.getValue()<0||entry.getValue()>MAX_AMOUNT)fail("Phần chia không hợp lệ.");
            input.put(entry.getKey(),split==Split.EQUAL?1L:entry.getValue());
        }
        long total=0;for(long n:input.values())total=Math.addExact(total,n);
        List<Share> result=new ArrayList<>();
        if(split==Split.FIXED){
            if(total!=amount)fail("Tổng phần chia phải đúng số tiền.");
            for(Map.Entry<String,Long> e:input.entrySet())result.add(new Share(e.getKey(),e.getValue()));
            return result;
        }
        if(total<=0)fail("Tổng tỷ lệ phải lớn hơn 0.");
        BigInteger denominator=BigInteger.valueOf(total), money=BigInteger.valueOf(amount);
        Map<String,BigInteger> remainders=new HashMap<>();long floorSum=0;
        for(Map.Entry<String,Long> e:input.entrySet()){
            BigInteger[] divided=money.multiply(BigInteger.valueOf(e.getValue())).divideAndRemainder(denominator);
            long value=divided[0].longValue();floorSum=Math.addExact(floorSum,value);
            result.add(new Share(e.getKey(),value));remainders.put(e.getKey(),divided[1]);
        }
        List<Share> ranked=new ArrayList<>(result);
        ranked.sort((a,b)->{int by=remainders.get(b.person).compareTo(remainders.get(a.person));return by!=0?by:a.person.compareTo(b.person);});
        long pennies=amount-floorSum;
        for(int i=0;i<pennies;i++)ranked.get(i).amount++;
        return result;
    }
    public static long parseMoney(String raw,boolean allowZero){
        String s=raw==null?"":raw.trim();
        if(!s.matches("[0-9]+")&&!s.matches("[0-9]{1,3}(\\.[0-9]{3})+"))fail("Nhập đồng Việt Nam nguyên, ví dụ 150000 hoặc 150.000.");
        try{long n=Long.parseLong(s.replace(".",""));if(n>MAX_AMOUNT||n<0||(!allowZero&&n==0))fail("Số tiền vượt giới hạn hoặc bằng 0.");return n;}
        catch(NumberFormatException ex){throw new IllegalArgumentException("Số tiền quá lớn.");}
    }
    public static boolean validDate(String date){
        if(date==null||!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return false;
        SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);f.setLenient(false);
        ParsePosition p=new ParsePosition(0);return f.parse(date,p)!=null&&p.getIndex()==date.length();
    }
    public static boolean validTime(String time){
        return time!=null&&time.matches("([01][0-9]|2[0-3]):[0-5][0-9]");
    }
    public static String today(){return new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());}
    public static String now(){return new SimpleDateFormat("HH:mm",Locale.ROOT).format(new Date());}
    public static String newId(){return UUID.randomUUID().toString();}
    private static boolean validId(String s){return s!=null&&s.matches("[a-zA-Z0-9_-]{1,100}");}
    private static boolean validText(String s,int max){return s!=null&&!s.trim().isEmpty()&&s.length()<=max;}
    private static boolean optionalText(String s,int max){return s==null||s.length()<=max;}
    private static String clean(String s,int max,String error){if(!validText(s,max))fail(error);return s.trim();}
    private static void fail(String message){throw new IllegalArgumentException(message);}
}