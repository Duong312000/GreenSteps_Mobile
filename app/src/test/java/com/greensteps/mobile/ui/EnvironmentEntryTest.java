package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;
public class EnvironmentEntryTest {
    @Test public void neutralEntryRestoresRatherThanRotates(){
        assertEquals(EnvironmentTheme.SEA,EnvironmentVisuals.restored("SEA"));
        assertEquals(EnvironmentTheme.FLOWERS,EnvironmentVisuals.restored("FLOWERS"));
        assertEquals(EnvironmentTheme.FOREST,EnvironmentVisuals.restored(null));
        assertEquals(EnvironmentTheme.FOREST,EnvironmentVisuals.restored("unknown"));
    }
    @Test public void savedTripContextIsMeaningfulNotProvinceGuess(){
        assertEquals(EnvironmentTheme.SEA,EnvironmentVisuals.itineraryContext("Da Nang bien xanh: Son Tra","Da Nang"));
        assertNull(EnvironmentVisuals.itineraryContext("Du lich Da Lat","Da Lat"));
        assertEquals(EnvironmentTheme.HERITAGE,EnvironmentVisuals.itineraryContext("Pho co Hoi An","Hoi An"));
    }
}
