package com.greensteps.mobile.ui;
import org.junit.Test;
import java.util.EnumSet;
import static org.junit.Assert.*;
public class EnvironmentDecisionTest {
    @Test public void mixedIntentNeverBecomesRandomDominantTheme(){
        assertTrue(EnvironmentTheme.explicitAmbiguous("bien va nui"));
        assertFalse(EnvironmentTheme.explicitAmbiguous("canh dong hoa"));
        assertNull(EnvironmentVisuals.itineraryContext("Tour bien va nui","Phu Quoc"));
    }
    @Test public void onlyRelevantStrongPreferenceCanResolveMixedItem(){
        var candidates=EnumSet.of(EnvironmentTheme.SEA,EnvironmentTheme.MOUNTAIN);
        int[] scores=new int[6];scores[EnvironmentVisuals.page(EnvironmentTheme.FLOWERS)]=100;
        assertNull(EnvironmentVisuals.selectRelevant(candidates,scores));
        scores[EnvironmentVisuals.page(EnvironmentTheme.SEA)]=6;scores[EnvironmentVisuals.page(EnvironmentTheme.MOUNTAIN)]=4;
        assertNull(EnvironmentVisuals.selectRelevant(candidates,scores));
        scores[EnvironmentVisuals.page(EnvironmentTheme.SEA)]=8;
        assertEquals(EnvironmentTheme.SEA,EnvironmentVisuals.selectRelevant(candidates,scores));
    }
}
