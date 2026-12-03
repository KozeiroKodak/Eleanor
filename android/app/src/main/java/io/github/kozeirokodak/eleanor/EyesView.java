package io.github.kozeirokodak.eleanor;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import android.view.Choreographer;
import java.util.Locale;
import java.util.function.Consumer;
final class EyesView extends View {
    private final Paint paint=new Paint(3);
    private final ModuleConfig cfg;
    private float targetX,targetY,x,y;
    private long attentionUntil;
    private String state="idle";
    private static final float[] EMPTY=new float[0];
    private boolean diagnostic;private float[] points=EMPTY;
    private int fps=60;private boolean posted;
    private long nextFrameNs,lastDrawNs,windowNs;private int drawn;
    private Consumer<String> metrics;
    void performance(int target){if(fps!=target){fps=target;nextFrameNs=0;}}
    void metrics(Consumer<String> listener){metrics=listener;}
    private final Choreographer.FrameCallback frame=new Choreographer.FrameCallback(){
        @Override public void doFrame(long now){
            posted=false;if(!isAttachedToWindow()||!isShown()||getWindowVisibility()!=VISIBLE)return;
            long period=1000000000L/Math.max(1,fps);
            if(nextFrameNs==0||now+1000000L>=nextFrameNs){
                nextFrameNs=nextFrameNs==0||now-nextFrameNs>period*2?now+period:nextFrameNs+period;
                invalidate();
            }
            schedule();
        }
    };
    private void schedule(){if(!posted&&isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE){posted=true;Choreographer.getInstance().postFrameCallback(frame);}}
    private void unschedule(){if(posted){Choreographer.getInstance().removeFrameCallback(frame);posted=false;}nextFrameNs=lastDrawNs=windowNs=0;drawn=0;}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();schedule();}
    @Override protected void onDetachedFromWindow(){unschedule();super.onDetachedFromWindow();}
    @Override protected void onWindowVisibilityChanged(int v){super.onWindowVisibilityChanged(v);if(v==VISIBLE)schedule();else unschedule();}
    @Override protected void onVisibilityChanged(View changed,int v){super.onVisibilityChanged(changed,v);if(frame==null)return;if(isShown())schedule();else unschedule();}
    void diagnostic(boolean on){diagnostic=on;if(!on)points=EMPTY;}
    void face(float x,float y,float[] p){points=diagnostic?p:EMPTY;look(x,y);}
    void lost(){points=EMPTY;attentionUntil=0;}
    EyesView(Context c,ModuleConfig cfg){super(c);this.cfg=cfg;fps=cfg.performance.eyesFps;setContentDescription("Olhos animados de Eleonor");}
    void state(String s){state=s;}
    void look(float x,float y){targetX=Math.max(-1,Math.min(1,x));targetY=Math.max(-1,Math.min(1,y));attentionUntil=SystemClock.uptimeMillis()+cfg.holdMs;}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.drawColor(Color.BLACK);
        long now=SystemClock.uptimeMillis();
        if(now>attentionUntil){
            if("idle".equals(state)){targetX=(float)Math.sin(now/3100.0)*.55f;targetY=(float)Math.sin(now/4300.0)*.2f;}
            else{targetX=0;targetY=0;}
        }
        long nano=System.nanoTime();
        float alpha=VisionPerformance.interpolation(cfg.smoothing,lastDrawNs==0?40:(nano-lastDrawNs)/1000000f);lastDrawNs=nano;
        x+=(targetX-x)*alpha;y+=(targetY-y)*alpha;
        if(windowNs==0){windowNs=nano;drawn=0;}else drawn++;
        if(nano-windowNs>=cfg.performance.metricsMs*1000000L){
            if(metrics!=null)metrics.accept(String.format(Locale.US,"Olhos: %.1f FPS (meta %d) · desenho",drawn*1e9/(nano-windowNs),fps));
            windowNs=nano;drawn=0;
        }
        float w=getWidth(),h=getHeight(),size=Math.min(w*.29f,h*.54f);
        float blink=1;long cycle=now%cfg.blinkMs;
        if(cycle>cfg.blinkMs-300)blink=Math.max(.07f,Math.abs(cycle-(cfg.blinkMs-150))/150f);
        float eyeHeight=size*1.10f*blink;
        if("thinking".equals(state))eyeHeight*=.76f;
        int color="listening".equals(state)?0xff8bf8ff:"speaking".equals(state)?0xff52edb6:"thinking".equals(state)?0xffa7b6ff:cfg.color;
        paint.setColor(color);
        for(int i=0;i<2;i++){
            float cx=w*(i==0?.30f:.70f)+x*size*cfg.travelX,cy=h*.49f+y*size*cfg.travelY;
            c.drawRoundRect(cx-size*.40f,cy-eyeHeight*.5f,cx+size*.40f,cy+eyeHeight*.5f,size*.23f,size*.23f,paint);
        }
        if(diagnostic){
            float width=Math.min(w*.27f,h*.28f),height=width;
            float left=w-width-8,top=8;
            paint.setColor(0xff17394a);c.drawRect(left,top,left+width,top+height,paint);
            paint.setColor(0xff9cefff);
            for(int i=0;i+1<points.length;i+=2)if(points[i]>=0&&points[i]<=1&&points[i+1]>=0&&points[i+1]<=1)c.drawCircle(left+points[i]*width,top+points[i+1]*height,Math.max(1,width/130),paint);
        }
        schedule();
    }
}
