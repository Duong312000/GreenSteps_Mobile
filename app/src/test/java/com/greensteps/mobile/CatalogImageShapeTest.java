package com.greensteps.mobile;
import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;
public class CatalogImageShapeTest {
    @Test public void placeholderAndProductUseSameSquareShape() throws Exception {
        Path layouts=Path.of("src/main/res/layout");
        if (!Files.isDirectory(layouts)) layouts=Path.of("app/src/main/res/layout");
        String catalog=Files.readString(layouts.resolve("item_catalog.xml"));
        String placeholder=Files.readString(layouts.resolve("view_catalog_placeholder.xml"));
        for (String xml : new String[]{catalog,placeholder}) {
            assertTrue(xml.contains("app:layout_constraintDimensionRatio=\"H,1:1\""));
            assertTrue(xml.contains("@style/ShapeAppearance.GreenSteps.CatalogPhoto"));
            assertFalse(xml.contains("@style/TravelArch"));
        }
        assertTrue(catalog.contains("android:background=\"@color/gs_bg_canvas\""));
        assertTrue(catalog.contains("android:paddingHorizontal=\"3dp\""));
    }
}