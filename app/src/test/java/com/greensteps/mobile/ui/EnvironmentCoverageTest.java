package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;
public class EnvironmentCoverageTest {
 @Test public void allSixThemesGetEqualNeutralExposure(){
  assertEquals(6, EnvironmentVisuals.ORDER.length);
  int[] seen=new int[6];
  for(int i=0;i<24;i++)seen[EnvironmentVisuals.leastSeen(seen)]++;
  assertArrayEquals(new int[]{4,4,4,4,4,4},seen);
 }
 @Test public void explicitSceneryNotRandomPlaceOrAmbiguousActivity(){
  assertNull(EnvironmentTheme.detect("Đà Lạt"));
  assertNull(EnvironmentTheme.detect("nghỉ dưỡng"));
  assertNull(EnvironmentTheme.detect("biển và núi"));
  assertEquals(EnvironmentTheme.FLOWERS,EnvironmentTheme.detect("vườn cẩm tú cầu Đà Lạt"));
 }
}
