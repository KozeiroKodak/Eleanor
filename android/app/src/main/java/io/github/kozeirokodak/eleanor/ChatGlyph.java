package io.github.kozeirokodak.eleanor;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Small stroke icons on 48dp targets, independent of installed emoji fonts. */
final class ChatGlyph extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    String icon;
    float fraction;
    ChatGlyph(Context c,String name,int color,String label){
        super(c);icon=name;setContentDescription(label);
        p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(1.65f);p.setColor(color);
    }
    void line(Canvas c,float x,float y,float a,float b){c.drawLine(x,y,a,b,p);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.translate(getWidth()/2f,getHeight()/2f);
        float scale=getResources().getDisplayMetrics().density;c.scale(scale,scale);
        switch(icon){
            case "menu":for(int i=-6;i<=6;i+=6)line(c,-9,i,9,i);break;
            case "more":for(int i=-6;i<=6;i+=6)c.drawCircle(0,i,1,p);break;
            case "plus":line(c,0,-8,0,8);line(c,-8,0,8,0);break;
            case "stop":p.setStyle(Paint.Style.FILL);c.drawRoundRect(-6,-6,6,6,2,2,p);p.setStyle(Paint.Style.STROKE);break;
            case "send":line(c,0,-8,0,8);line(c,0,-8,-7,-1);line(c,0,-8,7,-1);break;
            case "mic":c.drawRoundRect(-3,-10,3,3,3,3,p);c.drawArc(-7,-7,7,7,0,180,false,p);line(c,0,7,0,10);break;
            case "ring":int color=p.getColor();p.setColor(0xff485052);c.drawCircle(0,0,11,p);p.setColor(color);c.drawArc(-11,-11,11,11,-90,360*fraction,false,p);break;
            case "copy":c.drawRoundRect(-5,-5,8,9,2,2,p);line(c,-9,-9,3,-9);line(c,-9,-9,-9,5);break;
            case "wave":c.drawCircle(0,0,16,p);for(int i=0;i<3;i++){float r=4+4*i;c.drawArc(-6-r,-r,-6+r,r,-40,80,false,p);}break;
        }
    }
}
