package com.greensteps.mobile.ui;

import java.util.*;

/** Bounded local search. Unselected or protected slots split independent runs. */
final class DayRouteOptimizer {
    enum Objective { DISTANCE, TIME }
    enum Mode {
        DRIVE("DRIVE",30), MOTORBIKE("TWO_WHEELER",25), WALK("WALK",4);
        final String api;final double speed;
        Mode(String api,double speed){this.api=api;this.speed=speed;}
    }
    record Metrics(double km,double minutes){
        boolean valid(){return Double.isFinite(km)&&km>=0&&Double.isFinite(minutes)&&minutes>=0;}
    }
    static boolean valid(Double lat, Double lng) {
        return lat!=null&&lng!=null&&Double.isFinite(lat)&&Double.isFinite(lng)&&Math.abs(lat)<=90&&Math.abs(lng)<=180;
    }
    static List<Integer> identity(int n){List<Integer> out=new ArrayList<>(n);for(int i=0;i<n;i++)out.add(i);return out;}
    /** Also reserve neighbours of hard anchors so both direct approaches to a booking stay unchanged. */
    static boolean[] protect(boolean[] selected,boolean[] hard){
        if(selected.length!=hard.length)throw new IllegalArgumentException();
        boolean[] out=selected.clone();
        for(int i=0;i<out.length;i++)if(i==0||i==out.length-1||hard[i]||i>0&&hard[i-1]||i+1<out.length&&hard[i+1])out[i]=false;
        return out;
    }
    static boolean hasRun(boolean[] movable){for(int i=2;i<movable.length-1;i++)if(movable[i-1]&&movable[i])return true;return false;}
    private static void check(double[][] pts, boolean[] movable){
        if(pts==null||movable==null||pts.length!=movable.length||pts.length>27||pts.length<2)throw new IllegalArgumentException("Invalid stops");
        for(double[] p:pts)if(p==null||p.length!=2||!valid(p[0],p[1]))throw new IllegalArgumentException("Invalid coordinates");
    }
    private static double[][] matrix(double[][] p){double[][] d=new double[p.length][p.length];for(int i=0;i<p.length;i++)for(int j=i+1;j<p.length;j++)d[i][j]=d[j][i]=km(p[i],p[j]);return d;}
    private static double km(double[] a,double[] b){double la=Math.toRadians(a[0]),lb=Math.toRadians(b[0]);double u=Math.sin((lb-la)/2),v=Math.sin(Math.toRadians(b[1]-a[1])/2);double h=u*u+Math.cos(la)*Math.cos(lb)*v*v;return 12742*Math.asin(Math.sqrt(Math.max(0,Math.min(1,h))));}
    private static double length(double[][] d,List<Integer> order,boolean matrix){double sum=0;for(int i=1;i<order.size();i++)sum+=d[order.get(i-1)][order.get(i)];return sum;}
    static double length(double[][] p,List<Integer> order){return length(matrix(p),order,true);}
    private static List<Integer> improve(double[][] d,boolean[] movable,List<Integer> seed,boolean reverse){
        List<Integer> order=new ArrayList<>(seed);int n=order.size();
        for(int pass=0;pass<Math.min(30,n*n);pass++){
            double best=length(d,order,true);int a=-1,b=-1;
            for(int i=1;i<n-1;i++)if(movable[i])for(int j=i+1;j<n-1&&movable[j];j++){
                if(reverse)Collections.reverse(order.subList(i,j+1));else Collections.swap(order,i,j);
                double score=length(d,order,true);
                if(reverse)Collections.reverse(order.subList(i,j+1));else Collections.swap(order,i,j);
                if(score+0.000001<best){best=score;a=i;b=j;}
            }
            if(a<0)break;if(reverse)Collections.reverse(order.subList(a,b+1));else Collections.swap(order,a,b);
        }
        return order;
    }
    static List<Integer> candidate(double[][] pts,boolean[] flexible){
        check(pts,flexible);return improve(matrix(pts),flexible,identity(pts.length),false);
    }
    /** Two diverse, deterministic distance-based candidates, evaluated with actual road metrics when available. */
    static List<List<Integer>> alternatives(double[][] pts,boolean[] flexible){
        check(pts,flexible);int n=pts.length;double[][] d=matrix(pts);List<Integer> original=identity(n),greedy=identity(n);
        for(int i=1;i<n-1;){
            if(!flexible[i]){i++;continue;}
            int end=i;while(end+1<n-1&&flexible[end+1])end++;
            List<Integer> remaining=new ArrayList<>(original.subList(i,end+1));int previous=greedy.get(i-1);
            for(int slot=i;slot<=end;slot++){
                int best=remaining.get(0);double score=Double.POSITIVE_INFINITY;
                for(int index:remaining){double v=d[previous][index]+d[index][end+1]/(remaining.size()+1.0);if(v<score){score=v;best=index;}}
                greedy.set(slot,best);remaining.remove(Integer.valueOf(best));previous=best;
            }
            i=end+1;
        }
        List<List<Integer>> out=new ArrayList<>();
        for(List<Integer> order:java.util.Collections.unmodifiableList(java.util.Arrays.asList(improve(d,flexible,original,false),improve(d,flexible,greedy,true)))){
            if(!order.equals(original)&&!out.contains(order)&&length(d,order,true)<length(d,original,true)-0.000001)out.add(order);
        }
        // A slightly longer straight-line arrangement can still be quicker or shorter on actual roads.
        // Keep at most two candidate routes; fill a missing second slot with the best nearby valid swap.
        if(out.size()<2){List<Integer> base=out.isEmpty()?original:out.get(0),near=null;double best=Double.POSITIVE_INFINITY;
            for(int i=1;i<n-2;i++)if(flexible[i]&&flexible[i+1]){
                List<Integer> option=new ArrayList<>(base);Collections.swap(option,i,i+1);
                if(option.equals(original)||out.contains(option))continue;
                double score=length(d,option,true);if(score<best){best=score;near=option;}
            }
            if(near!=null)out.add(near);
        }
        return out;
    }
    static Metrics estimate(double[][] points,List<Integer> order,Mode mode){
        double straight=length(points,order);return new Metrics(straight,straight*1.25/mode.speed*60);
    }
    static boolean improved(Metrics before,Metrics after,Objective objective){
        if(before==null||after==null||!before.valid()||!after.valid())return false;
        return objective==Objective.DISTANCE?before.km-after.km>=0.05:before.minutes-after.minutes>=1.0;
    }
    static double score(Metrics m,Objective objective){return objective==Objective.DISTANCE?m.km:m.minutes;}
    static boolean improved(double a,double t,double b,double u){return improved(new Metrics(a,t),new Metrics(b,u),Objective.DISTANCE)&&u<=t&&a>0&&t>0&&b>0&&u>0;}
    /** Preserve every fixed time slot. Check only changed legs; known dwell stays attached to its stop. */
    static boolean fitsChangedSlots(double[][] points,List<Integer> order,int[] slots,int[] dwell,Mode mode){
        if(points==null||order==null||slots==null||dwell==null)return false;
        int n=points.length;if(order.size()!=n||slots.length!=n||dwell.length!=n)return false;
        Set<Integer> seen=new HashSet<>();for(int i:order)if(i<0||i>=n||!seen.add(i))return false;
        for(int i=0;i<n;i++)if(slots[i]<0||slots[i]>=1440||dwell[i]<0||i>0&&slots[i]<=slots[i-1])return false;
        for(int slot=0;slot<n-1;slot++){
            int a=order.get(slot),b=order.get(slot+1);if(a==slot&&b==slot+1)continue;
            // Straight-line distance is conservative only as an estimate, never a road guarantee.
            double minutes=km(points[a],points[b])*1.25/mode.speed*60;
            if(!Double.isFinite(minutes)||Math.ceil(minutes)+dwell[a]>slots[slot+1]-slots[slot])return false;
        }
        return true;
    }
}