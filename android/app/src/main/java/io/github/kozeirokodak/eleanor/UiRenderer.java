package io.github.kozeirokodak.eleanor;
import android.view.View;
import android.widget.*;
import java.util.*;
final class UiRenderer {
    private final LinearLayout parent;
    private final String screen;
    private final Map<String,View> views=new LinkedHashMap<>();
    private final Map<String,CharSequence> original=new HashMap<>();
    private final int index;
    UiRenderer(LinearLayout parent,String screen){
        this.parent=parent;this.screen=screen;
        index=Arrays.asList(UiSpec.SCREENS).indexOf(screen);
        String[] ids=UiSpec.IDS[index];
        if(parent.getChildCount()!=ids.length){android.util.Log.e("EleanorOTA","UI registry mismatch: "+screen);return;}
        for(int i=0;i<ids.length;i++){
            View v=parent.getChildAt(i);views.put(ids[i],v);
            if(v instanceof TextView)original.put(ids[i],((TextView)v).getText());
        }
    }
    void apply(UiSpec spec){
        if(views.isEmpty())return;
        if("settings".equals(screen)){
        parent.removeAllViews();
        for(View v:views.values()){if(v.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)v.getParent()).removeView(v);parent.addView(v);}
        }
        List<String> order=spec.order.get(screen);
        for(int i=0;i<order.size();i++){
            View v=views.get(order.get(i));
            if(parent.getChildAt(i)!=v){android.view.ViewGroup.LayoutParams params=v.getLayoutParams();parent.removeView(v);parent.addView(v,i,params);}
        }
        for(String id:UiSpec.OPTIONAL[index])views.get(id).setVisibility(spec.hidden.get(screen).contains(id)?View.GONE:View.VISIBLE);
        for(String id:UiSpec.LABELS){
            View v=views.get(id);
            if(v instanceof TextView&&original.containsKey(id))((TextView)v).setText(spec.labels.containsKey(id)?spec.labels.get(id):original.get(id));
        }
        spec.theme.apply(parent,views);
        if(!"robot".equals(screen)){
            int pad=Math.round(spec.padding*parent.getResources().getDisplayMetrics().density);
            parent.setPadding(pad,"settings".equals(screen)?0:pad,pad,pad);
            for(String id:views.keySet())if(id.endsWith("_title")&&views.get(id) instanceof TextView)((TextView)views.get(id)).setTextSize(spec.sectionSp);
        }
        if("settings".equals(screen)&&!spec.groups.isEmpty())renderGroups(spec);
    }
    private int dp(int n){return Math.round(n*parent.getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(parent.getContext());t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);return t;
    }
    private android.graphics.drawable.GradientDrawable background(UiTheme t){
        android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable();g.setColor(t.surface);g.setCornerRadius(dp(t.radiusDp));return g;
    }
    private String installedVersion(){
        android.content.Context context=parent.getContext();
        try{
            android.content.pm.PackageInfo info=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            return info.versionName+" · Core "+info.getLongVersionCode();
        }catch(android.content.pm.PackageManager.NameNotFoundException e){return "Versão indisponível";}
    }
    private Button channel;
    private TextView otaSubtitle,otaStatus;
    private String otaDescription;
    void updateOta(String message,boolean downloading,String selected){
        if(otaStatus==null)return;
        otaSubtitle.setText(downloading?message:otaDescription);
        otaStatus.setText(message);
        otaStatus.setVisibility(downloading?View.GONE:View.VISIBLE);
        channel.setText("Canal de atualização: "+selected);
        channel.setEnabled(!downloading);
    }
    private void addOtaControls(LinearLayout panel,UiTheme t){
        channel=new Button(parent.getContext());channel.setMinHeight(dp(t.buttonHeightDp));channel.setTextColor(t.buttonText);channel.setBackground(background(t));channel.setOnClickListener(v->{
            android.content.Context c=parent.getContext();
            if(c instanceof MainActivity)((MainActivity)c).selectOtaChannel();
        });
        LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(-1,-2);clp.bottomMargin=dp(t.gapDp);
        LinearLayout identity=new LinearLayout(parent.getContext());identity.setOrientation(LinearLayout.VERTICAL);identity.setPadding(dp(16),dp(16),dp(16),dp(16));identity.setBackground(background(t));
        identity.addView(text("Eleonor",22,t.text,true));
        identity.addView(text(installedVersion(),14,t.muted,false));
        LinearLayout.LayoutParams ilp=new LinearLayout.LayoutParams(-1,-2);ilp.bottomMargin=dp(t.gapDp);panel.addView(identity,ilp);
        panel.addView(channel,clp);
        otaStatus=text("",14,t.text,false);
        otaStatus.setPadding(0,0,0,dp(t.gapDp));
        panel.addView(otaStatus);
    }
    private void renderGroups(UiSpec spec){
        parent.removeAllViews();
        UiTheme t=spec.theme;
        TextView title=text("Configurações",22,t.text,true);title.setPadding(0,dp(8),0,dp(12));parent.addView(title);
        Button back=new Button(parent.getContext());back.setText("VOLTAR AO LABORATÓRIO");back.setTextColor(t.buttonText);back.setBackground(background(t));back.setOnClickListener(v->{
            android.content.Context c=parent.getContext();
            if(c instanceof MainActivity)((MainActivity)c).showHome();
        });
        LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(-1,dp(t.buttonHeightDp));blp.bottomMargin=dp(t.gapDp);parent.addView(back,blp);
        String[] defaultIcons={"\u25c9","\u25ce","\u25a4","\u224b","\u2316","\u25a6","\u2193","\u25c7"};
        String currentSection="";
        int index=0;
        for(UiSpec.Group group:spec.groups){
            if(group.section!=null&&!group.section.isEmpty()&&!group.section.equals(currentSection)){
                TextView section=text(group.section,12,t.muted,false);section.setPadding(0,dp(20),0,dp(8));parent.addView(section);
                currentSection=group.section;
            }
            LinearLayout panel=new LinearLayout(parent.getContext());panel.setOrientation(LinearLayout.VERTICAL);
            LinearLayout card=new LinearLayout(parent.getContext());card.setGravity(android.view.Gravity.CENTER_VERTICAL);card.setPadding(dp(16),dp(12),dp(16),dp(12));card.setMinimumHeight(dp(72));card.setBackground(background(t));card.setFocusable(true);
            String iconStr=(group.icon!=null&&!group.icon.isEmpty())?group.icon:defaultIcons[index%defaultIcons.length];
            TextView icon=text(iconStr,24,t.text,false);card.addView(icon,new LinearLayout.LayoutParams(dp(36),-2));
            LinearLayout labels=new LinearLayout(parent.getContext());labels.setOrientation(LinearLayout.VERTICAL);labels.addView(text(group.title,16,t.text,true));TextView subtitle=text(group.description,13,t.muted,false);
            labels.addView(subtitle);
            if(group.ids.contains("ota_check")){
                otaDescription=group.description;
                otaSubtitle=subtitle;
                addOtaControls(panel,t);
            }
            card.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            TextView arrow=text("\u203a",24,t.muted,false);card.addView(arrow);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(t.gapDp);parent.addView(card,lp);parent.addView(panel,new LinearLayout.LayoutParams(-1,-2));
            for(String id:group.ids){if("ota_title".equals(id)&&group.ids.contains("ota_check"))continue;View v=views.get(id);if(v!=null)panel.addView(v);}
            panel.setVisibility(View.GONE);card.setOnClickListener(v->{boolean open=panel.getVisibility()!=View.VISIBLE;panel.setVisibility(open?View.VISIBLE:View.GONE);arrow.setText(open?"\u2304":"\u203a");});index++;
        }
    }
}
