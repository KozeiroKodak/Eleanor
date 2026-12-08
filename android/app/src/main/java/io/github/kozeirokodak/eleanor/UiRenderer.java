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
    private void renderGroups(UiSpec spec){
        parent.removeAllViews();
        for(UiSpec.Group group:spec.groups){
            LinearLayout panel=new LinearLayout(parent.getContext());panel.setOrientation(LinearLayout.VERTICAL);
            Button card=new Button(parent.getContext());card.setAllCaps(false);card.setText(group.title+"  ›\\n"+group.description);card.setTextSize(16);card.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);card.setPadding(20,12,20,12);card.setMinHeight(Math.round(72*parent.getResources().getDisplayMetrics().density));
            parent.addView(card,new LinearLayout.LayoutParams(-1,-2));parent.addView(panel,new LinearLayout.LayoutParams(-1,-2));
            for(String id:group.ids){View v=views.get(id);panel.addView(v);}
            panel.setVisibility(View.GONE);card.setOnClickListener(v->panel.setVisibility(panel.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
            UiTheme.applyTree(card,spec.theme);
        }
    }
}
