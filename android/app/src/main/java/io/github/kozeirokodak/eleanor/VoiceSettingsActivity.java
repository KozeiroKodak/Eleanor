package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.widget.*;
import java.util.*;

/** Explicit installed-voice selection; Android exposes no reliable gender field. */
public final class VoiceSettingsActivity extends Activity{
    static final String PREFS="voice_preferences",KEY="tts_voice";
    private TextToSpeech tts;private TextView status;private ListView list;
    private final List<Voice> voices=new ArrayList<>();
    @Override public void onCreate(Bundle state){
        super.onCreate(state);LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);int pad=Math.round(16*getResources().getDisplayMetrics().density);page.setPadding(pad,pad,pad,pad);
        TextView title=new TextView(this);title.setText("Voz da Eleonor");title.setTextSize(23);page.addView(title);
        TextView help=new TextView(this);help.setText("Escolha e ouça uma voz offline instalada. O Android não informa o gênero de forma padronizada; a escolha manual é a única forma confiável de manter a voz feminina desejada.");page.addView(help);
        status=new TextView(this);status.setText("Carregando vozes instaladas...");page.addView(status);
        list=new ListView(this);page.addView(list,new LinearLayout.LayoutParams(-1,0,1f));
        Button automatic=new Button(this);automatic.setText("Usar melhor voz automaticamente");automatic.setOnClickListener(v->{getSharedPreferences(PREFS,0).edit().remove(KEY).apply();status.setText("Seleção automática restaurada.");});page.addView(automatic);
        Button system=new Button(this);system.setText("Abrir configurações de síntese");system.setOnClickListener(v->{try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}catch(Exception e){startActivity(new Intent(Settings.ACTION_SETTINGS));}});page.addView(system);
        Button back=new Button(this);back.setText("Voltar");back.setOnClickListener(v->finish());page.addView(back);UiTheme.applyTree(page,UiSpec.load(this).theme);setContentView(page);
        tts=new TextToSpeech(this,result->{if(result==TextToSpeech.SUCCESS)runOnUiThread(this::load);else runOnUiThread(()->status.setText("Serviço de síntese indisponível."));});
    }
    private void load(){
        voices.clear();try{Set<Voice> available=tts.getVoices();if(available!=null)for(Voice v:available)if(!v.isNetworkConnectionRequired()&&(v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))voices.add(v);}catch(RuntimeException ignored){}
        voices.sort(Comparator.comparing((Voice v)->v.getLocale().toLanguageTag()).thenComparing(Voice::getName));String[] labels=new String[voices.size()];String selected=getSharedPreferences(PREFS,0).getString(KEY,"");int checked=-1;
        for(int i=0;i<voices.size();i++){Voice v=voices.get(i);labels[i]=v.getLocale().toLanguageTag()+" · "+v.getName()+" · qualidade "+v.getQuality();if(v.getName().equals(selected))checked=i;}
        list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_single_choice,labels));list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);if(checked>=0)list.setItemChecked(checked,true);
        list.setOnItemClickListener((p,v,pos,id)->{Voice choice=voices.get(pos);if(tts.setVoice(choice)==TextToSpeech.SUCCESS){getSharedPreferences(PREFS,0).edit().putString(KEY,choice.getName()).apply();status.setText("Selecionada: "+choice.getName());tts.speak(sample(choice.getLocale().getLanguage()),TextToSpeech.QUEUE_FLUSH,null,"eleanor-voice-preview");}});
        status.setText(voices.isEmpty()?"Nenhuma voz offline instalada. Abra as configurações de síntese.":checked>=0?"Voz selecionada: "+selected:"Toque em uma voz para selecionar e ouvir.");
    }
    private static String sample(String language){if("en".equals(language))return "Hello, I am Eleanor.";if("es".equals(language))return "Hola, soy Eleonor.";return "Olá, eu sou a Eleonor.";}
    @Override protected void onDestroy(){if(tts!=null){tts.stop();tts.shutdown();tts=null;}super.onDestroy();}
}
