package com.greensteps.mobile.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

/** Tiny original optical silhouettes: not stickers or independent animations.
 * Each is a prebuilt unit path, colored by the actual environment and used only
 * while a bounded existing pressure or reveal effect is already active. */
final class ThemeEnergyMotif {
    private static final Path[] SHAPES=new Path[6];
    private static final Path[] FILAMENTS=new Path[6];
    static {
        for(int kind=0;kind<6;kind++){SHAPES[kind]=shape(kind);FILAMENTS[kind]=filament(kind);}
    }
    private ThemeEnergyMotif(){}
    private static Path shape(int k){
        Path p=new Path();
        switch(k){
            case 0 -> { // water droplet, light bends around its rounded base
                p.moveTo(0,-1);p.cubicTo(-.18f,-.45f,-.77f,.05f,-.66f,.45f);p.cubicTo(-.53f,1,.55f,1,.67f,.36f);p.cubicTo(.75f,-.03f,.19f,-.56f,0,-1);
            }
            case 1 -> { // faceted mountain ice shard
                p.moveTo(-.07f,-1);p.lineTo(.65f,-.17f);p.lineTo(.23f,.98f);p.lineTo(-.66f,.27f);p.lineTo(-.07f,-1);
            }
            case 2 -> { // leaf glint and curved vein
                p.moveTo(-.71f,.76f);p.cubicTo(-.92f,-.14f,-.13f,-.81f,.93f,-.82f);p.cubicTo(.86f,.22f,.21f,.93f,-.71f,.76f);
            }
            case 3 -> { // elongated grain rather than a circular spark
                p.moveTo(-.05f,-1);p.cubicTo(-.75f,-.59f,-.64f,.41f,.26f,1);p.cubicTo(.81f,.39f,.58f,-.57f,-.05f,-1);
            }
            case 4 -> { // one rounded flowering petal with a slight curl
                p.moveTo(0,.98f);p.cubicTo(-.82f,.62f,-1,-.1f,-.65f,-.58f);p.cubicTo(-.28f,-1,.32f,-.93f,.60f,-.52f);p.cubicTo(.98f,-.07f,.6f,.58f,0,.98f);
            }
            default -> { // silk ember / folded ribbon
                p.moveTo(-.82f,-.31f);p.cubicTo(-.14f,-.94f,.29f,-.55f,.94f,-.8f);p.cubicTo(.39f,-.18f,.34f,.44f,-.54f,.89f);p.cubicTo(-.16f,.30f,-.82f,.13f,-.82f,-.31f);
            }
        }
        p.close();return p;
    }
    private static Path filament(int k){
        Path p=new Path();
        switch(k){
            case 0 -> {p.moveTo(-.33f,.43f);p.quadTo(-.43f,.10f,-.11f,-.38f);}
            case 1 -> {p.moveTo(-.07f,-.70f);p.lineTo(.04f,.61f);p.moveTo(.04f,-.07f);p.lineTo(.42f,-.18f);}
            case 2 -> {p.moveTo(-.54f,.56f);p.quadTo(.18f,-.29f,.70f,-.65f);}
            case 3 -> {p.moveTo(-.07f,-.68f);p.quadTo(.17f,.1f,.24f,.65f);}
            case 4 -> {p.moveTo(-.48f,-.42f);p.quadTo(-.30f,.19f,0,.63f);}
            default -> {p.moveTo(-.58f,-.28f);p.quadTo(.20f,-.63f,.52f,-.47f);}
        }
        return p;
    }
    static void draw(Canvas canvas,Paint paint,int kind,float x,float y,float size,float angle,int color,float power){
        if(kind<0||kind>=SHAPES.length||power<=.01f||size<=0)return;
        int save=canvas.save();canvas.translate(x,y);canvas.rotate(angle);canvas.scale(size,size);
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);paint.setAlpha(Math.round(210*Math.min(1f,power)));
        canvas.drawPath(SHAPES[kind],paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(Color.WHITE);paint.setStrokeWidth(.24f);paint.setAlpha(Math.round(247*Math.min(1f,power)));
        canvas.drawPath(FILAMENTS[kind],paint);
        paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);canvas.restoreToCount(save);
    }
}
