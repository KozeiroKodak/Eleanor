package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.content.Intent;
import android.provider.AlarmClock;
import java.util.Locale;
import java.util.regex.*;

/** Deterministic local Android actions. These run before any LLM/remote route. */
final class AndroidActionRouter {
 static final class Result {final boolean matched,executed;final String message;Result(boolean m,boolean e,String s){matched=m;executed=e;message=s;}}
 private static final Pattern ALARM=Pattern.compile("(?iu)\\b(?:despertador|alarme)\\b.*?\\b(?:às?|para|pras?|as)?\\s*(\\d{1,2})(?:[:h](\\d{2}))?\\b");
 static Result tryRun(Activity a,String text){
  String q=text==null?"":text.trim();
  if(!q.toLowerCase(Locale.ROOT).matches("(?s).*(crie|criar|coloque|colocar|configure|configurar|defina|definir|ponha|pôr|põe|alarme|despertador).*"))return new Result(false,false,"");
  Matcher m=ALARM.matcher(q);if(!m.find())return new Result(false,false,"");
  int h=Integer.parseInt(m.group(1)),min=m.group(2)==null?0:Integer.parseInt(m.group(2));
  if(h>23||min>59)return new Result(true,false,"Horário inválido. Use um horário entre 00:00 e 23:59.");
  Intent i=new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR,h).putExtra(AlarmClock.EXTRA_MINUTES,min).putExtra(AlarmClock.EXTRA_MESSAGE,"Eleonor").putExtra(AlarmClock.EXTRA_SKIP_UI,true);
  if(i.resolveActivity(a.getPackageManager())==null){i.putExtra(AlarmClock.EXTRA_SKIP_UI,false);if(i.resolveActivity(a.getPackageManager())==null)return new Result(true,false,"Não encontrei um aplicativo de relógio compatível para criar o alarme.");}
  try{a.startActivity(i);return new Result(true,true,String.format(Locale.getDefault(),"Despertador solicitado para %02d:%02d.",h,min));}
  catch(Exception e){return new Result(true,false,"Não consegui abrir o relógio para criar o despertador.");}
 }
 private AndroidActionRouter(){}
}
