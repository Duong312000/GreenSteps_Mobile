package com.greensteps.mobile.ui;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;
public class DayRouteOptimizerTest {
 @Test public void movesOnlySelectedMiddleStops(){
   double[][] p={{0,0},{0,3},{0,1},{0,2},{0,4}};
   assertEquals(Arrays.asList(0,2,1,3,4),DayRouteOptimizer.candidate(p,new boolean[]{true,true,true,false,true}));
   assertEquals(Arrays.asList(0,1,2,3,4),DayRouteOptimizer.candidate(p,new boolean[]{true,false,true,false,true}));
 }
 @Test public void requiresRoadImprovement(){
   assertTrue(DayRouteOptimizer.improved(10,30,8,25));
   assertFalse(DayRouteOptimizer.improved(10,30,8,35));
   assertFalse(DayRouteOptimizer.improved(10,30,10,25));
   assertFalse(DayRouteOptimizer.improved(10,30,Double.NaN,25));
 }
 @Test public void validCoordinates(){
   assertFalse(DayRouteOptimizer.valid(null,12d));assertFalse(DayRouteOptimizer.valid(91d,0d));
   assertFalse(DayRouteOptimizer.valid(12d,Double.NaN));assertTrue(DayRouteOptimizer.valid(11.94,108.42));
 }
 @Test public void protectedStopsAndDirectApproachesRemainFixed(){
   boolean[] all={true,true,true,true,true,true,true,true},hard={false,false,false,false,true,false,false,false};
   assertArrayEquals(new boolean[]{false,true,true,false,false,false,true,false},DayRouteOptimizer.protect(all,hard));
   assertTrue(DayRouteOptimizer.hasRun(DayRouteOptimizer.protect(all,hard)));
   assertFalse(DayRouteOptimizer.hasRun(new boolean[]{false,true,false,true,false}));
 }
 @Test public void neverCrossesUnselectedAnchor(){
   double[][] p={{0,0},{0,7},{0,6},{0,5},{0,1},{0,2},{0,8}};
   var orders=DayRouteOptimizer.alternatives(p,new boolean[]{false,true,true,false,true,true,false});
   for(var order:orders){assertEquals(Integer.valueOf(3),order.get(3));assertTrue(order.subList(1,3).containsAll(Arrays.asList(1,2)));assertTrue(order.subList(4,6).containsAll(Arrays.asList(4,5)));assertEquals(new java.util.HashSet<>(DayRouteOptimizer.identity(7)),new java.util.HashSet<>(order));}
 }
 @Test public void objectivesUseRealMetricAndDirection(){
   var a=new DayRouteOptimizer.Metrics(10,30);var longerButFaster=new DayRouteOptimizer.Metrics(12,20);
   assertTrue(DayRouteOptimizer.improved(a,longerButFaster,DayRouteOptimizer.Objective.TIME));
   assertFalse(DayRouteOptimizer.improved(a,longerButFaster,DayRouteOptimizer.Objective.DISTANCE));
   assertFalse(DayRouteOptimizer.improved(a,new DayRouteOptimizer.Metrics(Double.NaN,1),DayRouteOptimizer.Objective.TIME));
 }
 @Test public void approximateSlotFitAccountsForDwellAndMode(){
   double[][] p={{0,0},{0,.02},{0,.01},{0,.03}};var order=Arrays.asList(0,2,1,3);int[] slots={480,510,540,570};
   assertTrue(DayRouteOptimizer.fitsChangedSlots(p,order,slots,new int[]{0,0,0,0},DayRouteOptimizer.Mode.DRIVE));
   assertFalse(DayRouteOptimizer.fitsChangedSlots(p,order,slots,new int[]{0,0,29,0},DayRouteOptimizer.Mode.DRIVE));
   assertFalse(DayRouteOptimizer.fitsChangedSlots(p,order,new int[]{480,490,500,510},new int[]{0,0,0,0},DayRouteOptimizer.Mode.WALK));
   assertTrue(DayRouteOptimizer.estimate(p,order,DayRouteOptimizer.Mode.WALK).minutes()>DayRouteOptimizer.estimate(p,order,DayRouteOptimizer.Mode.DRIVE).minutes());
 }
 @Test public void rejectsDuplicateOrInvalidSlots(){
   double[][] p={{0,0},{0,1},{0,2},{0,3}};
   assertFalse(DayRouteOptimizer.fitsChangedSlots(p,Arrays.asList(0,2,2,3),new int[]{480,500,520,540},new int[4],DayRouteOptimizer.Mode.DRIVE));
   assertFalse(DayRouteOptimizer.fitsChangedSlots(p,Arrays.asList(0,2,1,3),new int[]{480,480,520,540},new int[4],DayRouteOptimizer.Mode.DRIVE));
 }
 @Test public void boundedNearbyCandidateAllowsRoadTimeComparison(){
   double[][] p={{0,0},{0,1},{0,2},{0,3}};boolean[] selected={false,true,true,false};
   assertEquals(DayRouteOptimizer.identity(4),DayRouteOptimizer.candidate(p,selected));
   var orders=DayRouteOptimizer.alternatives(p,selected);
   assertEquals(1,orders.size());assertEquals(Arrays.asList(0,2,1,3),orders.get(0));
   assertFalse(DayRouteOptimizer.improved(DayRouteOptimizer.estimate(p,DayRouteOptimizer.identity(4),DayRouteOptimizer.Mode.DRIVE),DayRouteOptimizer.estimate(p,orders.get(0),DayRouteOptimizer.Mode.DRIVE),DayRouteOptimizer.Objective.TIME));
   assertTrue(DayRouteOptimizer.alternatives(new double[][]{{0,0},{0,4},{0,1},{0,3},{0,2},{0,5}},new boolean[]{false,true,true,true,true,false}).size()<=2);
 }
}