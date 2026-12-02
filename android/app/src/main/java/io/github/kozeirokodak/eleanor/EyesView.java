package io.github.kozeirokodak.eleanor;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
final class EyesView extends View {
    private final Paint paint=new Paint(3);
    private float targetX,targetY,x,y;
    private long attentionUntil;
    private String state="idle";
    EyesView(Context c){super(c);setContentDescription("Olhos animados de Eleonor");}
    void state(String s){state=s;invalidate();}
    void look(float x,float y){targetX=Math.max(-1,Math.min(1,x));targetY=Math.max(-1,Math.min(1,y));attentionUntil=SystemClock.uptimeMillis()+2500;invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(Color.BLACK);
        long now=SystemClock.uptimeMillis();
        if(now>attentionUntil){
            if("idle".equals(state)){targetX=(float)Math.sin(now/3100.0)*.55f;targetY=(float)Math.sin(now/4300.0)*.2f;}
            else{targetX=0;targetY=0;}
        }
        x+=(targetX-x)*.14f;y+=(targetY-y)*.14f;
        float w=getWidth(),h=getHeight(),size=Math.min(w*.29f,h*.54f);
        float blink=1;long cycle=now%5100;
        if(cycle>4800)blink=Math.max(.07f,Math.abs(cycle-4950)/150f);
        float eyeHeight=size*1.10f*blink;
        if("thinking".equals(state))eyeHeight*=.76f;
        int color="listening".equals(state)?0xff8bf8ff:"speaking".equals(state)?0xff52edb6:"thinking".equals(state)?0xffa7b6ff:0xff52dcff;
        paint.setColor(color);
        for(float center:new float[]{w*.30f,w*.70f}){
            float cx=center+x*size*.30f,cy=h*.49f+y*size*.27f;
            c.drawRoundRect(cx-size*.40f,cy-eyeHeight*.5f,cx+size*.40f,cy+eyeHeight*.5f,size*.23f,size*.23f,paint);
        }
        if(isShown())postInvalidateDelayed(40);
    }
}
