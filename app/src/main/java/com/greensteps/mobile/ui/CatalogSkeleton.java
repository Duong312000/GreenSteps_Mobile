package com.greensteps.mobile.ui;
import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.*;
import android.widget.LinearLayout;
/** Masks a single travelling GPU gradient to the existing square thumbnail and skeleton bars. */
public final class CatalogSkeleton extends LinearLayout {
 private final LoadingPulse pulse;private final Path shapes=new Path();private final Rect rect=new Rect();private final RectF bounds=new RectF();private final float dp;
 public CatalogSkeleton(Context c,AttributeSet attrs){super(c,attrs);pulse=new LoadingPulse(this);dp=getResources().getDisplayMetrics().density;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);}
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();pulse.refresh();}
 @Override protected void onDetachedFromWindow(){pulse.stop();super.onDetachedFromWindow();}
 @Override public void onVisibilityAggregated(boolean shown){super.onVisibilityAggregated(shown);if(pulse!=null){if(shown)pulse.refresh();else pulse.stop();}}
 @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(pulse!=null){if(visibility==VISIBLE)pulse.refresh();else pulse.stop();}}
 @Override protected void onLayout(boolean changed,int l,int t,int r,int b){super.onLayout(changed,l,t,r,b);shapes.reset();collect(this);pulse.size(getWidth());pulse.refresh();}
 private void collect(ViewGroup parent){for(int i=0;i<parent.getChildCount();i++){View v=parent.getChildAt(i);if(v.getVisibility()!=VISIBLE)continue;if(v instanceof ViewGroup){collect((ViewGroup)v);continue;}v.getDrawingRect(rect);offsetDescendantRectToMyCoords(v,rect);bounds.set(rect);float radius=v instanceof android.widget.ImageView?10*dp:Math.min(5*dp,bounds.height()/2);shapes.addRoundRect(bounds,radius,radius,Path.Direction.CW);}}
 @Override protected void dispatchDraw(Canvas canvas){super.dispatchDraw(canvas);if(pulse.active())canvas.drawPath(shapes,pulse.overlay());}
}
