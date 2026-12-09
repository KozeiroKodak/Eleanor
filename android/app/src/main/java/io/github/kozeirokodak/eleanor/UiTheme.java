package io.github.kozeirokodak.eleanor;
import android.graphics.drawable.GradientDrawable;import android.view.View;import android.widget.*;import org.json.*;
/** OTA-driven visual tokens. Existing views remain native; appearance can change without a new APK. */
final class UiTheme{
 final int background,surface,text,muted,accent,buttonText,radiusDp,buttonHeightDp,gapDp;
 UiTheme(JSONObject o)throws JSONException{
  background=color(o.optString("background","#303030"));surface=color(o.optString("surface","#666666"));text=color(o.optString("text","#F2F2F2"));muted=color(o.optString("muted","#BDBDBD"));accent=color(o.optString("accent","#80CBC4"));buttonText=color(o.optString("button_text","#FFFFFF"));
  radiusDp=range(o.optInt("radius_dp",2),0,40,"radius_dp");buttonHeightDp=range(o.optInt("button_height_dp",48),36,80,"button_height_dp");gapDp=range(o.optInt("gap_dp",8),0,32,"gap_dp");
 }
 static UiTheme defaults(){try{return new UiTheme(new JSONObject());}catch(Exception e){throw new IllegalStateException(e);}}
 void apply(LinearLayout parent,java.util.Map<String,View> views){
  parent.setBackgroundColor(background);float d=parent.getResources().getDisplayMetrics().density;
  for(java.util.Map.Entry<String,View> e:views.entrySet()){View v=e.getValue();
   if(v instanceof TextView)((TextView)v).setTextColor(e.getKey().endsWith("_help")||e.getKey().contains("status")?muted:text);
   if(v instanceof Button){Button b=(Button)v;b.setTextColor(buttonText);GradientDrawable g=new GradientDrawable();g.setColor(surface);g.setCornerRadius(radiusDp*d);b.setBackground(g);android.view.ViewGroup.LayoutParams lp=b.getLayoutParams();if(lp!=null){lp.height=Math.round(buttonHeightDp*d);b.setLayoutParams(lp);}}
   android.view.ViewGroup.LayoutParams raw=v.getLayoutParams();if(raw instanceof LinearLayout.LayoutParams){LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)raw;lp.topMargin=Math.round(gapDp*d/2f);lp.bottomMargin=Math.round(gapDp*d/2f);v.setLayoutParams(lp);}
  }
 }
 static void applyTree(View root,UiTheme t){applyTree(root,t,true);}
 static void applyTree(View root,UiTheme t,boolean top){
  if(root==null)return;
  float d=root.getResources().getDisplayMetrics().density;
  if(top&&root instanceof android.view.ViewGroup)((android.view.ViewGroup)root).setBackgroundColor(t.background);
  if(root instanceof TextView&&!(root instanceof Button)){
   TextView tv=(TextView)root;
   if(tv.getTextSize()/d<16)tv.setTextColor(t.muted);else tv.setTextColor(t.text);
  }
  if(root instanceof Button){
   Button b=(Button)root;b.setTextColor(t.buttonText);b.setAllCaps(true);
   GradientDrawable g=new GradientDrawable();g.setColor(t.surface);g.setCornerRadius(t.radiusDp*d);b.setBackground(g);
   android.view.ViewGroup.LayoutParams lp=b.getLayoutParams();
   if(lp==null)lp=new LinearLayout.LayoutParams(-1,Math.round(t.buttonHeightDp*d));
   else lp.height=Math.round(t.buttonHeightDp*d);
   if(lp instanceof LinearLayout.LayoutParams){((LinearLayout.LayoutParams)lp).topMargin=Math.round(t.gapDp*d/2f);((LinearLayout.LayoutParams)lp).bottomMargin=Math.round(t.gapDp*d/2f);}
   b.setLayoutParams(lp);
  }
  if(root instanceof android.view.ViewGroup){
   android.view.ViewGroup g=(android.view.ViewGroup)root;
   for(int i=0;i<g.getChildCount();i++)applyTree(g.getChildAt(i),t,false);
  }
 }
 private static int color(String s)throws JSONException{
  if(s==null||!s.matches("#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})"))throw new JSONException("Cor UI inválida");
  long v=Long.parseLong(s.substring(1),16);
  if(s.length()==7)v|=0xff000000L;
  return (int)v;
 }
 private static int range(int n,int a,int b,String k)throws JSONException{if(n<a||n>b)throw new JSONException("Limite UI: "+k);return n;}
}
