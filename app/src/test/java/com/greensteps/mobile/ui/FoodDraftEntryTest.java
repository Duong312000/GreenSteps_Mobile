package com.greensteps.mobile.ui;
import com.greensteps.mobile.data.model.FullApiModels;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class FoodDraftEntryTest {
 @Test public void addsIndependentFoodStopWithoutDuplicating(){
  var data=new ArrayList<List<Map<String,Object>>>();data.add(new ArrayList<>());data.add(new ArrayList<>());
  var draft=new FullApiModels.SaveItineraryRequest("id","Trip","Hue",2,50,0,data);
  var food=new FullApiModels.FoodPlaceItem();food.id="f1";food.name="Food";food.priceMin=20d;
  assertTrue(FoodDraftEntry.append(draft,2,food));assertTrue(data.get(0).isEmpty());assertEquals(70,draft.totalCost,0);
  assertEquals(false,data.get(1).get(0).get("isPartner"));assertEquals("dining",data.get(1).get(0).get("type"));
  assertFalse(FoodDraftEntry.append(draft,2,food));assertEquals(1,data.get(1).size());assertFalse(FoodDraftEntry.append(draft,3,food));
 }
}
