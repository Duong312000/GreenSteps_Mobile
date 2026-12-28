package com.greensteps.mobile.domain;

import org.junit.Test;
import static org.junit.Assert.*;

public class TripBudgetAlertRulesTest {
    @Test public void positiveOnly(){assertEquals(-1,TripBudgetAlertRules.band(0,10));assertEquals(-1,TripBudgetAlertRules.band(-1,10));assertEquals(-1,TripBudgetAlertRules.band(100,-1));}
    @Test public void exactBoundaries(){assertEquals(0,TripBudgetAlertRules.band(100,79));assertEquals(80,TripBudgetAlertRules.band(100,80));assertEquals(80,TripBudgetAlertRules.band(100,99));assertEquals(100,TripBudgetAlertRules.band(100,100));}
    @Test public void noRoundingDown(){assertEquals(0,TripBudgetAlertRules.band(101,80));assertEquals(80,TripBudgetAlertRules.band(101,81));}
    @Test public void jumpHighestOnly(){assertEquals(100,TripBudgetAlertRules.crossing(100,100,0,130));}
    @Test public void refundsRearm(){assertEquals(0,TripBudgetAlertRules.crossing(100,100,100,70));assertEquals(80,TripBudgetAlertRules.crossing(100,100,70,80));assertEquals(100,TripBudgetAlertRules.crossing(100,100,80,100));}
    @Test public void noSpamSameBand(){assertEquals(0,TripBudgetAlertRules.crossing(100,100,80,90));assertEquals(0,TripBudgetAlertRules.crossing(100,100,100,300));assertEquals(0,TripBudgetAlertRules.crossing(100,100,80,80));}
    @Test public void rebaseSilently(){assertEquals(0,TripBudgetAlertRules.crossing(100,80,79,100));assertEquals(0,TripBudgetAlertRules.crossing(100,-1,1,100));}
    @Test public void noOverflow(){long max=Long.MAX_VALUE;assertEquals(0,TripBudgetAlertRules.band(max,max-max/5-1));assertEquals(80,TripBudgetAlertRules.band(max,max-max/5));assertEquals(100,TripBudgetAlertRules.band(max,max));}
}