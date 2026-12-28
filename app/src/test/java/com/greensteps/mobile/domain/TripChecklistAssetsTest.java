package com.greensteps.mobile.domain;

import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

public class TripChecklistAssetsTest {
    private static final String ROW = "{\"id\":\"test:thing\",\"title\":\"Đồ thử\",\"category\":\"Hành lý\",\"quantity\":1,\"important\":true,\"perDay\":true,\"matchAny\":[]}";
    private static String catalog(String rows) { return "{\"version\":1,\"templates\":["+rows+"]}"; }
    private static InputStream bytes(String text) {return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));}
    private static List<TripChecklist.Suggestion> read(String json,String destination,int days) throws IOException {
        return TripChecklistAssets.read(bytes(json),destination,days);
    }
    private static void same(List<TripChecklist.Suggestion> expected,List<TripChecklist.Suggestion> actual) {
        assertEquals(expected.size(),actual.size());
        for(int i=0;i<expected.size();i++) { TripChecklist.Suggestion a=expected.get(i), b=actual.get(i);
            assertEquals(a.id,b.id); assertEquals(a.title,b.title); assertEquals(a.category,b.category);
            assertEquals(a.quantity,b.quantity); assertEquals(a.important,b.important);
        }
    }
    @Test public void loadsCustomVersionedUtf8AssetAndClampsDays() throws Exception {
        List<TripChecklist.Suggestion> result=read(catalog(ROW),"",20);
        assertEquals(1,result.size()); assertEquals("Đồ thử",result.get(0).title); assertEquals(7,result.get(0).quantity);
        assertEquals(1,read(catalog(ROW),"",0).get(0).quantity);
    }
    @Test public void destinationMatchingNormalizedAndGenericKept() throws Exception {
        String coastal=ROW.replace("test:thing","beach:test").replace("Đồ thử","Biển thử").replace("[]","[\"da nang\"]");
        assertEquals(2,read(catalog(ROW+","+coastal),"Đà Nẵng",2).size());
        assertEquals(1,read(catalog(ROW+","+coastal),"Hà Nội",2).size());
    }
    @Test public void invalidOrMissingFallsBack() {
        for(String invalid:Arrays.asList("{}",catalog(ROW+","+ROW),catalog(ROW.replace("\"quantity\":1","\"quantity\":0")),
                catalog(ROW.replace("\"quantity\":1","\"quantity\":\"1\"")),catalog(ROW.replace("true","\"true\"")),
                catalog(ROW).replace("\"version\":1","\"version\":2"),catalog(ROW).replace("Hành lý","Invalid"),
                catalog(ROW)+" garbage",catalog(ROW.replace("[]","[\"bien\"]")))) {
            same(TripChecklist.suggestions("Đà Nẵng",3),TripChecklistAssets.load(bytes(invalid),"Đà Nẵng",3));
        }
        same(TripChecklist.suggestions("",1),TripChecklistAssets.load(null,"",1));
        same(TripChecklist.suggestions("",1),TripChecklistAssets.load(new ByteArrayInputStream(new byte[32769]),"",1));
        same(TripChecklist.suggestions("",1),TripChecklistAssets.load(new ByteArrayInputStream(new byte[]{(byte)0xff}),"",1));
    }
    @Test public void strictReaderRejectsDuplicateKeysLenientSyntaxAndWrongTokens() {
        for(String malformed:Arrays.asList(
            catalog(ROW).replace("\"version\":1","\"version\":1,\"version\":1"),
            catalog(ROW.replace("\"quantity\":1","\"quantity\":1,\"quantity\":1")),
            catalog(ROW.replace("\"quantity\":1","\"quantity\":1.0")),
            catalog(ROW.replace("\"quantity\":1","\"quantity\":1e0")),
            catalog(ROW.replace("\"quantity\":1","\"quantity\":null")),
            catalog(ROW.replace("\"quantity\":1","\"quantity\":{}")),
            catalog(ROW).replace("\"version\"","version"),
            "/* comment */" + catalog(ROW), catalog(ROW)+catalog(ROW))) {
            same(TripChecklist.suggestions("",1),TripChecklistAssets.load(bytes(malformed),"",1));
        }
    }
    @Test public void bundledCatalogMatchesExistingBehavior() throws Exception {
        Path asset=Paths.get("src/main/assets",TripChecklistAssets.FILE);
        if(!Files.exists(asset))asset=Paths.get("app/src/main/assets",TripChecklistAssets.FILE);
        assertTrue("Bundled asset must exist",Files.isRegularFile(asset));
        for(String destination:Arrays.asList("","Đà Lạt","Nha Trang","Đà Nẵng / Sa Pa")) {
            for(int days:new int[]{0,3,10}) {
                try(InputStream input=Files.newInputStream(asset)) {
                    same(TripChecklist.suggestions(destination,days),TripChecklistAssets.read(input,destination,days));
                }
            }
        }
    }
    @Test public void previewThenApplyPreservesExistingProgressAndAvoidsDuplicate() throws Exception {
        TripChecklist.State state=new TripChecklist.State();
        List<TripChecklist.Suggestion> suggestions=read(catalog(ROW),"",3);
        assertTrue(state.items.isEmpty());
        Set<String> selected=Collections.singleton("test:thing");
        assertEquals(1,TripChecklist.applySuggestions(state,suggestions,selected));
        state.items.get(0).completedQuantity=2;
        assertEquals(0,TripChecklist.applySuggestions(state,suggestions,selected));
        assertEquals(1,state.items.size());assertEquals(2,state.items.get(0).completedQuantity);
    }
}
