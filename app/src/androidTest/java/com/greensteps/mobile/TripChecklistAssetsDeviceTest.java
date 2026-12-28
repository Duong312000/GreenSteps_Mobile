package com.greensteps.mobile;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.domain.TripChecklist;
import com.greensteps.mobile.domain.TripChecklistAssets;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class TripChecklistAssetsDeviceTest {
    @Test public void actualApkAssetContainsUsefulValidatedOfflineTemplates()throws Exception{
        var c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        try(var input=c.getAssets().open(TripChecklistAssets.FILE)){
            var actual=TripChecklistAssets.read(input,"Đà Lạt",3);
            var expected=TripChecklist.suggestions("Đà Lạt",3);
            assertFalse(actual.isEmpty());assertEquals(expected.size(),actual.size());
        }
        try(var input=c.getAssets().open(TripChecklistAssets.FILE)){assertFalse(TripChecklistAssets.read(input,"Vũng Tàu",2).isEmpty());}
    }
}
