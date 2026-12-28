package com.greensteps.mobile.domain;

import java.text.Normalizer;
import java.util.*;

/** Local-only organization of favorite identities, not copies of catalogs or favorites. */
public final class FavoriteCollections {
    public static final int MAX_COLLECTIONS=30,MAX_REFS=200;
    private FavoriteCollections(){}
    public static final class Collection {
        public String id,name;
        public List<String> refs=new ArrayList<>();
        public Collection(){}
        Collection(String id,String name){this.id=id;this.name=name;}
    }
    public static final class Book {
        public int schema=1;
        public List<Collection> collections=new ArrayList<>();
        public void validate(){
            if(schema!=1||collections==null||collections.size()>MAX_COLLECTIONS)throw invalid();
            Set<String> ids=new HashSet<>(),names=new HashSet<>();
            for(Collection c:collections){
                if(c==null||!validId(c.id)||!ids.add(c.id)||!normal(c.name).equals(c.name)||!names.add(fold(c.name))||c.refs==null||c.refs.size()>MAX_REFS)throw invalid();
                Set<String> seen=new HashSet<>();for(String ref:c.refs)if(!validRef(ref)||!seen.add(ref))throw invalid();
            }
        }
        public Collection find(String id){for(Collection c:collections)if(Objects.equals(id,c.id))return c;return null;}
        public void create(String id,String name){
            if(!validId(id)||find(id)!=null||collections.size()>=MAX_COLLECTIONS)throw new IllegalArgumentException("Không thể tạo thêm bộ sưu tập.");
            String label=unique(name,null);collections.add(new Collection(id,label));
        }
        public void rename(String id,String name){Collection c=require(id);c.name=unique(name,id);}
        public void delete(String id){collections.remove(require(id));}
        /** Replace membership only among current successfully loaded favorites; keep missing refs unless explicitly removed. */
        public void assign(String id,Set<String> available,Set<String> selected,boolean removeMissing){
            if(available==null||selected==null||!available.containsAll(selected))throw invalid();
            for(String ref:selected)if(!validRef(ref))throw invalid();
            Collection c=require(id);LinkedHashSet<String> next=new LinkedHashSet<>();
            if(!removeMissing)for(String old:c.refs)if(!available.contains(old))next.add(old);
            next.addAll(selected);
            if(next.size()>MAX_REFS)throw new IllegalArgumentException("Tối đa "+MAX_REFS+" mục mỗi bộ sưu tập.");
            c.refs=new ArrayList<>(next);
        }
        public int unavailable(String id,Set<String> current){int n=0;for(String ref:require(id).refs)if(!current.contains(ref))n++;return n;}
        private Collection require(String id){Collection c=find(id);if(c==null)throw new IllegalArgumentException("Bộ sưu tập không còn tồn tại.");return c;}
        private String unique(String raw,String ignore){String n=normal(raw);for(Collection c:collections)if(!Objects.equals(ignore,c.id)&&fold(n).equals(fold(c.name)))throw new IllegalArgumentException("Tên đã tồn tại.");return n;}
    }
    public static String normal(String raw){
        if(raw==null)throw invalid();
        int first=0,last=raw.length();while(first<last&&(Character.isWhitespace(raw.charAt(first))||Character.isSpaceChar(raw.charAt(first))))first++;while(last>first&&(Character.isWhitespace(raw.charAt(last-1))||Character.isSpaceChar(raw.charAt(last-1))))last--;String n=Normalizer.normalize(raw.substring(first,last),Normalizer.Form.NFC);
        if(com.greensteps.mobile.util.CompatText.isBlank(n)||n.length()>60)throw new IllegalArgumentException("Tên cần từ 1 đến 60 ký tự.");
        for(int i=0;i<n.length();i++)if(Character.isISOControl(n.charAt(i)))throw invalid();
        return n;
    }
    private static String fold(String s){return normal(s).toLowerCase(Locale.ROOT);}
    private static boolean validId(String id){return id!=null&&id.matches("[a-zA-Z0-9_-]{1,80}");}
    public static boolean validRef(String ref){
        if(ref==null||ref.length()>190)return false;
        int at=ref.indexOf(':');if(at<1||at==ref.length()-1||!java.util.Arrays.asList("tour","service").contains(ref.substring(0,at)))return false;
        String target=ref.substring(at+1);if(com.greensteps.mobile.util.CompatText.isBlank(target))return false;
        for(int i=0;i<target.length();i++)if(Character.isISOControl(target.charAt(i)))return false;
        return true;
    }
    public static String scope(String account,boolean device){
        if(account==null||com.greensteps.mobile.util.CompatText.isBlank(account)||(!device&&account.equals("guest")))throw invalid();
        return account+"|"+(device?"device":"account");
    }
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Dữ liệu bộ sưu tập không hợp lệ.");}
}
