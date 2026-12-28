package com.greensteps.mobile.data.local;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class SavedSearchLogicTest {
    private SavedSearchLogic.Recipe draft(String name,String query,int type,int price,int sort,boolean all){return new SavedSearchLogic.Recipe(null,name,query,type,price,sort,all);}
    @Test public void createPreservesQueryFiltersSortAndBrowseMode(){
        var result=SavedSearchLogic.save(List.of(),draft("  Đà Lạt  ","  hồ   xuân hương ",3,1,2,false),null);
        assertEquals(SavedSearchLogic.Status.OK,result.status());assertNotNull(result.recipe().id());assertEquals("Đà Lạt",result.recipe().name());assertEquals("hồ   xuân hương",result.recipe().query());
        assertEquals(3,result.recipe().type());assertEquals(1,result.recipe().price());assertEquals(2,result.recipe().sort());assertFalse(result.recipe().browseAll());
        var catalog=SavedSearchLogic.save(result.recipes(),draft("Danh mục","",1,0,3,true),null);assertEquals(SavedSearchLogic.Status.OK,catalog.status());assertTrue(catalog.recipe().browseAll());
    }
    @Test public void guestAndAccountsAreDistinctAndMissingAccountFailsClosed(){
        assertEquals("saved-searches:guest",SavedSearchLogic.scope(false,"old-id"));
        assertNotEquals(SavedSearchLogic.scope(true,"alice"),SavedSearchLogic.scope(true,"bob"));assertNotEquals(SavedSearchLogic.scope(false,null),SavedSearchLogic.scope(true,"alice"));
        assertNull(SavedSearchLogic.scope(true,""));assertNull(SavedSearchLogic.scope(true,null));
    }
    @Test public void editingKeepsStableIdAndDoesNotMutateOriginalList(){
        var old=SavedSearchLogic.save(List.of(),draft("Old","beach",1,1,1,false),null);
        var changed=SavedSearchLogic.save(old.recipes(),draft("New","mountain",2,3,3,false),old.recipe().id());
        assertEquals(SavedSearchLogic.Status.OK,changed.status());assertEquals(old.recipe().id(),changed.recipe().id());assertEquals("Old",old.recipe().name());assertEquals("New",changed.recipe().name());assertEquals("mountain",changed.recipe().query());
        assertEquals(1,changed.recipes().size());assertEquals(SavedSearchLogic.Status.NOT_FOUND,SavedSearchLogic.save(old.recipes(),draft("New","x",0,0,0,false),"missing").status());
    }
    @Test public void rejectsInvalidBlankAndDuplicateRecipesWithoutOverwrite(){
        var first=SavedSearchLogic.save(List.of(),draft("One","test",0,0,0,false),null);
        assertEquals(SavedSearchLogic.Status.DUPLICATE_NAME,SavedSearchLogic.save(first.recipes(),draft(" one ","other",0,0,0,false),null).status());
        assertEquals(SavedSearchLogic.Status.INVALID_NAME,SavedSearchLogic.save(first.recipes(),draft(" ","x",0,0,0,false),null).status());
        assertEquals(SavedSearchLogic.Status.INVALID_QUERY,SavedSearchLogic.save(first.recipes(),draft("Two"," ",0,0,0,false),null).status());
        assertEquals(SavedSearchLogic.Status.INVALID_QUERY,SavedSearchLogic.save(first.recipes(),draft("Two","a".repeat(201),0,0,0,true),null).status());
        assertEquals(SavedSearchLogic.Status.INVALID_FILTERS,SavedSearchLogic.save(first.recipes(),draft("Two","x",4,0,0,false),null).status());
        assertEquals("test",first.recipes().get(0).query());
    }
    @Test public void capTenNoAutomaticEvictionAndDeleteOnlyTarget(){
        List<SavedSearchLogic.Recipe> rows=List.of();for(int i=0;i<SavedSearchLogic.LIMIT;i++)rows=SavedSearchLogic.save(rows,draft("Name "+i,"query",0,0,0,false),null).recipes();
        assertEquals(10,rows.size());var denied=SavedSearchLogic.save(rows,draft("Too many","x",0,0,0,false),null);assertEquals(SavedSearchLogic.Status.LIMIT,denied.status());assertEquals(rows,denied.recipes());
        String id=rows.get(4).id();var deleted=SavedSearchLogic.delete(rows,id);assertEquals(SavedSearchLogic.Status.OK,deleted.status());assertEquals(9,deleted.recipes().size());assertEquals(id,deleted.recipe().id());assertEquals(10,rows.size());assertEquals(SavedSearchLogic.Status.NOT_FOUND,SavedSearchLogic.delete(deleted.recipes(),id).status());
    }
    @Test public void malformedRowsNeverBecomeExecutableSearches(){
        var rows=Arrays.asList(new SavedSearchLogic.Recipe("valid","OK","query",0,0,0,false),new SavedSearchLogic.Recipe("../bad","Unsafe","x",0,0,0,false),new SavedSearchLogic.Recipe("wrong","Invalid","",0,0,0,false),new SavedSearchLogic.Recipe("dup","OK","other",0,0,0,false),null);
        assertEquals(1,SavedSearchLogic.validRows(rows).size());assertEquals("valid",SavedSearchLogic.validRows(rows).get(0).id());
    }
}