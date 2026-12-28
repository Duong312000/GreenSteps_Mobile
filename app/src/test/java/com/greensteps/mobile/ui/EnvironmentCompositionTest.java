package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;
public class EnvironmentCompositionTest {
 @Test public void allThemesKeepIdenticalGeometryAndNoThemeHeader(){
  var reference=EnvironmentVisuals.composition(EnvironmentVisuals.profile(EnvironmentTheme.SEA));
  for(EnvironmentTheme theme:EnvironmentTheme.values()){
   var layout=EnvironmentVisuals.composition(EnvironmentVisuals.profile(theme));
   assertEquals(reference,layout);assertEquals(0,layout.headerDp());assertEquals(0,layout.seamDp());assertEquals(0,layout.sideMarginDp());
  }
 }
 @Test public void festivalStillRecognizesExistingHeritageContexts(){
  assertEquals(EnvironmentTheme.HERITAGE,EnvironmentTheme.detect("le hoi den long"));
  assertEquals(EnvironmentTheme.HERITAGE,EnvironmentTheme.detect("pho co Hoi An"));
 }
}