package com.greensteps.mobile.domain;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AgentActionLogicTest {
    private Map<String,String> args(String... kv){Map<String,String> out=new LinkedHashMap<>();for(int n=0;n<kv.length;n+=2)out.put(kv[n],kv[n+1]);return out;}
    @Test public void typedSearchAndMapOnlyAcceptExactKnownArguments(){
        var search=AgentActionLogic.validate("search_catalog","navigate",false,args("query","Da Lat","category","stay"),false);
        assertEquals("Da Lat",search.query());assertEquals("stay",search.category());assertFalse(search.confirm());
        assertNull(AgentActionLogic.validate("search_catalog","navigate",false,args("query","Da Lat","category","food"),false));
        assertNull(AgentActionLogic.validate("search_catalog","navigate",false,args("query","a","category","all","url","https://evil.invalid"),false));
        assertNull(AgentActionLogic.validate("open_map","navigate",false,args("lat","1","lng","2"),false));
        assertNull(AgentActionLogic.validate("open_map","navigate",false,args("query","a\nb"),false));
        assertNotNull(AgentActionLogic.validate("open_map","navigate",false,Collections.emptyMap(),false));
    }
    @Test public void noModelSuppliedTripIdsOrActionsWithoutSelectedScope(){
        assertNull(AgentActionLogic.validate("open_trip_editor","navigate",false,null,false));
        var valid=AgentActionLogic.validate("open_trip_editor","navigate",false,null,true);assertTrue(valid.tripScoped());
        assertNull(AgentActionLogic.validate("open_trip_editor","navigate",false,args("id","foreign"),true));
        assertNotNull(AgentActionLogic.validate("open_trip_hub","navigate",false,null,false));
    }
    @Test public void mutationAndWrongModeRejectedEvenWithConfirmation(){
        for(String type:Arrays.asList("delete_trip","pay","cancel_booking","startActivity","external_url","set_wallet"))assertNull(type,AgentActionLogic.validate(type,"navigate",true,null,true));
        assertNull(AgentActionLogic.validate("open_wallet","execute",true,null,true));
        assertNull(AgentActionLogic.validate("preview_itinerary","navigate",true,null,true));
        assertTrue(AgentActionLogic.validate("preview_itinerary","preview",false,null,true).preview());
    }
    @Test public void sensitiveNavigationAlwaysNeedsExplicitConfirmation(){
        assertTrue(AgentActionLogic.validate("open_wallet","navigate",false,null,false).confirm());
        assertTrue(AgentActionLogic.validate("lookup_booking","navigate",false,null,false).confirm());
        assertTrue(AgentActionLogic.validate("open_explore","navigate",true,null,false).confirm());
        assertFalse(AgentActionLogic.validate("open_explore","navigate",false,null,false).confirm());
    }
    @Test public void automaticNavigationGuardRejectsAmbiguousCompoundAndSensitive(){
        assertEquals("open_favorites",AgentActionLogic.directTarget("M\u1edf y\u00eau th\u00edch!"));
        assertEquals("open_map",AgentActionLogic.directTarget("Cho t\u00f4i xem b\u1ea3n \u0111\u1ed3"));
        assertNull(AgentActionLogic.directTarget("M\u1edf y\u00eau th\u00edch r\u1ed3i m\u1edf chuy\u1ebfn \u0111i"));
        assertNull(AgentActionLogic.directTarget("T\u00f4i mu\u1ed1n t\u00ecm kh\u00e1ch s\u1ea1n"));
        assertNull(AgentActionLogic.directTarget("M\u1edf v\u00ed"));
        assertNull(AgentActionLogic.directTarget("M\u1edf thanh to\u00e1n"));
    }
}