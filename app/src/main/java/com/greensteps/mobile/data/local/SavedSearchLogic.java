package com.greensteps.mobile.data.local;

import java.util.*;

/** Explicit reusable search recipes, never an automatic search log. Pure validation and mutation rules. */
public final class SavedSearchLogic {
    private SavedSearchLogic(){}
    public static final int LIMIT=10, MAX_NAME=60, MAX_QUERY=200;
    public record Recipe(String id,String name,String query,int type,int price,int sort,boolean browseAll){}
    public enum Status { OK, INVALID_NAME, INVALID_QUERY, INVALID_FILTERS, DUPLICATE_NAME, LIMIT, NOT_FOUND, SCOPE_CHANGED, STORAGE_ERROR }
    public record Change(Status status,List<Recipe> recipes,Recipe recipe){}
    public static String scope(boolean signedIn,String userId){return !signedIn?"saved-searches:guest":userId==null||com.greensteps.mobile.util.CompatText.isBlank(userId)?null:"saved-searches:account:"+userId;}
    private static String clean(String text){return text==null?"":text.trim();}
    private static String nameKey(String name){return clean(name).replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);}
    private static Status validate(Recipe recipe){
        if(recipe==null||clean(recipe.name()).isEmpty()||clean(recipe.name()).length()>MAX_NAME)return Status.INVALID_NAME;
        String query=clean(recipe.query());if(query.length()>MAX_QUERY||!recipe.browseAll()&&query.isEmpty())return Status.INVALID_QUERY;
        if(recipe.type()<0||recipe.type()>3||recipe.price()<0||recipe.price()>3||recipe.sort()<0||recipe.sort()>3)return Status.INVALID_FILTERS;
        return Status.OK;
    }
    private static Recipe normalized(Recipe p){return new Recipe(p.id(),clean(p.name()),clean(p.query()),p.type(),p.price(),p.sort(),p.browseAll());}
    /** Ignore malformed rows on display; a corrupt row never becomes an executable query. */
    public static List<Recipe> validRows(List<Recipe> rows){
        List<Recipe> out=new ArrayList<>();Set<String> ids=new HashSet<>();Set<String> names=new HashSet<>();if(rows!=null)for(Recipe row:rows){
            if(row==null||row.id()==null||!row.id().matches("[A-Za-z0-9_-]{1,128}")||validate(row)!=Status.OK||!ids.add(row.id())||!names.add(nameKey(row.name())))continue;
            out.add(normalized(row));if(out.size()==LIMIT)break;
        }return Collections.unmodifiableList(out);
    }
    public static Change save(List<Recipe> old,Recipe draft,String editId){
        List<Recipe> current=validRows(old);Status validation=validate(draft);
        if(validation!=Status.OK)return new Change(validation,current,null);
        Recipe existing=null;for(Recipe row:current)if(Objects.equals(editId,row.id()))existing=row;
        if(editId!=null&&existing==null)return new Change(Status.NOT_FOUND,current,null);
        if(editId==null&&current.size()>=LIMIT)return new Change(Status.LIMIT,current,null);
        for(Recipe row:current)if(!Objects.equals(editId,row.id())&&nameKey(row.name()).equals(nameKey(draft.name())))return new Change(Status.DUPLICATE_NAME,current,null);
        Recipe recipe=normalized(new Recipe(editId==null?UUID.randomUUID().toString():editId,draft.name(),draft.query(),draft.type(),draft.price(),draft.sort(),draft.browseAll()));
        List<Recipe> next=new ArrayList<>(current);if(existing==null)next.add(recipe);else next.set(next.indexOf(existing),recipe);
        return new Change(Status.OK,Collections.unmodifiableList(next),recipe);
    }
    public static Change delete(List<Recipe> old,String id){
        List<Recipe> current=validRows(old),next=new ArrayList<>(current);Recipe found=null;
        for(Recipe row:current)if(Objects.equals(id,row.id())){found=row;break;}
        if(found==null)return new Change(Status.NOT_FOUND,current,null);next.remove(found);return new Change(Status.OK,Collections.unmodifiableList(next),found);
    }
}