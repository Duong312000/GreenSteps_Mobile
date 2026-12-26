package com.greensteps.mobile;
import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import static org.junit.Assert.*;
public class ScheduleSheetLayoutTest {
    private Element find(Element root, String id) {
        if (("@+id/"+id).equals(root.getAttribute("android:id"))) return root;
        NodeList children=root.getChildNodes();
        for(int i=0;i<children.getLength();i++) if(children.item(i) instanceof Element) {
            Element result=find((Element)children.item(i),id); if(result!=null)return result;
        }
        return null;
    }
    @Test public void mapAndDraggableItineraryAreStackedAndCheckoutPinned() throws Exception {
        Path path=Path.of("src/main/res/layout/activity_schedule_editor.xml");
        if(!Files.exists(path))path=Path.of("app").resolve(path);
        Element root=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(path.toFile()).getDocumentElement();
        Element frame=find(root,"editorMapSheet"), map=find(root,"panelMapContainer"), sheet=find(root,"scheduleSheet"), day=find(root,"editorDayHeader"), list=find(root,"panelScheduleList"), checkout=find(root,"bottomCheckoutBar");
        assertNotNull(frame);assertNotNull(map);assertNotNull(sheet);assertNotNull(day);assertNotNull(list);assertNotNull(checkout);
        assertSame(frame,map.getParentNode());assertSame(frame,sheet.getParentNode());
        assertTrue((map.compareDocumentPosition(sheet)&Node.DOCUMENT_POSITION_FOLLOWING)!=0);
        assertSame(sheet,day.getParentNode());assertSame(sheet,list.getParentNode());
        assertTrue(sheet.getAttribute("app:layout_behavior").contains("BottomSheetBehavior"));
        assertEquals("false",sheet.getAttribute("app:behavior_hideable"));
        assertSame(root,checkout.getParentNode());assertEquals("visible",map.getAttribute("android:visibility"));
    }
}
