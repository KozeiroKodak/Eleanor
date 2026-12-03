package io.github.kozeirokodak.eleanor;
import org.json.*;
import java.util.Locale;
final class VoiceTranscript {
    final String text;
    final String language;
    final double confidence,minimum;
    final int words;final boolean tokenScores,systemScore;
    VoiceTranscript(String text,double confidence,double minimum,int words){this(text,confidence,minimum,words,false);}
    private VoiceTranscript(String text,double confidence,double minimum,int words,boolean tokenScores){this(text,confidence,minimum,words,tokenScores,false);}
    private VoiceTranscript(String text,double confidence,double minimum,int words,boolean tokenScores,boolean systemScore){this(text,confidence,minimum,words,tokenScores,systemScore,"");}
    private VoiceTranscript(String text,double confidence,double minimum,int words,boolean tokenScores,boolean systemScore,String language){this.text=text;this.confidence=confidence;this.minimum=minimum;this.words=words;this.tokenScores=tokenScores;this.systemScore=systemScore;this.language=LanguagePolicy.tag(language);}
    VoiceTranscript withLanguage(String language){return new VoiceTranscript(text,confidence,minimum,words,tokenScores,systemScore,language);}
    static VoiceTranscript system(String text,float score){
        double valid=Float.isFinite(score)&&score>=0&&score<=1?score:Double.NaN;
        return new VoiceTranscript(text.trim(),valid,Double.NaN,0,false,true);
    }
    static VoiceTranscript whisper(String raw){
        int i=raw.indexOf("\n\n");if(i<0)return new VoiceTranscript(raw.trim(),Double.NaN,Double.NaN,0);
        String text=raw.substring(i+2).trim();try{String[] h=raw.substring(0,i).split(" ");int n=Integer.parseInt(h[0]);double a=Double.parseDouble(h[1]),b=Double.parseDouble(h[2]);
            if(n>0&&n<=8192&&Double.isFinite(a)&&Double.isFinite(b)&&a>=0&&a<=1&&b>=0&&b<=a)return new VoiceTranscript(text,a,b,n,true).withLanguage(h.length>3?h[3]:"");
        }catch(RuntimeException ignored){}return new VoiceTranscript(text,Double.NaN,Double.NaN,0);
    }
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
    // Review is a global explicit opt-in. Confidence is diagnostic, not permission to override it.
    boolean requiresReview(boolean enabled){return enabled;}
    boolean uncertain(float threshold){return systemScore?(!Double.isFinite(confidence)||confidence<threshold||text.contains("[unk]")):words==0||confidence<threshold||minimum<.45||text.contains("[unk]");}
    String label(){
        if(systemScore)return Double.isFinite(confidence)?String.format(Locale.US,"Confiança da frase (serviço, não calibrada) %.0f%%",confidence*100):"Confiança indisponível";
        return words==0?"Confiança indisponível":String.format(Locale.US,tokenScores?"Confiança por token (não calibrada) %.0f%% | menor %.0f%%":"Confiança estimada %.0f%% | menor %.0f%%",confidence*100,minimum*100);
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
