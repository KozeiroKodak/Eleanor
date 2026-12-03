package io.github.kozeirokodak.eleanor;

import java.text.Normalizer;
import java.util.Locale;

/** Text-only ASR evaluation. No audio or speaker identity is retained. */
final class SpeechMetrics {
    static final class Result {
        final int wordErrors,referenceWords,characterErrors,referenceCharacters;
        final double wer,cer;
        Result(int wordErrors,int referenceWords,int characterErrors,int referenceCharacters){
            this.wordErrors=wordErrors;this.referenceWords=referenceWords;
            this.characterErrors=characterErrors;this.referenceCharacters=referenceCharacters;
            wer=referenceWords==0?Double.NaN:(double)wordErrors/referenceWords;
            cer=referenceCharacters==0?Double.NaN:(double)characterErrors/referenceCharacters;
        }
        String label(){return String.format(Locale.US,"WER %.1f%% (%d/%d) | CER %.1f%% (%d/%d)",100*wer,wordErrors,referenceWords,100*cer,characterErrors,referenceCharacters);}
    }

    private SpeechMetrics(){}

    static String normalize(String value){
        String n=Normalizer.normalize(value==null?"":value,Normalizer.Form.NFD)
            .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT)
            .replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
        return n.replaceAll("\\s+"," ");
    }

    static Result compare(String reference,String hypothesis){
        return compareNormalized(normalize(reference),normalize(hypothesis));
    }

    // Accent-sensitive variant; legacy metrics stay comparable.
    static String normalizeStrict(String value){
        return Normalizer.normalize(value==null?"":value,Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
            .replaceAll("[^\\p{L}\\p{M}\\p{N}]+"," ").trim().replaceAll("\\s+"," ");
    }
    static Result compareStrict(String reference,String hypothesis){return compareNormalized(normalizeStrict(reference),normalizeStrict(hypothesis));}
    private static Result compareNormalized(String a,String b){
        String[] wordsA=a.isEmpty()?new String[0]:a.split(" ");
        String[] wordsB=b.isEmpty()?new String[0]:b.split(" ");
        int[] charsA=a.replace(" ","").codePoints().toArray();
        int[] charsB=b.replace(" ","").codePoints().toArray();
        return new Result(distance(wordsA,wordsB),wordsA.length,distance(charsA,charsB),charsA.length);
    }

    private static int distance(String[] a,String[] b){
        int[] prior=new int[b.length+1],next=new int[b.length+1];
        for(int j=0;j<=b.length;j++)prior[j]=j;
        for(int i=1;i<=a.length;i++){
            next[0]=i;
            for(int j=1;j<=b.length;j++)next[j]=Math.min(Math.min(prior[j]+1,next[j-1]+1),prior[j-1]+(a[i-1].equals(b[j-1])?0:1));
            int[] swap=prior;prior=next;next=swap;
        }
        return prior[b.length];
    }

    private static int distance(int[] a,int[] b){
        int[] prior=new int[b.length+1],next=new int[b.length+1];
        for(int j=0;j<=b.length;j++)prior[j]=j;
        for(int i=1;i<=a.length;i++){
            next[0]=i;
            for(int j=1;j<=b.length;j++)next[j]=Math.min(Math.min(prior[j]+1,next[j-1]+1),prior[j-1]+(a[i-1]==b[j-1]?0:1));
            int[] swap=prior;prior=next;next=swap;
        }
        return prior[b.length];
    }
}
