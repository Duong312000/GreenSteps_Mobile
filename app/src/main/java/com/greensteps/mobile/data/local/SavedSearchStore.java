package com.greensteps.mobile.data.local;

import android.content.Context;
import com.google.gson.reflect.TypeToken;
import java.util.*;

/** Device-only app-private storage. Scope is revalidated on every read/write. */
public final class SavedSearchStore {
    private static final Object LOCK=new Object();
    private static final java.lang.reflect.Type TYPE=TypeToken.getParameterized(List.class,SavedSearchLogic.Recipe.class).getType();
    private final Context context;
    private final TripHubCache cache;
    public SavedSearchStore(Context context){this.context=context.getApplicationContext();cache=new TripHubCache(this.context);}
    public String currentScope(){var session=new SessionManager(context);return SavedSearchLogic.scope(session.isLoggedIn(),session.getUserId());}
    private boolean matches(String scope){return scope!=null&&scope.equals(currentScope());}
    public List<SavedSearchLogic.Recipe> list(String expectedScope){
        synchronized(LOCK){if(!matches(expectedScope))return java.util.Collections.emptyList();List<SavedSearchLogic.Recipe> rows=cache.read(expectedScope,"recipes",TYPE);return matches(expectedScope)?SavedSearchLogic.validRows(rows):java.util.Collections.emptyList();}
    }
    public SavedSearchLogic.Change save(String expectedScope,SavedSearchLogic.Recipe draft,String editId){
        synchronized(LOCK){if(!matches(expectedScope))return fail(SavedSearchLogic.Status.SCOPE_CHANGED);var result=SavedSearchLogic.save(list(expectedScope),draft,editId);return persist(expectedScope,result);}
    }
    public SavedSearchLogic.Change delete(String expectedScope,String id){
        synchronized(LOCK){if(!matches(expectedScope))return fail(SavedSearchLogic.Status.SCOPE_CHANGED);return persist(expectedScope,SavedSearchLogic.delete(list(expectedScope),id));}
    }
    private SavedSearchLogic.Change persist(String scope,SavedSearchLogic.Change result){
        if(result.status()!=SavedSearchLogic.Status.OK)return result;
        if(!matches(scope))return fail(SavedSearchLogic.Status.SCOPE_CHANGED);
        if(!cache.writeChecked(scope,"recipes",result.recipes()))return fail(SavedSearchLogic.Status.STORAGE_ERROR);return result;
    }
    private SavedSearchLogic.Change fail(SavedSearchLogic.Status status){return new SavedSearchLogic.Change(status,java.util.Collections.emptyList(),null);}
}