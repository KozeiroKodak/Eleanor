package io.github.kozeirokodak.eleanor;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
final class EyesView extends View {
    private final Paint paint=new Paint(3);
    private final ModuleConfig cfg;
    private float targetX,targetY,x,y;
    private long attentionUntil;
    private String state="idle";
    private boolean diagnostic;private float[] points=new float[0];
    void diagnostic(boolean on){diagnostic=on;invalidate();}
    void face(float x,float y,float[] p){points=p;look(x,y);}
    void lost(){points=new float[0];attentionUntil=0;invalidate();}
    EyesView(Context c,ModuleConfig cfg){super(c);this.cfg=cfg;setContentDescription("Olhos animados de Eleonor");}
    void state(String s){state=s;invalidate();}
    void look(float x,float y){targetX=Math.max(-1,Math.min(1,x));targetY=Math.max(-1,Math.min(1,y));attentionUntil=SystemClock.uptimeMillis()+cfg.holdMs;invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(Color.BLACK);
        long now=SystemClock.uptimeMillis();
        if(now>attentionUntil){
            if("idle".equals(state)){targetX=(float)Math.sin(now/3100.0)*.55f;targetY=(float)Math.sin(now/4300.0)*.2f;}
            else{targetX=0;targetY=0;}
        }
        x+=(targetX-x)*cfg.smoothing;y+=(targetY-y)*cfg.smoothing;
        float w=getWidth(),h=getHeight(),size=Math.min(w*.29f,h*.54f);
        float blink=1;long cycle=now%cfg.blinkMs;
        if(cycle>cfg.blinkMs-300)blink=Math.max(.07f,Math.abs(cycle-(cfg.blinkMs-150))/150f);
        float eyeHeight=size*1.10f*blink;
        if("thinking".equals(state))eyeHeight*=.76f;
        int color="listening".equals(state)?0xff8bf8ff:"speaking".equals(state)?0xff52edb6:"thinking".equals(state)?0xffa7b6ff:cfg.color;
        paint.setColor(color);
        for(float center:new float[]{w*.30f,w*.70f}){
            float cx=center+x*size*cfg.travelX,cy=h*.49f+y*size*cfg.travelY;
            c.drawRoundRect(cx-size*.40f,cy-eyeHeight*.5f,cx+size*.40f,cy+eyeHeight*.5f,size*.23f,size*.23f,paint);
        }
        if(diagnostic){
            float width=Math.min(w*.27f,h*.28f),height=width;
            float left=w-width-8,top=8;
            paint.setColor(0xff17394a);c.drawRect(left,top,left+width,top+height,paint);
            paint.setColor(0xff9cefff);
            for(int i=0;i+1<points.length;i+=2)if(points[i]>=0&&points[i]<=1&&points[i+1]>=0&&points[i+1]<=1)c.drawCircle(left+points[i]*width,top+points[i+1]*height,Math.max(1,width/130),paint);
        }
        if(isShown())postInvalidateDelayed(40);
    }
}
