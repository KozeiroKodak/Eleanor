package io.github.kozeirokodak.eleanor;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.SystemClock;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.regex.Matcher;

/** Session-only conversation. Existing Activity owns inference, policy and cancellation. */
final class ChatHome extends LinearLayout {
    interface Host {
        void submit(String question);
        void cancel();
        void voice();
        void settings();
        void lab();
        void reset();
        float context();
        String contextLabel();
        String local();
        String[] localOptions();
        void selectLocal(int index);
        void online(boolean on);
        void ota();
    }
    private final Activity a;
    private final Host host;
    private final SharedPreferences prefs;
    private final ScrollView scroll;
    private final LinearLayout feed,composer;
    private final TextView title,model,notice;
    final EditText input;
    private final ChatGlyph send,ring,mic;
    private int bg,card,ink,dim,mint,radius;
    private boolean busy,stopping;
    private final ArrayList<Turn> turns=new ArrayList<>();
    private static final class Turn {
        String question,raw="";
        final long start=SystemClock.elapsedRealtime();
        long elapsed;
        boolean closed;
        final ArrayList<String> steps=new ArrayList<>();
        LinearLayout row,response;
    }
    private Turn current;
    private boolean systemFeed;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LayoutParams fill(){return new LayoutParams(-1,-2);}
    private LayoutParams flex(){return new LayoutParams(0,-2,1);}
    private LinearLayout box(boolean row){
        LinearLayout l=new LinearLayout(a);l.setOrientation(row?HORIZONTAL:VERTICAL);
        if(row)l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    private void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    private GradientDrawable shape(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    private TextView label(CharSequence s,int size,int color){
        TextView t=new TextView(a);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setLineSpacing(dp(2),1);return t;
    }
    private TextView action(String s,Runnable task){
        TextView t=label(s,15,ink);pad(t,12,6);t.setMinHeight(dp(48));t.setGravity(Gravity.CENTER_VERTICAL);
        t.setOnClickListener(v->task.run());return t;
    }
    private ChatGlyph icon(LinearLayout l,String name,String hint,int color,Runnable task){
        ChatGlyph g=new ChatGlyph(a,name,color,hint);
        if(task!=null)g.setOnClickListener(v->task.run());
        l.addView(g,dp(48),dp(48));return g;
    }
    private void palette(UiSpec spec){
        UiTheme t=spec.theme;
        bg=t.background==0xff101113||t.background==0xff303030?0xff111315:t.background;
        card=t.surface==0xff666666?0xff222528:t.surface;
        ink=t.text;dim=t.muted;mint=t.accent==0xffdddddd||t.accent==0xff80cbc4?0xff76e4c4:t.accent;
        radius=t.radiusDp<4?16:t.radiusDp;
    }
    ChatHome(Activity activity,Host h,UiSpec spec){
        super(activity);a=activity;host=h;prefs=OnlineResearch.prefs(a);palette(spec);
        setOrientation(VERTICAL);setBackgroundColor(bg);
        LinearLayout bar=box(true);pad(bar,4,6);addView(bar,fill());
        icon(bar,"menu","Histórico da sessão",ink,this::history);
        LinearLayout headings=box(false);bar.addView(headings,flex());
        TextView brand=label("Eleonor",20,ink);brand.setTypeface(Typeface.DEFAULT_BOLD);headings.addView(brand);
        title=label("Nova conversa",13,dim);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);headings.addView(title);
        ring=icon(bar,"ring","Contexto da sessão",mint,()->new AlertDialog.Builder(a)
            .setTitle("Contexto local").setMessage(host.contextLabel()).setPositiveButton("OK",null).show());
        icon(bar,"more","Opções",ink,this::options);
        View line=new View(a);line.setBackgroundColor(0xff34383a);addView(line,-1,dp(1));
        notice=action("",host::ota);notice.setTextColor(mint);notice.setVisibility(GONE);addView(notice);
        scroll=new ScrollView(a);addView(scroll,new LayoutParams(-1,0,1));
        feed=box(false);pad(feed,spec.padding,12);scroll.addView(feed);
        composer=box(false);pad(composer,7,6);
        LayoutParams cp=fill();cp.setMargins(dp(10),dp(4),dp(10),dp(10));addView(composer,cp);
        input=new EditText(a);input.setHint("Mensagem para Eleonor");input.setHintTextColor(dim);
        input.setTextColor(ink);input.setTextSize(16);input.setBackground(null);input.setMaxLines(4);
        input.setMinHeight(dp(46));pad(input,12,6);composer.addView(input,fill());
        LinearLayout tools=box(true);composer.addView(tools,fill());
        icon(tools,"plus","Mais ações",ink,this::options);
        model=action("",this::motors);model.setSingleLine();model.setEllipsize(TextUtils.TruncateAt.END);tools.addView(model,flex());
        mic=icon(tools,"mic","Ligar Eleonor em modo de voz",ink,host::voice);
        send=icon(tools,"send","Enviar",bg,()->{
            if(stopping){host.cancel();return;}
            String q=input.getText().toString().trim();
            if(busy||q.isEmpty())return;
            if(q.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>4096){input.setError("Limite de 4096 bytes");return;}
            input.setText("");host.submit(q);
        });
        empty();theme(spec);state(false,false,false);
    }
    void theme(UiSpec s){
        palette(s);setBackgroundColor(bg);pad(feed,s.padding,12);
        GradientDrawable g=shape(card,radius+6);g.setStroke(dp(1),0xff414548);composer.setBackground(g);
        send.setBackground(shape(mint,28));model.setTextColor(ink);input.setTextColor(ink);
        a.getWindow().setStatusBarColor(bg);a.getWindow().setNavigationBarColor(bg);
    }
    void ota(String text,boolean visible){notice.setText(text);notice.setVisibility(visible?VISIBLE:GONE);}
    private void empty(){
        feed.removeAllViews();systemFeed=false;title.setText("Nova conversa");
        LinearLayout welcome=box(false);welcome.setGravity(Gravity.CENTER_HORIZONTAL);pad(welcome,6,44);
        icon(welcome,"wave","Eleonor",mint,null);welcome.addView(label("Como posso ajudar?",23,ink));
        TextView intro=label("Escolha o motor abaixo ou use o microfone para conversar.",15,dim);
        intro.setGravity(Gravity.CENTER);pad(intro,10,12);welcome.addView(intro);feed.addView(welcome,fill());
    }
    private static String name(String id){
        switch(id){
            case "auto":return "Automático";
            case "oss-auto":return "GPT-OSS automático";
            case "oss-20b":return "GPT-OSS 20B";
            case "oss-120b":return "GPT-OSS 120B";
            case "groq":return "Groq";
            case "gemini":return "Gemini";
            case "openrouter":return "OpenRouter";
            case "perplexity":return "Perplexity · pode gerar custos";
            case "nim":return "NVIDIA NIM (sua chave)";
            default:return id;
        }
    }
    void state(boolean working,boolean canStop,boolean download){
        busy=working;stopping=canStop;
        send.icon=canStop?"stop":"send";send.invalidate();send.setEnabled(!working||canStop);
        send.setContentDescription(canStop?(download?"Pausar OTA":"Parar resposta"):"Enviar mensagem");
        send.setAlpha(send.isEnabled()?1f:0.45f);
        model.setText((OnlineEngine.enabled(prefs)?name(OnlineEngine.provider(prefs)):host.local())+"  ⌄");
        mic.setEnabled(!busy);model.setEnabled(!busy);contextRing();
    }
    private void contextRing(){ring.fraction=host.context();ring.setContentDescription(host.contextLabel());ring.invalidate();}
    private Dialog panel(String heading,boolean side,LinearLayout list){
        Dialog d=new Dialog(a);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout content=box(false);pad(content,14,16);content.setBackground(shape(card,side?0:22));
        LinearLayout bar=box(true);bar.addView(label(heading,21,ink),flex());bar.addView(action("Fechar",d::dismiss));content.addView(bar);
        ScrollView sc=new ScrollView(a);sc.addView(list);content.addView(sc,new LayoutParams(-1,0,1));d.setContentView(content);
        Window w=d.getWindow();w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setGravity(side?Gravity.START:Gravity.BOTTOM);
        w.setLayout(side?Math.min(dp(340),Math.round(getWidth()*.9f)):-1,side?-1:Math.max(dp(180),Math.round(getHeight()*.82f)));
        return d;
    }
    private void history(){
        LinearLayout l=box(false);Dialog d=panel("Histórico",true,l);
        l.addView(label("Somente nesta sessão · até 20 mensagens suas",13,dim));
        l.addView(action("＋  Nova conversa",()->{d.dismiss();reset();}));
        for(int i=turns.size()-1;i>=0;i--){
            Turn t=turns.get(i);TextView item=action(t.question,()->{d.dismiss();scroll.smoothScrollTo(0,t.row.getTop());});
            item.setMaxLines(2);item.setEllipsize(TextUtils.TruncateAt.END);l.addView(item);
        }
        l.addView(action("Configurações",()->{d.dismiss();host.settings();}));d.show();
    }
    private void reset(){
        if(busy){Toast.makeText(a,"Aguarde o término da operação.",Toast.LENGTH_SHORT).show();return;}
        new AlertDialog.Builder(a).setMessage("Limpar esta conversa e o contexto local?")
            .setPositiveButton("Limpar",(d,i)->{turns.clear();current=null;input.setText("");host.reset();empty();contextRing();})
            .setNegativeButton("Cancelar",null).show();
    }
    private void options(){
        new AlertDialog.Builder(a).setTitle("Eleonor").setItems(new String[]{"Nova conversa","Histórico","Escolher motor","Modo de voz","Configurações","Laboratório e diagnóstico"},(d,i)->{
            switch(i){case 0:reset();break;case 1:history();break;case 2:motors();break;case 3:if(!busy)host.voice();break;case 4:host.settings();break;case 5:host.lab();break;}
        }).show();
    }
    private void motors(){
        if(busy)return;
        LinearLayout list=box(false);Dialog d=panel("Escolher motor",false,list);
        boolean on=OnlineEngine.enabled(prefs);Switch toggle=new Switch(a);toggle.setText("Eleonor online");
        toggle.setTextColor(ink);toggle.setMinHeight(dp(52));toggle.setChecked(on);list.addView(toggle);
        list.addView(label("Online envia perguntas públicas ao provedor. Desligue para manter a conversa no aparelho.",13,dim));
        toggle.setOnCheckedChangeListener((v,value)->{d.dismiss();if(!busy){host.online(value);motors();}});
        section(list,"NA NUVEM");
        for(String id:OnlineMode.PROVIDERS){
            TextView item=choice(name(id),on&&id.equals(OnlineEngine.provider(prefs)),()->{
                if(busy||!OnlineEngine.enabled(prefs))return;
                d.dismiss();prefs.edit().putString(OnlineMode.PROVIDER,id).apply();state(false,false,false);
            });
            item.setEnabled(on);item.setAlpha(on?1f:.5f);list.addView(item);
        }
        section(list,"NO APARELHO");
        String[] labels=host.localOptions();
        for(int i=0;i<labels.length;i++){
            final int index=i;
            list.addView(choice(labels[i],!on&&labels[i].equals(host.local()),()->{d.dismiss();if(!busy)host.selectLocal(index);}));
        }
        // OC-01 seção 6 (subset seguro, aditivo): o hub de motores no chat também
        // expõe o gerenciador universal (chaves pessoais) — lança a Activity existente;
        // não move efeitos nem storage nem UiSpec.IDS (diálogo não é tela controlada).
        section(list,"PROVEDORES UNIVERSAIS");
        list.addView(action("Gerenciador universal — contas, modelos e chaves pessoais",()->{if(!busy){d.dismiss();a.startActivity(new Intent(a,ProvidersManagerActivity.class));}}));
        d.show();
    }
    private void section(LinearLayout list,String s){TextView t=label(s,13,dim);pad(t,8,14);list.addView(t);}
    private TextView choice(String s,boolean selected,Runnable task){
        TextView t=action((selected?"✓    ":"○    ")+s,task);
        if(selected){t.setTextColor(mint);t.setBackground(shape(0xff243832,radius));}return t;
    }
    /**
     * Linha somente do assistente (fluxo /conect, /models): não cria turno,
     * não entra no histórico da sessão e nunca exibe conteúdo do usuário.
     */
    void systemLine(String text){
        if(text==null||text.isEmpty())return;
        if(!systemFeed&&turns.isEmpty()){feed.removeAllViews();title.setText("Conexão de provedores");systemFeed=true;}
        LinearLayout l=box(false);pad(l,14,10);
        LinearLayout header=box(true);icon(header,"wave","",mint,null);
        TextView brand=label("Eleonor",18,ink);brand.setTypeface(Typeface.DEFAULT_BOLD);header.addView(brand);l.addView(header);
        TextView body=label(text,16,ink);body.setTextIsSelectable(true);pad(body,14,12);body.setBackground(shape(0xff243832,radius));
        LayoutParams lp=new LayoutParams(-2,-2);lp.gravity=Gravity.START;lp.setMargins(dp(38),dp(8),0,dp(16));l.addView(body,lp);
        feed.addView(l,fill());scroll.post(()->scroll.scrollTo(0,feed.getHeight()));
    }
    void begin(String question){
        if(turns.isEmpty()&&!systemFeed){feed.removeAllViews();title.setText(question.replace('\n',' '));}
        if(turns.size()>=20)feed.removeView(turns.remove(0).row);
        Turn t=new Turn();current=t;t.question=question;turns.add(t);
        t.row=box(false);feed.addView(t.row,fill());
        TextView bubble=label(question,16,ink);bubble.setTextIsSelectable(true);pad(bubble,14,12);bubble.setBackground(shape(0xff303234,radius));
        LayoutParams lp=new LayoutParams(-2,-2);lp.gravity=Gravity.END;lp.setMargins(dp(38),dp(8),0,dp(16));t.row.addView(bubble,lp);
        bubble.post(()->{
            if(bubble.getLineCount()>5){
                bubble.setMaxLines(5);bubble.setEllipsize(TextUtils.TruncateAt.END);
                TextView more=action("Mostrar mais",()->{});
                more.setOnClickListener(v->{boolean expand=bubble.getMaxLines()==5;bubble.setMaxLines(expand?Integer.MAX_VALUE:5);more.setText(expand?"Mostrar menos":"Mostrar mais");});
                t.row.addView(more,1);
            }
        });
        LinearLayout header=box(true);icon(header,"wave","",mint,null);
        TextView brand=label("Eleonor",18,ink);brand.setTypeface(Typeface.DEFAULT_BOLD);header.addView(brand);t.row.addView(header);
        t.response=box(false);t.row.addView(t.response,fill());scroll.post(()->scroll.scrollTo(0,t.row.getTop()));
    }
    void stage(String step){
        if(current!=null&&!current.closed&&!current.steps.contains(step))current.steps.add(step);
    }
    void display(String raw,boolean streaming){
        Turn t=current;if(t==null||t.closed)return;
        t.raw=raw;LinearLayout l=t.response;
        if(streaming){
            if(l.getChildCount()==0)l.addView(label(raw,16,ink));
            else ((TextView)l.getChildAt(0)).setText(raw);
            return;
        }
        t.elapsed=SystemClock.elapsedRealtime()-t.start;t.closed=true;contextRing();l.removeAllViews();
        ChatText msg=new ChatText(raw);
        if(!msg.warning.isEmpty()){TextView warningLabel=label(msg.warning,14,0xffffce90);warningLabel.setTextIsSelectable(true);l.addView(warningLabel);}
        LinearLayout detail=box(false);detail.setBackground(shape(card,radius));pad(detail,12,10);
        for(String step:t.steps){TextView line=label("•  "+step,14,mint);pad(line,2,4);detail.addView(line);}
        for(String line:msg.detail.split("\n")){
            if(line.startsWith("Motor")||line.startsWith("Pesquisa/")||line.startsWith("Cadeia:")||line.startsWith("Fonte:")){
                TextView row=label(line,14,ink);pad(row,2,4);detail.addView(row);
            }
        }
        detail.addView(label("Tempo total  ·  "+t.elapsed+" ms",13,dim));
        if(!msg.detail.isEmpty())fold(detail,"Diagnóstico",label(msg.detail,13,dim));
        fold(l,t.steps.isEmpty()?"Detalhes":t.steps.size()+(t.steps.size()==1?" atividade":" atividades"),detail);
        render(l,msg.body);
        LinearLayout actions=box(true);
        if(msg.detail.contains("não verificada")||msg.detail.contains("não verificado"))
            actions.addView(label("Sem verificação independente",12,dim),flex());
        icon(actions,"copy","Copiar resposta",dim,()->{
            a.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Eleonor",msg.body));
            if(android.os.Build.VERSION.SDK_INT<33)Toast.makeText(a,"Resposta copiada",Toast.LENGTH_SHORT).show();
        });
        l.addView(actions);
    }
    private void fold(LinearLayout parent,String name,View content){
        TextView t=action(name+"   ›",()->{});t.setTextColor(dim);
        t.setOnClickListener(v->{boolean open=content.getVisibility()!=VISIBLE;
            content.setVisibility(open?VISIBLE:GONE);t.setText(name+(open?"   ⌃":"   ›"));});
        parent.addView(t);content.setVisibility(GONE);parent.addView(content,fill());
    }
    private CharSequence inline(String s){
        Matcher m=ChatText.INLINE.matcher(s);SpannableStringBuilder b=new SpannableStringBuilder();int i=0;
        while(m.find()){
            b.append(s,i,m.start());int start=b.length();boolean bold=m.group(1)!=null;
            b.append(m.group(bold?1:2));b.setSpan(bold?new StyleSpan(Typeface.BOLD):new TypefaceSpan("monospace"),start,b.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);i=m.end();
        }
        return b.append(s.substring(i));
    }
    private void render(LinearLayout l,String body){
        String[] lines=body.split("\n",121);boolean code=false;
        for(int i=0;i<lines.length;i++){
            String s=lines[i];
            if(s.startsWith("```")){code=!code;continue;}
            if(!code&&i+1<lines.length&&lines[i+1].length()<512&&ChatText.tableStart(s,lines[i+1])){
                HorizontalScrollView sc=new HorizontalScrollView(a);sc.setFillViewport(true);
                TableLayout table=new TableLayout(a);table.setStretchAllColumns(true);
                table.setBackground(shape(card,radius));sc.addView(table);l.addView(sc,fill());
                int first=i, columns=ChatText.cells(s).length;
                while(i<lines.length&&i-first<40&&(i==first||i==first+1||ChatText.tableData(lines[i],columns))){
                    if(i!=first+1){
                        TableRow row=new TableRow(a);String[] cells=ChatText.cells(lines[i]);
                        for(int k=0;k<cells.length;k++){
                            TextView cell=label(inline(cells[k].trim()),14,i==first?mint:ink);
                            cell.setMaxWidth(dp(230));pad(cell,10,10);row.addView(cell);
                        }
                        table.addView(row);
                    }
                    i++;
                }
                i--;continue;
            }
            boolean heading=!code&&s.matches("^#{1,6} .*");
            if(!code)s=s.replaceFirst("^#{1,6} ","").replaceFirst("^[-*] ","•  ");
            TextView t=label(code?s:inline(s),heading?19:code?14:16,ink);
            if(heading)t.setTypeface(Typeface.DEFAULT_BOLD);
            if(code){t.setTypeface(Typeface.MONOSPACE);t.setBackgroundColor(card);}
            if(s.isEmpty())t.setHeight(dp(10));
            pad(t,4,3);t.setTextIsSelectable(true);l.addView(t,fill());
        }
    }
}
