package com.greensteps.mobile;
import com.greensteps.mobile.util.ItineraryPhotos;
import com.greensteps.mobile.data.model.FullApiModels;
import com.google.gson.JsonParser;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;
public class ItineraryPhotosTest {
 @Test public void storedPhotosArraySupportsObjects(){assertEquals("https://example.com/a.jpg",ItineraryPhotos.stored(JsonParser.parseString("{\"photos\":[{\"url\":\"https://example.com/a.jpg\"}]}").getAsJsonObject()));}
 @Test public void geographicNamedMatchNeverChoosesUnspecifiedMeal(){var p=new FullApiModels.MapPlaceItem();p.title="Ho Xuan Huong Da Lat";p.destination="Da Lat";p.lat=11.94;p.lng=108.44;p.img="https://example.com/lake.jpg";
 assertEquals(p.img,ItineraryPhotos.matchingMap("Dap xe quanh Ho Xuan Huong","Da Lat",11.943,108.443,null,List.of(p)));
 assertEquals("",ItineraryPhotos.matchingMap("An trua Da Lat","Da Lat",11.943,108.443,null,List.of(p)));
 assertEquals("",ItineraryPhotos.matchingMap("Dap xe quanh Ho Xuan Huong","Hoi An",15.8,108.3,null,List.of(p)));}
}
