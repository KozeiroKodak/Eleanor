package io.github.kozeirokodak.eleanor;
import org.json.*;
import java.util.Locale;
final class VoiceTranscript {
    final String text;
    final double confidence,minimum;
    final int words;
    VoiceTranscript(String text,double confidence,double minimum,int words){this.text=text;this.confidence=confidence;this.minimum=minimum;this.words=words;}
    static VoiceTranscript parse(String json)throws JSONException{
        JSONObject o=new JSONObject(json);
        String text=o.optString("text","").trim();
        JSONArray a=o.optJSONArray("result");
        double total=0,min=1;int count=0;
        if(a!=null)for(int i=0;i<a.length();i++){
            JSONObject word=a.optJSONObject(i);
            if(word==null)continue;
            double conf=word.optDouble("conf",Double.NaN);
            if(!Double.isFinite(conf)||conf<0||conf>1)continue;
            total+=conf;min=Math.min(min,conf);count++;
        }
        return new VoiceTranscript(text,count==0?Double.NaN:total/count,count==0?Double.NaN:min,count);
    }
    boolean uncertain(float threshold){return words==0||confidence<threshold||minimum<.45||text.contains("[unk]");}
    String label(){
        return words==0?"Confiança indisponível":String.format(Locale.US,"Confiança estimada %.0f%% | menor %.0f%%",confidence*100,minimum*100);
    }
    static final class AudioStats{
        long samples,clipped;double squares;
        void add(short[] a,int n){for(int i=0;i<n;i++){int v=a[i];squares+=(double)v*v;if(Math.abs(v)>=32760)clipped++;}samples+=n;}
        String label(){
            double db=samples==0?-120:20*Math.log10(Math.max(1e-6,Math.sqrt(squares/samples)/32768.0));
            return String.format(Locale.US,"RMS %.0f dBFS | saturação %.2f%%",db,samples==0?0:100.0*clipped/samples);
        }
    }
}
