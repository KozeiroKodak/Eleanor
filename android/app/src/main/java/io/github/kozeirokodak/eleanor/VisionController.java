package io.github.kozeirokodak.eleanor;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.ImageFormat;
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
    interface Listener{void status(String text);void attention(float x,float y);}
    private final CameraManager manager;
    private final HandlerThread thread=new HandlerThread("eleanor-vision");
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
        CameraDevice camera; CameraCaptureSession session; ImageReader reader;
        int[] previous; long lastFrame;
        Slot(String id,boolean front,CameraCharacteristics c){this.id=id;this.front=front;chars=c;}
        void close(){if(session!=null)session.close();if(camera!=null)camera.close();if(reader!=null)reader.close();session=null;camera=null;reader=null;}
    }
    VisionController(Context c,Listener l){manager=(CameraManager)c.getSystemService(Context.CAMERA_SERVICE);listener=l;thread.start();worker=new Handler(thread.getLooper());}
    void start(int mode){active=true;int e=++epoch;worker.post(()->open(e,mode,true));}
    void stop(){active=false;++epoch;worker.post(this::closeAll);}
    void destroy(){stop();worker.post(thread::quitSafely);}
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
            if(alternating){worker.postDelayed(()->{if(valid(e)&&wanted==2&&alternating){frontTurn=!frontTurn;open(e,2,false);}},8000);}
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
        for(Size n:sizes){long a=(long)n.getWidth()*n.getHeight();long v=Math.abs(a-320L*240)+(a>640L*480?10000000:0);if(v<score){score=v;best=n;}}
        return best;
    }
    private void configure(Slot s,int e){
        try{
            Size n=size(s);s.reader=ImageReader.newInstance(n.getWidth(),n.getHeight(),ImageFormat.YUV_420_888,2);
            s.reader.setOnImageAvailableListener(reader->frame(s,reader,e),worker);
            s.camera.createCaptureSession(Collections.singletonList(s.reader.getSurface()),new CameraCaptureSession.StateCallback(){
                public void onConfigured(CameraCaptureSession session){
                    if(!valid(e)||!slots.contains(s)){session.close();return;}s.session=session;
                    try{
                        CaptureRequest.Builder b=s.camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);b.addTarget(s.reader.getSurface());
                        int[] modes=s.chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES);
                        if(modes!=null)for(int m:modes)if(m==CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE){b.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE,m);break;}
                        android.util.Range<Integer>[] fps=s.chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
                        if(fps!=null){android.util.Range<Integer> best=null;for(android.util.Range<Integer> r:fps)if(best==null||r.getUpper()<best.getUpper())best=r;if(best!=null)b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,best);}
                        session.setRepeatingRequest(b.build(),new CameraCaptureSession.CaptureCallback(){
                            @Override public void onCaptureCompleted(CameraCaptureSession se,CaptureRequest r,TotalCaptureResult result){
                                if(!valid(e)||!slots.contains(s))return;
                                Face[] faces=result.get(CaptureResult.STATISTICS_FACES);Rect area=s.chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
                                if(faces!=null&&faces.length>0&&area!=null){
                                    Rect rect=faces[0].getBounds();point(s,e,2f*(rect.exactCenterX()-area.left)/area.width()-1,2f*(rect.exactCenterY()-area.top)/area.height()-1);
                                }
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
        if(orientation!=null){float t=x;switch(orientation){case 90:x=-y;y=t;break;case 180:x=-x;y=-y;break;case 270:x=y;y=-t;break;}}
        if(s.front)x=-x;
        attention(e,x,y);
    }
    private void frame(Slot s,ImageReader reader,int e){
        try(Image img=reader.acquireLatestImage()){
            if(img==null||!valid(e)||!slots.contains(s))return;
            long now=SystemClock.uptimeMillis();if(now-s.lastFrame<300)return;s.lastFrame=now;
            Image.Plane plane=img.getPlanes()[0];ByteBuffer buf=plane.getBuffer();int row=plane.getRowStride(),pixel=plane.getPixelStride();
            int[] next=new int[16*12];int changed=0,sx=0,sy=0;
            for(int y=0;y<12;y++)for(int x=0;x<16;x++){
                int at=y*16+x,index=(y*img.getHeight()/12)*row+(x*img.getWidth()/16)*pixel;
                if(index>=buf.limit())continue;
                int v=buf.get(index)&255;next[at]=v;
                if(s.previous!=null&&Math.abs(v-s.previous[at])>25){changed++;sx+=x;sy+=y;}
            }
            s.previous=next;
            if(changed>=4&&changed<150)point(s,e,(sx/(float)changed-7.5f)/7.5f,(sy/(float)changed-5.5f)/5.5f);
        }catch(RuntimeException ignored){}
    }
}
