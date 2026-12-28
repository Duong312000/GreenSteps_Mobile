package com.greensteps.mobile;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.res.XmlResourceParser;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.xmlpull.v1.XmlPullParser;
import static org.junit.Assert.*;

/** Verifies compiled backup policy resources without running backup or accessing any personal data. */
@RunWith(AndroidJUnit4.class)
public class BackupRulesDeviceTest {
    private static final Set<String> SENSITIVE=new HashSet<>(Arrays.asList("greensteps_session.xml","guest_sepay_receipt.xml"));
    @Test public void compiledBackupRulesExcludeCapabilitiesOnBothPlatforms() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(!BuildConfig.STAGING,(c.getApplicationInfo().flags&ApplicationInfo.FLAG_ALLOW_BACKUP)!=0);
        Set<String> legacy=new HashSet<>();
        try(XmlResourceParser p=c.getResources().getXml(R.xml.secure_backup_rules)){
            for(int e=p.getEventType();e!=XmlPullParser.END_DOCUMENT;e=p.next())if(e==XmlPullParser.START_TAG){
                if("exclude".equals(p.getName())&&"sharedpref".equals(p.getAttributeValue(null,"domain")))legacy.add(p.getAttributeValue(null,"path"));
                assertNotEquals("No blanket backup suppression","include",p.getName());
            }
        }
        assertEquals(SENSITIVE,legacy);
        Map<String,Set<String>> sections=new HashMap<>();String active=null;boolean encryption=false;
        try(XmlResourceParser p=c.getResources().getXml(R.xml.secure_data_extraction_rules)){
            for(int e=p.getEventType();e!=XmlPullParser.END_DOCUMENT;e=p.next()){
                if(e==XmlPullParser.START_TAG){String name=p.getName();
                    if("cloud-backup".equals(name)||"device-transfer".equals(name)){
                        active=name;sections.put(name,new HashSet<>());
                        if("cloud-backup".equals(name))encryption=p.getAttributeBooleanValue(null,"disableIfNoEncryptionCapabilities",false);
                    }else if("exclude".equals(name)&&active!=null&&"sharedpref".equals(p.getAttributeValue(null,"domain")))sections.get(active).add(p.getAttributeValue(null,"path"));
                    assertNotEquals("No blanket backup suppression","include",name);
                }else if(e==XmlPullParser.END_TAG&&Objects.equals(active,p.getName()))active=null;
            }
        }
        assertTrue(encryption);assertEquals(SENSITIVE,sections.get("cloud-backup"));assertEquals(SENSITIVE,sections.get("device-transfer"));
    }
}