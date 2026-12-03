package io.github.kozeirokodak.eleanor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PointF;
import android.graphics.Rect;
import android.media.Image;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.face.FaceLandmark;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker;
import java.util.List;

// Access exclusively from the dedicated face executor. No frames or facial vectors persisted.
final class FaceTracker implements AutoCloseable {
    static final int NATIVE=0, MLKIT=1, MEDIAPIPE=2;
    static final String[] LABELS={"Nativo (referência)","ML Kit (leve)","MediaPipe (malha facial)"};
    static final class Target {
        final float x,y; final float[] points; final String kind;
        Target(float x,float y,float[] points,String kind){this.x=x;this.y=y;this.points=points;this.kind=kind;}
    }
    private final Context context;
    static final float[] EMPTY=new float[0];
    private FaceDetector ml;
    private boolean mlDetailed;
    private String meshStream="";
    private long meshTimestamp=-1;
    private FaceLandmarker mesh;
    FaceTracker(Context c){context=c.getApplicationContext();}
    Target detectYuv(Image image,int rotation,boolean detailed)throws Exception{
            if(ml!=null&&mlDetailed!=detailed){ml.close();ml=null;}
            if(ml==null){mlDetailed=detailed;ml=FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(detailed?FaceDetectorOptions.LANDMARK_MODE_ALL:FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setMinFaceSize(.10f).build());}
            // ML Kit must finish before the camera Image is closed by its owner.
            int w=rotation==90||rotation==270?image.getHeight():image.getWidth(),h=rotation==90||rotation==270?image.getWidth():image.getHeight();
            List<Face> faces=Tasks.await(ml.process(InputImage.fromMediaImage(image,rotation)));
            Face best=null;long area=0;
            for(Face face:faces){Rect r=face.getBoundingBox();long n=(long)r.width()*r.height();if(n>area){area=n;best=face;}}
            if(best==null)return null;
            Rect r=best.getBoundingBox();float x=r.exactCenterX()/w,y=r.exactCenterY()/h;
            if(!detailed)return new Target(x,y,EMPTY,"Centro do rosto (leve)");
            FaceLandmark l=best.getLandmark(FaceLandmark.LEFT_EYE),right=best.getLandmark(FaceLandmark.RIGHT_EYE);
            boolean eyes=l!=null&&right!=null;
            if(eyes){x=(l.getPosition().x+right.getPosition().x)/(2*w);y=(l.getPosition().y+right.getPosition().y)/(2*h);}
            List<FaceLandmark> landmarks=best.getAllLandmarks();
            float[] pts=new float[landmarks.size()*2];int i=0;
            for(FaceLandmark p:landmarks){PointF q=p.getPosition();pts[i++]=q.x/w;pts[i++]=q.y/h;}
            return new Target(x,y,pts,eyes?"Olhos detectados":"Centro do rosto");
    }
    Target detectVideo(Bitmap b,long timestamp,String stream,boolean detailed)throws Exception{
            // Temporal tracking must never carry state across camera switches or orientation changes.
            if(mesh!=null&&!stream.equals(meshStream)){mesh.close();mesh=null;meshTimestamp=-1;}
            if(mesh==null){meshStream=stream;mesh=FaceLandmarker.createFromOptions(context,
                FaceLandmarker.FaceLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
                    .setRunningMode(RunningMode.VIDEO).setNumFaces(1)
                    .setMinFaceDetectionConfidence(.5f).setMinFacePresenceConfidence(.5f)
                    .setOutputFaceBlendshapes(false).setOutputFacialTransformationMatrixes(false).build());}
            meshTimestamp=Math.max(meshTimestamp+1,timestamp);
            MPImage image=new BitmapImageBuilder(b).build();
            try{
                List<List<NormalizedLandmark>> all=mesh.detectForVideo(image,meshTimestamp).faceLandmarks();
                if(all.isEmpty()||all.get(0).size()<468)return null;
                List<NormalizedLandmark> p=all.get(0);
                // Iris centers 468 and 473; eye-corner midpoint fallback for older meshes.
                int i=p.size()>=478?468:33,j=p.size()>=478?473:263;
                float x=(p.get(i).x()+p.get(j).x())*.5f,y=(p.get(i).y()+p.get(j).y())*.5f;
                if(!detailed)return new Target(x,y,EMPTY,p.size()>=478?"Íris detectadas":"Olhos detectados");
                float[] pts=new float[p.size()*2];int n=0;
                for(NormalizedLandmark point:p){pts[n++]=point.x();pts[n++]=point.y();}
                return new Target(x,y,pts,p.size()>=478?"Íris detectadas":"Olhos detectados");
            }finally{image.close();}
    }
    @Override public void close(){
        if(ml!=null){try{ml.close();}finally{ml=null;}}
        if(mesh!=null){try{mesh.close();}finally{mesh=null;}}
    }
}
