package com.greensteps.mobile.util;
import org.junit.Test;import static org.junit.Assert.*;
public class MapPinGroupsTest {
 @Test public void identicalLocationsAreGrouped(){assertEquals(MapPinGroups.key(16.07,108.20),MapPinGroups.key(16.070001,108.200001));}
 @Test public void distinctLocationsAreNotGrouped(){assertNotEquals(MapPinGroups.key(16.07,108.20),MapPinGroups.key(16.071,108.20));}
}
