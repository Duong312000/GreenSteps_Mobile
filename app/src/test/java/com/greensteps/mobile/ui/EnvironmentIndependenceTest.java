package com.greensteps.mobile.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;
import static org.junit.Assert.*;

public class EnvironmentIndependenceTest {
    @Test public void bannerAndEnvironmentAreSeparatePaths()throws Exception{
        Path p=Path.of("src/main/java/com/greensteps/mobile/ui/HomeFragment.java");
        if(!Files.exists(p))p=Path.of("app").resolve(p);
        String s=Files.readString(p);
        String banner=s.substring(s.indexOf("private void updateCover(int position)"),s.indexOf("private void drawThemePalette",s.indexOf("private void updateCover(int position)")));
        assertTrue(banner.contains("setBannerScene(covers[position])"));
        assertFalse(banner.contains("EnvironmentVisuals.observed"));
        assertFalse(banner.contains("applyTheme("));
        String rotate=s.substring(s.indexOf("private final Runnable rotateBanner"),s.indexOf("private void setCoverMotion"));
        assertFalse(rotate.contains("applyTheme("));
        assertFalse(rotate.contains("EnvironmentVisuals"));
        String apply=s.substring(s.indexOf("private void applyTheme("),s.indexOf("@Override public void onResume()"));
        String palette=s.substring(s.indexOf("private void drawThemePalette"));
        for(String property:new String[]{"lobbyBackdrop","heroPhoto","heroSubtitle","heroCaption","exploreCover"})
            assertFalse(property,apply.contains(property));
        assertFalse(palette.contains("heroSubtitle.setTextColor"));
        assertFalse(palette.contains("heroCaption.setTextColor"));
        assertFalse(palette.contains("exploreCover.setBackgroundTintList"));
        assertEquals(-1,EnvironmentVisuals.bannerProfile().pattern());
        for(var theme:EnvironmentTheme.values())assertNotSame(EnvironmentVisuals.bannerProfile(),EnvironmentVisuals.profile(theme));

    }
}
