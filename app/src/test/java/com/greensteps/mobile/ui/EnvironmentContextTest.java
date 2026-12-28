package com.greensteps.mobile.ui;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.ServiceInfo;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class EnvironmentContextTest {
    private CatalogItem item(String title,String destination,String description){CatalogItem i=new CatalogItem();i.title=title;i.destination=destination;i.description=description;return i;}
    @Test public void ordinaryDestinationSearchDoesNotRequireThemeWords(){
        assertEquals("da lat",EnvironmentVisuals.travelQuery("tour Da Lat"));
        assertTrue(EnvironmentVisuals.matches(item("Langbiang - lang Cu Lan","Da Lat",null),"tour Da Lat"));
        assertEquals(EnvironmentTheme.SEA,EnvironmentVisuals.destinationContext("tour Phu Yen"));
        assertEquals(EnvironmentTheme.MOUNTAIN,EnvironmentVisuals.destinationContext("Sa Pa"));
        assertEquals(EnvironmentTheme.HERITAGE,EnvironmentVisuals.destinationContext("Hoi An"));
        assertNull(EnvironmentVisuals.destinationContext("Da Lat"));
        assertTrue(EnvironmentVisuals.destinationOptions("tour Da Lat").contains(EnvironmentTheme.FLOWERS));
        assertTrue(EnvironmentVisuals.destinationOptions("Ninh Binh").contains(EnvironmentTheme.COUNTRYSIDE));
        assertTrue(EnvironmentVisuals.destinationOptions("Hoi An").contains(EnvironmentTheme.HERITAGE));
    }
    @Test public void allSixHaveNaturalCatalogExamples(){
        String[] title={"Tour Mui Dien - Bai Mon","Ba Na Hills - Cau Vang","Linh Kien Pine Hill Forest Retreat","Workshop ca phe va nong trai huu co","Homestay Hoa Da Quy","Tham quan Chua Linh Phuoc"};
        EnvironmentTheme[] themes={EnvironmentTheme.SEA,EnvironmentTheme.MOUNTAIN,EnvironmentTheme.FOREST,EnvironmentTheme.COUNTRYSIDE,EnvironmentTheme.FLOWERS,EnvironmentTheme.HERITAGE};
        for(int i=0;i<title.length;i++)assertEquals(title[i],themes[i],EnvironmentVisuals.ofItem(item(title[i],"",null)));
    }
    @Test public void serviceNeighborhoodEvidenceIsNotIgnored(){
        CatalogItem lodging=item("Eco Deluxe","Da Lat",null);lodging.currentData=new ServiceInfo();lodging.currentData.areaDescription="Nghi tai resort giua rung thong, gan vuon quoc gia";
        assertEquals(EnvironmentTheme.FOREST,EnvironmentVisuals.ofItem(lodging));
        assertNull(EnvironmentVisuals.ofItem(item("Thue xe dien","Da Lat",null)));
    }
    @Test public void resultEvidenceWorksForOneActualTourAndMixedDestinations(){
        assertEquals(EnumSet.of(EnvironmentTheme.SEA),EnvironmentVisuals.resultCandidates(List.of(item("Tour Gan​h Da Dia - Dam O Loan".replace("\u200b",""),"Phu Yen",null))));
        var rows=List.of(item("Vuon hoa Da Lat","Da Lat",null),item("Rung thong Da Lat","Da Lat",null),item("Dich vu van chuyen","Da Lat",null));
        assertEquals(EnumSet.of(EnvironmentTheme.FLOWERS,EnvironmentTheme.FOREST),EnvironmentVisuals.resultCandidates(rows));
    }
    @Test public void balanceOnlyBreaksTiesBetweenRelevantEnvironments(){
        var options=EnumSet.of(EnvironmentTheme.FLOWERS,EnvironmentTheme.FOREST);int[] interest=new int[6],seen=new int[6];
        seen[EnvironmentVisuals.page(EnvironmentTheme.FOREST)]=5;interest[EnvironmentVisuals.page(EnvironmentTheme.SEA)]=16;
        assertEquals(EnvironmentTheme.FLOWERS,EnvironmentVisuals.balancedRelevant(options,interest,seen,EnvironmentTheme.FOREST));
        assertNull(EnvironmentVisuals.balancedRelevant(EnumSet.noneOf(EnvironmentTheme.class),interest,seen,EnvironmentTheme.SEA));
    }
    @Test public void themeDefaultsToForestAndExplicitChoiceIsPreserved(){
        assertEquals(EnvironmentTheme.FOREST,EnvironmentVisuals.selectedTheme(null,"SEA"));
        assertEquals(EnvironmentTheme.FOREST,EnvironmentVisuals.selectedTheme("manual",null));
        for(EnvironmentTheme theme:EnvironmentTheme.values())assertEquals(theme,EnvironmentVisuals.selectedTheme("manual",theme.name()));
        assertEquals(EnvironmentTheme.FLOWERS,EnvironmentVisuals.selectedTheme("auto","FLOWERS"));
    }
    @Test public void snapshotAuditIfProvided() throws Exception{
        String dir=System.getenv("GS_CATALOG_SNAPSHOT");if(dir==null)return;
        for(String category:List.of("tours","services")){
            var path=java.nio.file.Path.of(dir,"GS-Catalog-"+category+".json");if(!java.nio.file.Files.exists(path))continue;
            String json=java.nio.file.Files.readString(path).replace("\ufeff","");CatalogItem[] rows=new com.google.gson.Gson().fromJson(json,CatalogItem[].class);
            int[] strict=new int[6],candidate=new int[6];int unknown=0,mixed=0;
            for(CatalogItem i:rows){int[] scores=EnvironmentVisuals.itemEvidence(i);EnvironmentTheme theme=EnvironmentVisuals.bestEvidence(scores);if(theme!=null){strict[EnvironmentVisuals.page(theme)]++;candidate[EnvironmentVisuals.page(theme)]++;}else{var options=EnvironmentVisuals.relevantCandidates(scores);if(options.isEmpty())unknown++;else {mixed++;for(EnvironmentTheme t:options)candidate[EnvironmentVisuals.page(t)]++;}}}
            System.out.println("CATALOG "+category+" total="+rows.length+" strict="+Arrays.toString(strict)+" supported="+Arrays.toString(candidate)+" mixed="+mixed+" unknown="+unknown);
        }
    }
}