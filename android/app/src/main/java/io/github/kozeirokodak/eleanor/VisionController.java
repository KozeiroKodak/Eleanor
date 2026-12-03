package io.github.kozeirokodak.eleanor;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.Bitmap;
import android.app.ActivityManager;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import android.graphics.Rect;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.*;
import android.util.Size;
import java.nio.ByteBuffer;
import java.util.*;

final class VisionController {
    interface Listener{void status(String text);void attention(float x,float y);void face(float x,float y,float[] points,String text);void metrics(String text);void lost();}
    private final CameraManager manager;
    private final Context context;
    private final ModuleConfig cfg;
    private final ExecutorService detector=Executors.newSingleThreadExecutor(r->new Thread(()->{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);r.run();},"eleanor-face"));
    private final AtomicBoolean processing=new AtomicBoolean();
    private FaceTracker tracker;
    private VisionBenchmark stats;
    private int tracking=FaceTracker.NATIVE;
    private volatile int displayDegrees;
    private long lastFrontFace, lastProcessed, lastMetrics;
    private boolean trackerFailed;
    private String config="";
    private long lastPss;
    private volatile boolean voiceLoad,thinkingLoad,constrained,critical,diagnostic;
    private long lastPressure,lastPauseReport,lastNativeReport;
    private boolean ramCritical;
    private String activeStream="";private long streamStarted;
    private int[] rgbBuffer;
    private VisionBenchmark nativeStats;
    void load(boolean voice,boolean thinking,boolean limited,boolean stopped){voiceLoad=voice;thinkingLoad=thinking;constrained=limited;critical=stopped;}
    void diagnostic(boolean enabled){diagnostic=enabled;}
    private int interval(Slot s,long now){
        return cfg.performance.interval(cfg.intervalMs,s.lastFace>0&&now-s.lastFace<Math.max(cfg.faceHoldMs,cfg.performance.busyMs*2L),voiceLoad,thinkingLoad,constrained);
    }
    private String loadLabel(){return critical?"pausado":thinkingLoad||constrained?"reduzido":voiceLoad?"voz":"adaptativo";}
    private boolean paused(int e,long now){
        if(now-lastPressure>=1000||lastPressure==0){
            lastPressure=now;ActivityManager am=(ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi=new ActivityManager.MemoryInfo();am.getMemoryInfo(mi);
            PowerManager pm=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
            ramCritical=mi.lowMemory||mi.availMem<180L*1048576||pm.getCurrentThermalStatus()>=4;
        }
        boolean pause=critical||ramCritical;
        if(pause&&now-lastPauseReport>=cfg.performance.metricsMs){lastPauseReport=now;metrics(e,"Visão pausada: RAM ou temperatura crítica");}
        return pause;
    }
    private final HandlerThread thread=new HandlerThread("eleanor-vision",android.os.Process.THREAD_PRIORITY_BACKGROUND);
    private final Handler worker,ui=new Handler(Looper.getMainLooper());
    private final Listener listener;
    private volatile int epoch;
    private volatile boolean active;
    private final List<Slot> slots=new ArrayList<>();
    private int wanted=0;
    private boolean alternating,frontTurn=true;
    private String front,back;
    private long lastAttention;
    private static final class Slot{
        final String id; final boolean front; final CameraCharacteristics chars;
        long lastFace;
        CameraDevice camera; CameraCaptureSession session; ImageReader reader;
        final int[] previous=new int[16*12];boolean previousValid;long lastFrame,lastNative;
        private boolean leased;private ImageReader deferredReader;
        synchronized boolean lease(ImageReader owner){if(reader!=owner||leased)return false;leased=true;return true;}
        synchronized void release(Image image){
            try{image.close();}finally{leased=false;if(deferredReader!=null){deferredReader.close();deferredReader=null;}}
        }
        Slot(String id,boolean front,CameraCharacteristics c){this.id=id;this.front=front;chars=c;}
        synchronized void close(){
            if(session!=null)session.close();if(camera!=null)camera.close();
            if(reader!=null){reader.setOnImageAvailableListener(null,null);if(leased)deferredReader=reader;else reader.close();}
            session=null;camera=null;reader=null;
        }
    }
    VisionController(Context c,ModuleConfig cfg,Listener l){this.cfg=cfg;context=c.getApplicationContext();manager=(CameraManager)c.getSystemService(Context.CAMERA_SERVICE);listener=l;thread.start();worker=new Handler(thread.getLooper());}
    void start(int mode,int engine,int degrees){
        displayDegrees=degrees;String key=mode+":"+engine;
        if(active&&key.equals(config))return;
        config=key;active=true;int e=++epoch;
        worker.post(()->{
            if(!valid(e))return;
            tracking=engine;trackerFailed=false;lastFrontFace=0;lastProcessed=0;lastPressure=0;lastNativeReport=0;nativeStats=null;activeStream="";streamStarted=0;
            detector.execute(()->{closeTracker();stats=new VisionBenchmark(SystemClock.elapsedRealtime(),Debug.getPss()/1024);lastPss=stats.basePss;lastMetrics=0;});
            ui.post(()->{if(valid(e)){listener.lost();listener.metrics("Iniciando "+FaceTracker.LABELS[engine]);}});
            open(e,mode,true);
        });
    }
    void orientation(int degrees){displayDegrees=degrees;}
    void stop(){active=false;config="";++epoch;worker.post(()->{closeAll();detector.execute(this::closeTracker);});}
    void destroy(){stop();worker.post(()->{detector.shutdown();thread.quitSafely();});}
    private void closeTracker(){if(tracker!=null){try{tracker.close();}catch(RuntimeException|LinkageError ignored){}tracker=null;}stats=null;rgbBuffer=null;}
    private void metrics(int e,String text){ui.post(()->{if(valid(e))listener.metrics(text);});}
    private boolean valid(int e){return active&&e==epoch;}
    private void status(int e,String s){ui.post(()->{if(valid(e))listener.status(s);});}
    private void attention(int e,float x,float y){long now=SystemClock.uptimeMillis();if(now-lastAttention<250)return;lastAttention=now;ui.post(()->{if(valid(e))listener.attention(x,y);});}
    private void closeAll(){for(Slot s:slots)s.close();slots.clear();}
    private void find()throws CameraAccessException{
        front=null;back=null;
        for(String id:manager.getCameraIdList()){
            Integer facing=manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if(facing!=null&&facing==CameraCharacteristics.LENS_FACING_FRONT&&front==null)front=id;
            if(facing!=null&&facing==CameraCharacteristics.LENS_FACING_BACK&&back==null)back=id;
        }
    }
    private boolean concurrent()throws CameraAccessException{
        if(Build.VERSION.SDK_INT<30||front==null||back==null)return false;
        for(Set<String> pair:manager.getConcurrentCameraIds())if(pair.contains(front)&&pair.contains(back))return true;
        return false;
    }
    private void open(int e,int mode,boolean detect){
        if(!valid(e))return;
        closeAll();wanted=mode;
        if(mode==3){status(e,"Câmeras desligadas");return;}
        try{
            if(detect){find();alternating=mode==2&&front!=null&&back!=null&&!concurrent();frontTurn=true;}
            if(mode==2&&!alternating&&front!=null&&back!=null){
                add(front,true);add(back,false);status(e,"Abrindo as duas câmeras...");
            }else{
                String id=mode==0?front:mode==1?back:((frontTurn&&front!=null)||back==null?front:back);
                if(id==null){status(e,"Câmera indisponível");return;}
                add(id,id.equals(front));status(e,alternating?"Ambas: alternando ("+(id.equals(front)?"frontal":"traseira")+")":(id.equals(front)?"Frontal":"Traseira")+" ativa");
            }
            for(Slot s:new ArrayList<>(slots))openDevice(s,e);
            if(alternating){worker.postDelayed(()->{if(valid(e)&&wanted==2&&alternating){frontTurn=!frontTurn;open(e,2,false);}},cfg.alternateMs);}
        }catch(Exception ex){fail(e,"Câmera: "+ex.getMessage());}
    }
    private void add(String id,boolean front)throws CameraAccessException{slots.add(new Slot(id,front,manager.getCameraCharacteristics(id)));}
    @SuppressLint("MissingPermission")
    private void openDevice(Slot slot,int e)throws CameraAccessException{
        manager.openCamera(slot.id,new CameraDevice.StateCallback(){
            public void onOpened(CameraDevice d){
                if(!valid(e)||!slots.contains(slot)){d.close();return;}
                slot.camera=d;
                for(Slot s:slots)if(s.camera==null)return;
                for(Slot s:new ArrayList<>(slots))if(s.session==null)configure(s,e);
            }
            public void onDisconnected(CameraDevice d){d.close();if(valid(e)&&slots.contains(slot))fail(e,"Câmera desconectada");}
            public void onError(CameraDevice d,int error){d.close();if(valid(e)&&slots.contains(slot))fail(e,"Erro de câmera "+error);}
        },worker);
    }
    private void fail(int e,String message){
        if(!valid(e))return;
        closeAll();
        if(wanted==2&&!alternating&&front!=null&&back!=null){alternating=true;frontTurn=true;status(e,message+"; alternando câmeras");worker.postDelayed(()->open(e,2,false),500);}
        else status(e,message);
    }
    private Size size(Slot s){
        StreamConfigurationMap map=s.chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        Size[] sizes=map==null?null:map.getOutputSizes(ImageFormat.YUV_420_888);
        if(sizes==null||sizes.length==0)throw new IllegalStateException("Sem formato YUV");
        Size best=sizes[0];long score=Long.MAX_VALUE;
        for(Size n:sizes){long v=VisionPerformance.sizeScore(n.getWidth(),n.getHeight(),cfg.performance.cameraWidth);if(v<score){score=v;best=n;}}
        return best;
    }
    private void configure(Slot s,int e){
        try{
            Size n=size(s);s.reader=ImageReader.newInstance(n.getWidth(),n.getHeight(),ImageFormat.YUV_420_888,3);
            s.reader.setOnImageAvailableListener(reader->frame(s,reader,e),worker);
            s.camera.createCaptureSession(Collections.singletonList(s.reader.getSurface()),new CameraCaptureSession.StateCallback(){
                public void onConfigured(CameraCaptureSession session){
                    if(!valid(e)||!slots.contains(s)){session.close();return;}s.session=session;
                    try{
                        CaptureRequest.Builder b=s.camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);b.addTarget(s.reader.getSurface());
                        int[] modes=s.chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES);
                        if(tracking==FaceTracker.NATIVE&&modes!=null)for(int m:modes)if(m==CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE){b.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE,m);break;}
                        android.util.Range<Integer>[] fps=s.chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
                        if(fps!=null){android.util.Range<Integer> best=null;long score=Long.MAX_VALUE;
                            for(android.util.Range<Integer> r:fps){long value=Math.abs(r.getUpper()-cfg.performance.captureFps)*100L+(r.getUpper()>cfg.performance.captureFps?10000:0)+r.getUpper()-r.getLower();if(value<score){score=value;best=r;}}
                            if(best!=null)b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,best);}
                        session.setRepeatingRequest(b.build(),new CameraCaptureSession.CaptureCallback(){
                            @Override public void onCaptureCompleted(CameraCaptureSession se,CaptureRequest r,TotalCaptureResult result){
                                if(!valid(e)||!slots.contains(s)||tracking!=FaceTracker.NATIVE)return;
                                long now=SystemClock.uptimeMillis();if(paused(e,now)||now-s.lastNative<interval(s,now))return;s.lastNative=now;
                                Face[] faces=result.get(CaptureResult.STATISTICS_FACES);Rect area=s.chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
                                if(faces!=null&&faces.length>0&&area!=null){
                                    Rect rect=faces[0].getBounds();s.lastFace=now;point(s,e,2f*(rect.exactCenterX()-area.left)/area.width()-1,2f*(rect.exactCenterY()-area.top)/area.height()-1);
                                }
                                if(nativeStats==null)nativeStats=new VisionBenchmark(SystemClock.elapsedRealtime(),Debug.getPss()/1024);
                                boolean report=now-lastNativeReport>=cfg.performance.metricsMs;
                                nativeStats.record(SystemClock.elapsedRealtime(),0,report?Debug.getPss()/1024:nativeStats.peak,faces!=null&&faces.length>0);
                                if(report){lastNativeReport=now;metrics(e,"Nativo (amostras de metadados) · "+loadLabel()+" | "+n.getWidth()+"×"+n.getHeight()+"\n"+nativeStats.summaryNative());}
                            }
                        },worker);
                        if(slots.size()==2&&slots.stream().allMatch(v->v.session!=null))status(e,"Frontal e traseira simultâneas");
                    }catch(Exception ex){fail(e,"Captura: "+ex.getMessage());}
                }
                public void onConfigureFailed(CameraCaptureSession session){session.close();if(valid(e)&&slots.contains(s))fail(e,"Configuração de câmera incompatível");}
            },worker);
        }catch(Exception ex){fail(e,"Configuração: "+ex.getMessage());}
    }
    private void point(Slot s,int e,float x,float y){
        Integer orientation=s.chars.get(CameraCharacteristics.SENSOR_ORIENTATION);
        if(orientation!=null){float t=x;switch(FaceGeometry.rotation(orientation,displayDegrees,s.front)){case 90:x=-y;y=t;break;case 180:x=-x;y=-y;break;case 270:x=y;y=-t;break;}}
        if(s.front)x=-x;
        attention(e,x,y);
    }
    private void frame(Slot s,ImageReader reader,int e){
        if(tracking!=FaceTracker.NATIVE){faceFrame(s,reader,e);return;}
        try(Image img=reader.acquireLatestImage()){
            if(img==null||!valid(e)||!slots.contains(s))return;
            long now=SystemClock.uptimeMillis();if(paused(e,now)||now-s.lastFrame<Math.max(300,interval(s,now)))return;s.lastFrame=now;
            Image.Plane plane=img.getPlanes()[0];ByteBuffer buf=plane.getBuffer();int row=plane.getRowStride(),pixel=plane.getPixelStride();
            int changed=0,sx=0,sy=0;
            for(int y=0;y<12;y++)for(int x=0;x<16;x++){
                int at=y*16+x,index=(y*img.getHeight()/12)*row+(x*img.getWidth()/16)*pixel;
                if(index>=buf.limit())continue;
                int v=buf.get(index)&255;
                if(s.previousValid&&Math.abs(v-s.previous[at])>25){changed++;sx+=x;sy+=y;}s.previous[at]=v;
            }
            s.previousValid=true;
            if(now-s.lastFace>cfg.faceHoldMs&&changed>=4&&changed<150)point(s,e,(sx/(float)changed-7.5f)/7.5f,(sy/(float)changed-5.5f)/5.5f);
        }catch(RuntimeException ignored){}
    }
    private void faceFrame(Slot s,ImageReader reader,int e){
        Image image=null;boolean claimed=false,leased=false,submitted=false;
        try{
            image=reader.acquireLatestImage();
            if(image==null||!valid(e)||!slots.contains(s)||trackerFailed)return;
            long now=SystemClock.uptimeMillis();
            if(paused(e,now)||now-lastProcessed<interval(s,now))return;
            // Front face wins; avoid moving the same temporal tracker between camera streams.
            if(!s.front&&lastFrontFace>0&&now-lastFrontFace<Math.max(cfg.faceHoldMs,cfg.performance.busyMs*2L))return;
            if(slots.size()>1&&!activeStream.isEmpty()&&!activeStream.equals(s.id)&&now-streamStarted<2000)return;
            if(!processing.compareAndSet(false,true))return;
            claimed=true;if(!s.lease(reader))return;leased=true;lastProcessed=now;
            if(!activeStream.equals(s.id)){activeStream=s.id;streamStarted=now;}
            Integer sensor=s.chars.get(CameraCharacteristics.SENSOR_ORIENTATION);
            final int rotation=FaceGeometry.rotation(sensor==null?0:sensor,displayDegrees,s.front);
            final Image frame=image;final int mode=tracking;final boolean frontal=s.front,detailed=diagnostic;
            final long capture=SystemClock.elapsedRealtime();final String dimensions=frame.getWidth()+"×"+frame.getHeight();
            final String stream=s.id+":"+rotation;
            detector.execute(()->{
                Bitmap bitmap=null;
                try{
                    if(!valid(e)||critical)return;
                    if(tracker==null)tracker=new FaceTracker(context);
                    FaceTracker.Target target;
                    if(mode==FaceTracker.MLKIT)target=tracker.detectYuv(frame,rotation,detailed);
                    else{bitmap=upright(frame,rotation);target=tracker.detectVideo(bitmap,capture,stream,detailed);}
                    long done=SystemClock.elapsedRealtime(),latency=done-capture;
                    if(!valid(e)||critical)return;
                    if(stats==null)stats=new VisionBenchmark(capture,Debug.getPss()/1024);
                    if(done-lastMetrics>=cfg.performance.metricsMs||stats.frames==0)lastPss=Debug.getPss()/1024;
                    stats.record(done,latency,lastPss,target!=null);
                    if(done-lastMetrics>=cfg.performance.metricsMs||stats.frames==1){
                        lastMetrics=done;metrics(e,FaceTracker.LABELS[mode]+" | "+dimensions+" · "+loadLabel()+"\n"+stats.summary());
                    }
                    worker.post(()->{
                        if(!valid(e)||!slots.contains(s)||critical)return;
                        long t=SystemClock.uptimeMillis();
                        if(target!=null){
                            s.lastFace=t;if(frontal)lastFrontFace=t;
                            if(frontal||t-lastFrontFace>cfg.faceHoldMs){
                                float x=FaceGeometry.x(target.x,frontal),y=FaceGeometry.y(target.y);
                                float[] points=diagnostic&&target.points.length>0?FaceGeometry.debug(target.points,frontal):FaceTracker.EMPTY;
                                String label=(frontal?"Frontal: ":"Traseira: ")+target.kind+(points.length==0?"":" • "+points.length/2+" pontos");
                                ui.post(()->{if(valid(e))listener.face(x,y,points,label);});
                            }
                        }else if(slots.stream().noneMatch(slot->slot.lastFace>0&&t-slot.lastFace<Math.max(cfg.faceHoldMs,cfg.performance.busyMs*2L))){
                            ui.post(()->{if(valid(e))listener.lost();});
                        }
                    });
                }catch(Exception|LinkageError|OutOfMemoryError ex){
                    if(valid(e)){worker.post(()->{if(valid(e)){trackerFailed=true;metrics(e,FaceTracker.LABELS[mode]+" indisponível: "+ex.getClass().getSimpleName()+": "+ex.getMessage());}});}
                    closeTracker();
                }finally{
                    try{if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();}finally{try{s.release(frame);}finally{processing.set(false);}}
                }
            });
            submitted=true;
        }catch(RuntimeException|OutOfMemoryError ex){if(valid(e))metrics(e,"Falha ao preparar quadro: "+ex.getClass().getSimpleName());}
        finally{if(!submitted){try{if(image!=null){if(leased)s.release(image);else image.close();}}finally{if(claimed)processing.set(false);}}}
    }
    // Only MediaPipe needs RGB. Reuse pixel storage and rotate into the final buffer.
    // The bitmap itself is not reused after MPImage.close() (ownership belongs to the SDK).
    private Bitmap upright(Image image,int rotation){
        int w=image.getWidth(),h=image.getHeight();
        int step=Math.max(1,(Math.max(w,h)+cfg.performance.cameraWidth-1)/cfg.performance.cameraWidth);
        // Keep at least 480x360 when the source supports it.
        if(w/step<360||h/step<360||Math.max(w,h)/step<480)step=1;
        int ow=w/step,oh=h/step;
        Image.Plane[] planes=image.getPlanes();ByteBuffer y=planes[0].getBuffer(),u=planes[1].getBuffer(),v=planes[2].getBuffer();
        int ys=planes[0].getRowStride(),us=planes[1].getRowStride(),vs=planes[2].getRowStride();
        int yp=planes[0].getPixelStride(),up=planes[1].getPixelStride(),vp=planes[2].getPixelStride();
        if(rgbBuffer==null||rgbBuffer.length!=ow*oh)rgbBuffer=new int[ow*oh];
        for(int j=0;j<oh;j++)for(int i=0;i<ow;i++){
            int xx=i*step,yy=j*step;
            int a=(y.get(yy*ys+xx*yp)&255)-16,b=(u.get((yy/2)*us+(xx/2)*up)&255)-128,c=(v.get((yy/2)*vs+(xx/2)*vp)&255)-128;
            a=Math.max(0,a);int r=clamp8((298*a+409*c+128)>>8),g=clamp8((298*a-100*b-208*c+128)>>8),bl=clamp8((298*a+516*b+128)>>8);
            rgbBuffer[VisionPerformance.rotatedIndex(i,j,ow,oh,rotation)]=0xff000000|(r<<16)|(g<<8)|bl;
        }
        boolean swap=rotation==90||rotation==270;
        return Bitmap.createBitmap(rgbBuffer,swap?oh:ow,swap?ow:oh,Bitmap.Config.ARGB_8888);
    }
    private static int clamp8(int x){return Math.max(0,Math.min(255,x));}
}
