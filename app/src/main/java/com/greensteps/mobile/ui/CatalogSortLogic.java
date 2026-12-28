package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.CatalogItem;
import java.util.List;
import java.util.Comparator;

/** Stable rank of loaded catalog rows, never comparing different units as trip totals. */
final class CatalogSortLogic {
    static void sort(List<CatalogItem> rows,int mode){
        if(mode==1||mode==2)rows.sort(Comparator.comparingDouble(row->row.getSortPrice(mode==2)));
        else if(mode==3)rows.sort(Comparator.comparingDouble(CatalogSortLogic::ratingKey));
    }
    private static double ratingKey(CatalogItem row){
        return row.rating!=null&&Double.isFinite(row.rating)&&row.rating>0&&row.rating<=5?-row.rating:Double.POSITIVE_INFINITY;
    }
    private CatalogSortLogic(){}
}
