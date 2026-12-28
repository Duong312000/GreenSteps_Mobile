package com.greensteps.mobile.ui;
import org.junit.Test;
import com.greensteps.mobile.data.model.CatalogItem;
import static org.junit.Assert.*;
public class CatalogDisplayLabelsTest{
 @Test public void serviceCategoriesAreReadableVietnamese(){CatalogItem row=new CatalogItem();row.destination="Da Lat";row.type="stay";assertEquals("Da Lat \u2022 L\u01b0u tr\u00fa",row.getMetaLine());row.days="2";assertEquals("Da Lat \u2022 2 ng\u00e0y",row.getMetaLine());}
 @Test public void backendCodesDoNotLeakOntoCards(){CatalogItem row=new CatalogItem();row.badges=java.util.List.of("BADGE_UNKNOWN","BADGE_ECO_LOWCO2");assertEquals("Ph\u00e1t th\u1ea3i CO\u2082 th\u1ea5p",row.getGstcBadgeText());row.badges=java.util.List.of("green");assertEquals("Du l\u1ecbch xanh",row.getGstcBadgeText());}
}