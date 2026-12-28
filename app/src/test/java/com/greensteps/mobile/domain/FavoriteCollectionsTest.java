package com.greensteps.mobile.domain;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class FavoriteCollectionsTest {
    @Test public void normalizedUniqueNamesAndRename(){
        FavoriteCollections.Book b=new FavoriteCollections.Book();b.create("a","  Đà Lạt ");assertEquals("Đà Lạt",b.find("a").name);
        try{b.create("b","đÀ lẠt");fail();}catch(IllegalArgumentException expected){}
        b.rename("a","ĐÀ LẠT");assertEquals("ĐÀ LẠT",b.find("a").name);b.validate();
    }
    @Test public void assignmentsPreserveMissingAndAllowExplicitRemoval(){
        FavoriteCollections.Book b=new FavoriteCollections.Book();b.create("a","A");
        Set<String> initial=Set.of("tour:x","service:y");b.assign("a",initial,initial,false);
        b.assign("a",Set.of("tour:x","service:z"),Set.of("service:z"),false);
        assertEquals(Set.of("service:y","service:z"),new HashSet<>(b.find("a").refs));assertEquals(1,b.unavailable("a",Set.of("service:z")));
        b.assign("a",Set.of("service:z"),Set.of("service:z"),true);assertEquals(List.of("service:z"),b.find("a").refs);b.validate();
    }
    @Test public void allowsSameFavoriteAcrossCollectionsAndDeletionHasNoSideEffects(){
        FavoriteCollections.Book b=new FavoriteCollections.Book();b.create("a","A");b.create("b","B");
        Set<String> refs=Set.of("tour:x");b.assign("a",refs,refs,false);b.assign("b",refs,refs,false);b.delete("a");
        assertNull(b.find("a"));assertEquals(List.of("tour:x"),b.find("b").refs);b.validate();
    }
    @Test public void scopeSeparatesGuestDeviceMemberDeviceAndAccount(){
        Set<String> scopes=new HashSet<>(List.of(FavoriteCollections.scope("guest",true),FavoriteCollections.scope("account:x",true),FavoriteCollections.scope("account:x",false),FavoriteCollections.scope("account:y",false)));assertEquals(4,scopes.size());
        try{FavoriteCollections.scope("guest",false);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void boundsAndInvalidReferencesFail(){
        FavoriteCollections.Book b=new FavoriteCollections.Book();for(int i=0;i<FavoriteCollections.MAX_COLLECTIONS;i++)b.create("id"+i,"Label"+i);
        try{b.create("z","Extra");fail();}catch(IllegalArgumentException expected){}
        try{b.assign("id0",Set.of("tour:a"),Set.of("tour:b"),false);fail();}catch(IllegalArgumentException expected){}
        Set<String> refs=new HashSet<>();for(int i=0;i<=FavoriteCollections.MAX_REFS;i++)refs.add("service:"+i);
        try{b.assign("id0",refs,refs,false);fail();}catch(IllegalArgumentException expected){}
        assertFalse(FavoriteCollections.validRef("unknown:a"));assertFalse(FavoriteCollections.validRef("tour:"));assertFalse(FavoriteCollections.validRef("tour:a\n"));
        assertTrue(b.find("id0").refs.isEmpty());
    }
}