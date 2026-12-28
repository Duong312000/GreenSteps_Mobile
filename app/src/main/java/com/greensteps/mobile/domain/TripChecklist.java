package com.greensteps.mobile.domain;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.text.Normalizer;
import java.util.*;

/**
 * Device-local preparation checklist. Pure domain logic; persistence/account checks
 * are the caller's responsibility. Templates are suggestions, not obligations.
 */
public final class TripChecklist {
    private TripChecklist() {}
    public static final String STORAGE_KIND="preparation-v1";
    public static final int SCHEMA = 1, MAX_ACTIVE = 300, MAX_STORED = 1200, MAX_QUANTITY = 999;
    public static final String OTHER = "Khác", LEGACY = "Sổ tay cũ";
    public static final List<String> DEFAULT_CATEGORIES = Collections.unmodifiableList(Arrays.asList(
            "Giấy tờ", "Hành lý", "Thiết bị", "Sức khỏe cá nhân", "Di chuyển & lưu trú", "Trước khi đi", OTHER));
    public static final String MINE = "Tôi";
    public enum Filter { ALL, PENDING, DONE, MINE, ASSIGNED }

    public static final class State {
        public int schema = SCHEMA;
        public long revision;
        public boolean legacyMigrated;
        public String note = "";
        public List<Item> items = new ArrayList<>();
        public State copy() {
            State s = new State(); s.schema=schema; s.revision=revision; s.legacyMigrated=legacyMigrated;
            s.note=note; for(Item item:items) s.items.add(item.copy()); return s;
        }
    }

    public static final class Item {
        public String id, title, category, assignee="", dueDate="", note="", templateId="";
        public int quantity=1, completedQuantity;
        public long deletedAt;
        public boolean important;
        public Item() {}
        public boolean done(){return completedQuantity==quantity;}
        public boolean active(){return deletedAt==0;}
        public Item copy(){
            Item i=new Item();i.id=id;i.title=title;i.category=category;i.assignee=assignee;
            i.dueDate=dueDate;i.note=note;i.templateId=templateId;i.quantity=quantity;i.completedQuantity=completedQuantity;
            i.deletedAt=deletedAt;i.important=important;return i;
        }
    }

    public static final class LegacyNotebook {
        public String note="";
        public List<LegacyCheck> checklist=new ArrayList<>();
    }
    public static final class LegacyCheck {public String text; public boolean done;}

    public static final class Suggestion {
        public final String id, title, category; public final int quantity;
        public final boolean important;
        Suggestion(String id,String title,String category,int quantity,boolean important) {
            this.id=id;this.title=title;this.category=category;this.quantity=quantity;this.important=important;
        }
    }

    public static final class Summary {
        public final int items,done,pending; public final long quantity,completed,overdue;
        Summary(int items,int done,long quantity,long completed,long overdue){
            this.items=items;this.done=done;this.pending=items-done;this.quantity=quantity;this.completed=completed;this.overdue=overdue;
        }
    }

    public static String clean(String s){return s==null?"":s.trim();}
    public static String canonical(String s){return clean(s).toLowerCase(Locale.ROOT);}
    public static String normalizeSearch(String s){
        return Normalizer.normalize(canonical(s),Normalizer.Form.NFD)
                .replaceAll("\\p{M}","").replace('đ','d');
    }
    private static boolean present(String s){return s!=null&&!s.trim().isEmpty();}
    private static void length(String s,int max,String label){
        if(s!=null&&s.length()>max)throw new IllegalArgumentException(label+" quá dài.");
    }
    public static boolean validDate(String raw) {
        if(raw==null||raw.isEmpty())return true;
        if(!raw.matches("\\d{4}-\\d{2}-\\d{2}"))return false;
        SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);f.setLenient(false);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        ParsePosition p=new ParsePosition(0);
        return f.parse(raw,p)!=null && p.getIndex()==raw.length();
    }
    public static void validateFields(Item i){
        if(i==null||!present(i.id))throw new IllegalArgumentException("Mục không hợp lệ.");
        if(!present(i.title))throw new IllegalArgumentException("Hãy nhập tên việc cần chuẩn bị.");
        if(!present(i.category))throw new IllegalArgumentException("Hãy nhập tên nhóm.");
        length(i.title,160,"Tên việc");length(i.category,60,"Tên nhóm");length(i.assignee,80,"Người phụ trách");
        length(i.note,1000,"Ghi chú");length(i.id,120,"Mã mục");length(i.templateId,120,"Mã mẫu");
        if(i.quantity<1||i.quantity>MAX_QUANTITY)throw new IllegalArgumentException("Số lượng phải từ 1 đến "+MAX_QUANTITY+".");
        if(i.completedQuantity<0||i.completedQuantity>i.quantity)throw new IllegalArgumentException("Số đã chuẩn bị không hợp lệ.");
        if(!validDate(i.dueDate))throw new IllegalArgumentException("Hạn chuẩn bị không hợp lệ.");
    }

    /** Reject corrupt storage rather than silently replacing a prior checklist. */
    public static void validate(State s){
        if(s==null||s.schema!=SCHEMA||s.items==null||s.revision<0)throw new IllegalArgumentException("Dữ liệu checklist không hợp lệ.");
        if(s.items.size()>MAX_STORED)throw new IllegalArgumentException("Checklist quá nhiều mục.");
        Set<String> ids=new HashSet<>(), templates=new HashSet<>();int active=0;
        for(Item i:s.items){
            // Old notebook may contain long text. It is preserved verbatim by migration;
            // only user-edited/new items must conform to current field limits.
            if(i==null||!present(i.id)||i.title==null||!present(i.category)||i.quantity<1||i.quantity>MAX_QUANTITY
                    ||i.completedQuantity<0||i.completedQuantity>i.quantity||!validDate(i.dueDate)||i.deletedAt<0)
                throw new IllegalArgumentException("Mục chuẩn bị không hợp lệ.");
            if(!ids.add(i.id))throw new IllegalArgumentException("Trùng mã mục.");
            if(present(i.templateId)&&!templates.add(i.templateId))throw new IllegalArgumentException("Trùng mã mẫu.");
            if(i.active())active++;
        }
        if(active>MAX_ACTIVE)throw new IllegalArgumentException("Checklist có quá nhiều mục đang dùng.");
        if(s.note==null)s.note="";
    }

    /** Idempotent, copy once. The old notebook remains untouched on disk. */
    public static State migrate(State existing,LegacyNotebook legacy) {
        State next=existing==null?new State():existing.copy();
        validate(next);
        if(next.legacyMigrated)return next;
        if(legacy!=null){
            if(!present(next.note)&&legacy.note!=null)next.note=legacy.note;
            if(legacy.checklist!=null)for(int index=0;index<legacy.checklist.size();index++){
                LegacyCheck old=legacy.checklist.get(index);
                if(old==null||old.text==null)continue;
                // Retain original whitespace and duplicates. Deterministic ID within this trip.
                String id="legacy-"+index;
                if(find(next,id)!=null)continue;
                Item item=new Item();item.id=id;item.title=old.text;item.category=LEGACY;
                item.completedQuantity=old.done?1:0;
                next.items.add(item);
            }
        }
        next.legacyMigrated=true;validate(next);return next;
    }

    public static Item create(String title,String category,String assignee,String due,String note,int quantity,int completed,boolean important){
        Item i=new Item();i.id=UUID.randomUUID().toString();i.title=clean(title);i.category=clean(category);
        i.assignee=clean(assignee);i.dueDate=clean(due);i.note=clean(note);i.quantity=quantity;i.completedQuantity=completed;i.important=important;
        validateFields(i);return i;
    }
    public static Item find(State s,String id) {if(id==null)return null;for(Item i:s.items)if(id.equals(i.id))return i;return null;}
    public static int activeCount(State s){int n=0;for(Item i:s.items)if(i.active())n++;return n;}
    public static int deletedCount(State s){return s.items.size()-activeCount(s);}
    public static void add(State s,Item i){
        validateFields(i);requireRoom(s,1,1);
        if(find(s,i.id)!=null)throw new IllegalArgumentException("Mã mục đã tồn tại.");
        i.category=existingCategory(s,i.category);
        s.items.add(i);validate(s);
    }
    public static void edit(State s,Item replacement){
        validateFields(replacement);Item current=requireActive(s,replacement.id);
        replacement.category=existingCategory(s,replacement.category);replacement.templateId=current.templateId;
        replacement.deletedAt=0;int index=s.items.indexOf(current);s.items.set(index,replacement);validate(s);
    }
    private static void requireRoom(State s,int added,int newStored){
        if(activeCount(s)+added>MAX_ACTIVE||s.items.size()+newStored>MAX_STORED)
            throw new IllegalArgumentException("Danh sách đã đạt giới hạn. Hãy giảm số mục đang sử dụng hoặc dọn mục đã xóa.");
    }
    private static Item requireActive(State s,String id){
        Item i=find(s,id);if(i==null||!i.active())throw new IllegalArgumentException("Không còn tìm thấy mục này.");return i;
    }
    public static void toggle(State s,String id){Item i=requireActive(s,id);i.completedQuantity=i.done()?0:i.quantity;}
    public static void setCompleted(State s,String id,int count){
        Item i=requireActive(s,id);if(count<0||count>i.quantity)throw new IllegalArgumentException("Số đã chuẩn bị không hợp lệ.");i.completedQuantity=count;
    }
    public static void delete(State s,String id,long now){requireActive(s,id).deletedAt=Math.max(1,now);}
    public static void restore(State s,String id){
        Item i=find(s,id);if(i==null||i.active())return;requireRoom(s,1,0);i.deletedAt=0;
    }
    public static void purgeDeleted(State s){
        // Only invoked after explicit user confirmation.
        for(Iterator<Item> it=s.items.iterator();it.hasNext();)if(!it.next().active())it.remove();
    }
    public static void completeAll(State s,boolean done){
        for(Item i:s.items)if(i.active())i.completedQuantity=done?i.quantity:0;
    }
    public static Item duplicate(State s,String title,String category,String excludingId){
        for(Item i:s.items)if(i.active()&&!Objects.equals(excludingId,i.id)&&canonical(i.title).equals(canonical(title))
                &&canonical(i.category).equals(canonical(category)))return i;return null;
    }
    public static boolean titleExists(State s,String title,String category,String excludingId){return duplicate(s,title,category,excludingId)!=null;}
    public static boolean mergeCompatible(Item existing,Item added){
        return existing!=null&&added!=null&&existing.active()
                &&canonical(existing.title).equals(canonical(added.title))
                &&canonical(existing.category).equals(canonical(added.category))
                &&canonical(existing.assignee).equals(canonical(added.assignee))
                &&clean(existing.dueDate).equals(clean(added.dueDate))
                &&clean(existing.note).equals(clean(added.note))
                &&existing.important==added.important
                &&existing.quantity+added.quantity<=MAX_QUANTITY;
    }
    public static void merge(State s,String existingId,Item added){
        Item existing=requireActive(s,existingId);validateFields(added);
        if(!mergeCompatible(existing,added))throw new IllegalArgumentException("Không thể gộp hai mục có thông tin khác nhau.");
        existing.quantity+=added.quantity;existing.completedQuantity+=added.completedQuantity;
    }
    /** Copy only visible items, with new IDs; clear personal notes/assignees and old deadlines. */
    public static int copyPreparation(State target,State source,boolean keepProgress){
        List<Item> copy=new ArrayList<>();
        for(Item old:source.items)if(old.active()&&!titleExists(target,old.title,old.category,null)){
            // Old long legacy text is not truncated; ask the user to copy manually if malformed.
            Item item=create(old.title,old.category,"","","",old.quantity,keepProgress?old.completedQuantity:0,old.important);
            copy.add(item);
        }
        requireRoom(target,copy.size(),copy.size());
        for(Item item:copy){item.category=existingCategory(target,item.category);target.items.add(item);}
        validate(target);return copy.size();
    }
    public static String existingCategory(State s,String category){
        String input=clean(category);for(String c:DEFAULT_CATEGORIES)if(canonical(c).equals(canonical(input)))return c;
        for(Item i:s.items)if(canonical(i.category).equals(canonical(input)))return i.category;return input;
    }
    public static List<String> categories(State s){
        LinkedHashMap<String,String> actual=new LinkedHashMap<>();
        for(String category:DEFAULT_CATEGORIES)actual.put(canonical(category),category);
        for(Item i:s.items)if(i.active()&&!actual.containsKey(canonical(i.category)))actual.put(canonical(i.category),i.category);
        return new ArrayList<>(actual.values());
    }
    public static void renameGroup(State s,String oldName,String newName){
        String target=clean(newName);if(!present(target))throw new IllegalArgumentException("Tên nhóm không được để trống.");
        length(target,60,"Tên nhóm");target=existingCategory(s,target);
        for(Item i:s.items)if(i.active()&&canonical(i.category).equals(canonical(oldName)))i.category=target;
    }
    public static void moveGroupToOther(State s,String oldName){
        renameGroup(s,oldName,OTHER);
    }
    public static void deleteGroup(State s,String category,long now){
        for(Item i:s.items)if(i.active()&&canonical(i.category).equals(canonical(category)))i.deletedAt=Math.max(1,now);
    }
    public static void moveWithinGroup(State s,String id,int direction){
        Item i=requireActive(s,id);if(direction!=1&&direction!=-1)return;
        int index=s.items.indexOf(i);
        for(int n=index+direction;n>=0&&n<s.items.size();n+=direction){
            Item o=s.items.get(n);if(o.active()&&canonical(o.category).equals(canonical(i.category))){
                Collections.swap(s.items,index,n);return;
            }
        }
    }
    public static boolean isMine(Item i){return !present(i.assignee)||canonical(i.assignee).equals(canonical(MINE));}
    public static boolean visible(Item i,Filter f){
        if(!i.active())return false;
        switch(f){case PENDING:return !i.done();case DONE:return i.done();
            case MINE:return isMine(i);case ASSIGNED:return !isMine(i);default:return true;}
    }
    public static boolean overdue(Item i,String today){
        return i.active()&&!i.done()&&present(i.dueDate)&&present(today)&&validDate(today)&&i.dueDate.compareTo(today)<0;
    }
    public static Summary summary(State s,String today){
        int total=0,done=0;long qty=0,completed=0,late=0;
        for(Item i:s.items)if(i.active()){total++;if(i.done())done++;qty+=i.quantity;completed+=i.completedQuantity;if(overdue(i,today))late++;}
        return new Summary(total,done,qty,completed,late);
    }

    public static final class Reminder {
        public final long triggerAt,expiresAt;public final String dueDate;public final int count;
        Reminder(long triggerAt,long expiresAt,String dueDate,int count){
            this.triggerAt=triggerAt;this.expiresAt=expiresAt;this.dueDate=dueDate;this.count=count;
        }
    }
    /** Date-only user-selected alert time (Vietnam local time). Group by due day, no invented due hour. */
    public static List<Reminder> reminders(State state,int choice,long now){
        List<Reminder> result=new ArrayList<>();if(state==null||(choice!=0&&choice!=1))return result;
        Map<String,Integer> byDate=new TreeMap<>();
        for(Item i:state.items)if(i!=null&&i.active()&&!i.done()&&present(i.dueDate)&&validDate(i.dueDate))
            byDate.put(i.dueDate,byDate.getOrDefault(i.dueDate,0)+1);
        TimeZone zone=TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
        SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);format.setLenient(false);format.setTimeZone(zone);
        for(Map.Entry<String,Integer> row:byDate.entrySet()){
            try{
                Calendar day=Calendar.getInstance(zone,Locale.ROOT);day.setTime(format.parse(row.getKey()));
                Calendar end=(Calendar)day.clone();end.add(Calendar.DAY_OF_MONTH,1);
                Calendar trigger=(Calendar)day.clone();
                if(choice==0){trigger.add(Calendar.DAY_OF_MONTH,-1);trigger.set(Calendar.HOUR_OF_DAY,18);}
                else trigger.set(Calendar.HOUR_OF_DAY,8);
                long due=trigger.getTimeInMillis();
                if(due>now)result.add(new Reminder(due,end.getTimeInMillis(),row.getKey(),row.getValue()));
            }catch(java.text.ParseException ignored){}
        }
        return result;
    }

    private static void suggest(List<Suggestion> rows,String id,String title,int category,int quantity,boolean important){
        rows.add(new Suggestion(id,title,DEFAULT_CATEGORIES.get(category),quantity,important));
    }
    /** Generic packing suggestions plus a few context hints; never added automatically. */
    public static List<Suggestion> suggestions(String destination,int days){
        List<Suggestion> rows=new ArrayList<>();
        suggest(rows,"docs:identity","Giấy tờ tùy thân",0,1,true);
        suggest(rows,"docs:confirm","Thông tin đặt chỗ / vé đã lưu",0,1,true);
        suggest(rows,"bag:clothes","Quần áo theo số ngày đi",1,Math.max(1,Math.min(7,days)),false);
        suggest(rows,"bag:toiletries","Đồ vệ sinh cá nhân",1,1,false);
        suggest(rows,"bag:water","Bình nước cá nhân",1,1,false);
        suggest(rows,"device:charger","Sạc điện thoại",2,1,true);
        suggest(rows,"device:battery","Pin dự phòng",2,1,false);
        suggest(rows,"health:personal","Đồ chăm sóc cá nhân cần dùng",3,1,false);
        suggest(rows,"transit:route","Kiểm tra đường đi và giờ khởi hành",4,1,true);
        suggest(rows,"prepare:weather","Kiểm tra thời tiết trước khi đi",5,1,false);
        suggest(rows,"prepare:offline","Lưu lịch và địa chỉ để xem ngoài mạng",5,1,true);

        String d=normalizeSearch(destination);
        if(d.contains("bien")||d.contains("nha trang")||d.contains("da nang")||d.contains("phu quoc")||
                d.contains("vung tau")||d.contains("quy nhon")||d.contains("phan thiet")){
            suggest(rows,"beach:hat","Mũ và đồ che nắng",1,1,false);
            suggest(rows,"beach:drybag","Túi đựng đồ ẩm / chống nước",1,1,false);
        }
        if(d.contains("da lat")||d.contains("sapa")||d.contains("sa pa")||d.contains("ha giang")||
                d.contains("nui")||d.contains("cao nguyen")||d.contains("mai chau")){
            suggest(rows,"hill:jacket","Áo khoác phù hợp thời tiết",1,1,false);
            suggest(rows,"hill:shoes","Giày đi bộ phù hợp",1,1,false);
        }
        return rows;
    }
    public static Item byTemplate(State s,String templateId){
        if(!present(templateId))return null;
        for(Item i:s.items)if(templateId.equals(i.templateId))return i;return null;
    }
    public static Item matchingSuggestion(State s,Suggestion row){
        Item byId=byTemplate(s,row.id);if(byId!=null)return byId;
        for(Item i:s.items)if(i.active()&&canonical(i.title).equals(canonical(row.title))&&canonical(i.category).equals(canonical(row.category)))return i;
        return null;
    }
    /** Add only explicitly selected suggestions. Existing titles, edits and done status stay as-is. */
    public static int applySuggestions(State s,List<Suggestion> suggestions,Set<String> selected){
        int added=0,created=0;Set<String> checked=new HashSet<>();
        for(Suggestion row:suggestions){
            if(!selected.contains(row.id)||!checked.add(row.id))continue;
            Item match=matchingSuggestion(s,row);if(match==null){added++;created++;}
            else if(!match.active())added++;
        }
        requireRoom(s,added,created);checked.clear();
        int changed=0;
        for(Suggestion row:suggestions){
            if(!selected.contains(row.id)||!checked.add(row.id))continue;
            Item match=matchingSuggestion(s,row);
            if(match!=null){if(!match.active()){match.deletedAt=0;changed++;}continue;}
            Item i=create(row.title,row.category,"","","",row.quantity,0,row.important);
            i.templateId=row.id;s.items.add(i);changed++;
        }
        validate(s);return changed;
    }
}
