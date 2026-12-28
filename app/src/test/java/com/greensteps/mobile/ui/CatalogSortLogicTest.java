package com.greensteps.mobile.ui;
import com.greensteps.mobile.data.model.CatalogItem;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogSortLogicTest {
    private CatalogItem item(String id,double cost,Double rating){
        CatalogItem row=new CatalogItem();row.id=id;row.cost=new JsonPrimitive(cost);row.rating=rating;return row;
    }
    private final CatalogItem a=item("unknown",0,null),b=item("higher",2000000,4.2),
        c=item("lower",500000,4.9),d=item("invalidRating",1000000,6.0),e=item("same",500000,4.9);
    private List<CatalogItem> fixture(){return new ArrayList<>(Arrays.asList(a,b,c,d,e));}
    @Test public void ascendingAndDescendingPlaceUnknownLastAndKeepTiesStable(){
        List<CatalogItem> rows=fixture();CatalogSortLogic.sort(rows,1);assertEquals(Arrays.asList(c,e,d,b,a),rows);
        rows=fixture();CatalogSortLogic.sort(rows,2);assertEquals(Arrays.asList(b,d,c,e,a),rows);
    }
    @Test public void ratingIgnoresMissingAndInvalidValuesAndPreservesDefaultOrder(){
        List<CatalogItem> rows=fixture();CatalogSortLogic.sort(rows,3);assertEquals(Arrays.asList(c,e,b,a,d),rows);
        rows=fixture();CatalogSortLogic.sort(rows,0);assertEquals(fixture(),rows);
    }
}
