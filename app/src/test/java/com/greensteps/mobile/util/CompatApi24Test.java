package com.greensteps.mobile.util;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class CompatApi24Test {
    @Test public void unicodeWhitespaceAndTextPreserveJavaSemantics(){
        assertTrue(CompatText.isBlank(null));assertTrue(CompatText.isBlank(""));assertTrue(CompatText.isBlank("\t\n\u2003\u3000"));
        assertFalse(CompatText.isBlank("\u00a0"));assertFalse(CompatText.isBlank("\u2003a"));assertFalse(CompatText.isBlank("\ud83c\udf34"));
        assertEquals("a|null|b",CompatText.join("|","a",null,"b"));
        assertEquals("x, y",CompatText.join(", ",Arrays.asList("x","y")));
        assertEquals("",CompatText.join(",",Collections.emptyList()));
    }
    @Test public void immutableCopyRejectsNullAndDoesNotAlias(){
        List<String> source=new ArrayList<>(Arrays.asList("a","b"));
        List<String> copy=CompatCollections.immutableList(source);source.set(0,"c");assertEquals(Arrays.asList("a","b"),copy);
        try{copy.add("c");fail("copy must be immutable");}catch(UnsupportedOperationException expected){}
        try{CompatCollections.immutableList(Arrays.asList("a",null));fail("null element must be rejected");}catch(NullPointerException expected){}
        try{CompatCollections.immutableList(null);fail("null source must be rejected");}catch(NullPointerException expected){}
    }
}