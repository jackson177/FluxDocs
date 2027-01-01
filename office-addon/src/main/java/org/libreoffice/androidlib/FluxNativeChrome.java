package org.libreoffice.androidlib;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.util.HashMap;
import java.util.Map;

/**
 * Native Android chrome for the local Office WebView. The engine still owns the
 * document, selection, layout, keyboard and save lifecycle. Only fixed UI
 * actions are sent to the local editor; no new JavaScript interface is exposed.
 */
final class FluxNativeChrome {
    private final Activity activity;
    private final WebView web;
    private final LinearLayout header, footer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int surface, container, containerHigh, onSurface, onMuted, primary, onPrimary, primaryContainer, onPrimaryContainer, outline;
    private final String documentTitle;
    private final Map<String,ImageButton> icons = new HashMap<>();
    private TextView title, subtitle, done;
    private ImageButton menu;
    private LinearLayout toolbar,cellRow;
    private TextView cellAddress;
    private android.widget.EditText cellInput;
    private ImageButton cellSave,cellCancel;
    private JSONObject cellDraft;
    private boolean settingCell,cellDirty;
    private BottomSheetDialog sheet;
    private boolean running, nativeActive, inFlight;
    private String lastType = "", lastMode = "", currentType = "text", previousState = "";
    private JSONObject latest = new JSONObject();
    private final Runnable tick = this::refresh;

    FluxNativeChrome(Activity activity, WebView web) {
        this.activity=activity; this.web=web;
        header=activity.findViewById(R.id.flux_native_header);
        footer=activity.findViewById(R.id.flux_native_footer);
        Intent intent=activity.getIntent();
        final boolean dark=intent.getBooleanExtra("fluxDark",false);
        surface=intent.getIntExtra("fluxSurface",dark?0xff191b20:0xfff8f8fc);
        container=intent.getIntExtra("fluxContainer",dark?0xff292b32:0xffececf2);
        containerHigh=intent.getIntExtra("fluxContainerHigh",dark?0xff33353d:0xffe1e2e9);
        onSurface=intent.getIntExtra("fluxOnSurface",dark?0xffe6e4ed:0xff1b1b1f);
        onMuted=intent.getIntExtra("fluxOnMuted",dark?0xffc6c5d1:0xff46464f);
        primary=intent.getIntExtra("fluxPrimary",dark?0xffb6c5ff:0xff465eab);
        onPrimary=intent.getIntExtra("fluxOnPrimary",dark?0xff25345b:Color.WHITE);
        primaryContainer=intent.getIntExtra("fluxPrimaryContainer",dark?0xff374b82:0xffdce3ff);
        onPrimaryContainer=intent.getIntExtra("fluxOnPrimaryContainer",dark?0xffdce3ff:0xff14204b);
        outline=intent.getIntExtra("fluxOutline",dark?0xff484953:0xffc5c6d0);
        String raw=intent.getStringExtra("fluxTitle");
        documentTitle=raw==null?"Flux Docs":raw.replaceFirst("(?i)\\s+\\(editable copy\\)$","");
        View rootView=activity.findViewById(R.id.flux_native_root);if(rootView!=null)rootView.setBackgroundColor(surface);
        if(header!=null&&footer!=null)buildViews();
    }

    private int dp(float n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int color,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private RippleDrawable ripple(int bg,float radius,int foreground){
        return new RippleDrawable(ColorStateList.valueOf((foreground&0x00ffffff)|0x22000000),rounded(bg,radius),rounded(Color.WHITE,radius));
    }
    private TextView text(String s,float sp,int color,boolean strong){
        TextView t=new TextView(activity);t.setText(s);t.setTextSize(sp);t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif",strong?Typeface.BOLD:Typeface.NORMAL));t.setIncludeFontPadding(false);return t;
    }
    private int image(String name){switch(name){
            case "menu": return R.drawable.flux_native_menu;
            case "close": return R.drawable.flux_native_close;
            case "undo": return R.drawable.flux_native_undo;
            case "redo": return R.drawable.flux_native_redo;
            case "edit": return R.drawable.flux_native_edit;
            case "search": return R.drawable.flux_native_search;
            case "more": return R.drawable.flux_native_more;
            case "addslide": return R.drawable.flux_native_addslide;
            case "duplicate": return R.drawable.flux_native_duplicate;
            case "format": return R.drawable.flux_native_format;
            case "add": return R.drawable.flux_native_add;
            case "bold": return R.drawable.flux_native_bold;
            case "italic": return R.drawable.flux_native_italic;
            case "underline": return R.drawable.flux_native_underline;
            case "done": return R.drawable.flux_native_done;
            case "comment": return R.drawable.flux_native_comment;
            case "alignleft": return R.drawable.flux_native_alignleft;
            case "aligncenter": return R.drawable.flux_native_aligncenter;
            case "alignright": return R.drawable.flux_native_alignright;
            case "table": return R.drawable.flux_native_table;
            default:return 0;
        }}
    private void iconArt(ImageButton button,String name,int tint){
        int res=image(name);
        if(res!=0){Drawable d=activity.getDrawable(res).mutate();d.setTint(tint);button.setImageDrawable(d);}
    }
    private ImageButton icon(String name,String description,int bg,int tint,Runnable action){
        ImageButton b=new ImageButton(activity);
        iconArt(b,name,tint);b.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        b.setPadding(dp(10),dp(10),dp(10),dp(10));b.setBackground(ripple(bg,22,tint));
        b.setContentDescription(description);b.setTooltipText(description);
        b.setFocusable(true);b.setFocusableInTouchMode(false);
        b.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);action.run();});
        return b;
    }
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void buildViews(){
        header.setBackgroundColor(surface);header.setPadding(dp(12),dp(4),dp(12),dp(4));header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout row=horizontal();
        title=text(documentTitle,18,onSurface,true);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);
        subtitle=text("Office editor",12,onMuted,false);subtitle.setSingleLine(true);
        LinearLayout titleBox=vertical();titleBox.setGravity(Gravity.CENTER_VERTICAL);
        titleBox.addView(title,new LinearLayout.LayoutParams(-1,-2));LinearLayout.LayoutParams subLp=new LinearLayout.LayoutParams(-1,-2);subLp.topMargin=dp(4);titleBox.addView(subtitle,subLp);
        row.addView(titleBox,new LinearLayout.LayoutParams(0,-1,1));
        done=text("Done",13,onPrimary,true);done.setGravity(Gravity.CENTER);done.setPadding(dp(15),0,dp(15),0);
        done.setBackground(ripple(primary,24,onPrimary));done.setContentDescription("Done editing");
        done.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);if(cellDirty){Toast.makeText(activity,"Save or cancel the current cell first.",Toast.LENGTH_SHORT).show();return;}perform("done");});
        LinearLayout.LayoutParams doneLP=new LinearLayout.LayoutParams(dp(76),dp(42));doneLP.setMarginStart(dp(8));row.addView(done,doneLP);
        menu=icon("menu","Menu",container,onSurface,()->{if(latest.optBoolean("wizard"))perform("closeWizard");else showMenu();});
        LinearLayout.LayoutParams menuLP=new LinearLayout.LayoutParams(dp(44),dp(44));menuLP.setMarginStart(dp(8));row.addView(menu,menuLP);
        header.addView(row,new LinearLayout.LayoutParams(-1,dp(56)));
        footer.setBackgroundColor(surface);footer.setPadding(dp(4),dp(2),dp(4),dp(3));
        buildCellRow();
        HorizontalScrollView scroll=new HorizontalScrollView(activity);scroll.setHorizontalScrollBarEnabled(false);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        toolbar=horizontal();toolbar.setGravity(Gravity.CENTER);scroll.addView(toolbar,new HorizontalScrollView.LayoutParams(-2,-1));
        footer.addView(scroll,new LinearLayout.LayoutParams(-1,dp(67)));
        header.setVisibility(View.GONE);footer.setVisibility(View.GONE);
    }
    private void tool(String id,String glyph,String label,Runnable action){
        LinearLayout cell=vertical();cell.setGravity(Gravity.CENTER);
        ImageButton b=icon(glyph,label,Color.TRANSPARENT,onSurface,action);icons.put(id,b);
        cell.addView(b,new LinearLayout.LayoutParams(dp(42),dp(42)));
        TextView caption=text(label,10,onMuted,false);caption.setGravity(Gravity.CENTER);caption.setSingleLine(true);caption.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams cap=new LinearLayout.LayoutParams(-1,-2);cap.topMargin=dp(2);cell.addView(caption,cap);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(48),-1);lp.setMarginStart(dp(1));lp.setMarginEnd(dp(1));toolbar.addView(cell,lp);
    }
    private void rebuildToolbar(String type,boolean editing,boolean formula){
        icons.clear();toolbar.removeAllViews();
        if(formula){tool("cancel","close","Cancel",()->perform("cancel"));tool("accept","done","Accept",()->perform("accept"));return;}
        if(!editing){tool("edit","edit","Edit",()->perform("edit"));tool("search","search","Find",()->perform("search"));tool("more","more","More",this::showMenu);return;}
        tool("undo","undo","Undo",()->perform("undo"));tool("redo","redo","Redo",()->perform("redo"));
        if("presentation".equals(type)){
            tool("newslide","addslide","Slide",()->perform("newslide"));
            tool("duplicate","duplicate","Duplicate",()->perform("duplicate"));
            tool("format","format","Format",this::showFormat);
            tool("insert","add","Insert",this::showInsert);
        } else {
            if("spreadsheet".equals(type))tool("editcell","edit","Cell",this::focusCell);
            tool("bold","bold","Bold",()->perform("bold"));tool("italic","italic","Italic",()->perform("italic"));
            tool("underline","underline","Underline",()->perform("underline"));
            tool("format","format","Format",this::showFormat);
            if("text".equals(type))tool("text","edit","Text",this::showText);else tool("insert","add","Insert",this::showInsert);
        }
    }

    private void buildCellRow(){
        cellRow=horizontal();cellRow.setPadding(dp(8),dp(4),dp(8),dp(4));
        cellAddress=text("A1",14,onPrimaryContainer,true);cellAddress.setGravity(Gravity.CENTER);cellAddress.setBackground(rounded(primaryContainer,14));
        cellRow.addView(cellAddress,new LinearLayout.LayoutParams(dp(52),dp(44)));
        cellInput=new android.widget.EditText(activity);
        cellInput.setTextSize(16);cellInput.setTextColor(onSurface);cellInput.setHintTextColor(onMuted);
        cellInput.setHint("Cell value or formula");cellInput.setContentDescription("Cell value");
        cellInput.setSingleLine(true);cellInput.setHorizontallyScrolling(true);
        cellInput.setPadding(dp(12),0,dp(12),0);cellInput.setBackground(rounded(containerHigh,16));
        cellInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        cellInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);cellInput.setSelectAllOnFocus(true);
        cellInput.setOnFocusChangeListener((v,focused)->{
            if(focused&&cellDraft==null){
                JSONObject current=latest.optJSONObject("cell");
                if(current!=null){cellDraft=current;cellDirty=false;}
            }
            refreshCellButtons();
        });
        cellInput.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                if(!settingCell&&cellDraft!=null){cellDirty=!s.toString().equals(cellDraft.optString("value"));refreshCellButtons();}
            }
            public void afterTextChanged(android.text.Editable e){}
        });
        cellInput.setOnEditorActionListener((v,action,event)->{
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE||(event!=null&&event.getKeyCode()==android.view.KeyEvent.KEYCODE_ENTER&&event.getAction()==android.view.KeyEvent.ACTION_UP)){
                commitCellDraft();return true;
            }
            return false;
        });
        LinearLayout.LayoutParams field=new LinearLayout.LayoutParams(0,dp(44),1);field.setMarginStart(dp(6));cellRow.addView(cellInput,field);
        cellSave=icon("done","Save cell",primary,onPrimary,this::commitCellDraft);LinearLayout.LayoutParams saveLp=new LinearLayout.LayoutParams(dp(42),dp(42));saveLp.setMarginStart(dp(5));cellRow.addView(cellSave,saveLp);
        cellCancel=icon("close","Cancel cell",container,onSurface,this::cancelCellDraft);LinearLayout.LayoutParams cancelLP=new LinearLayout.LayoutParams(dp(42),dp(42));cancelLP.setMarginStart(dp(3));cellRow.addView(cellCancel,cancelLP);
        footer.addView(cellRow,new LinearLayout.LayoutParams(-1,dp(52)));cellRow.setVisibility(View.GONE);refreshCellButtons();
    }
    private void refreshCellButtons(){
        if(cellSave==null||cellCancel==null)return;
        cellSave.setEnabled(cellDraft!=null&&cellDirty);cellSave.setAlpha(cellSave.isEnabled()?1f:.38f);
        cellCancel.setVisibility(cellDraft!=null?View.VISIBLE:View.GONE);
    }
    private void updateCellRow(JSONObject cell,boolean available){
        if(cellRow==null)return;
        cellRow.setVisibility(available&&(cell!=null||cellDraft!=null)?View.VISIBLE:View.GONE);
        if(!available||cell==null)return;
        if(cellDraft==null){
            cellAddress.setText(cell.optString("address",""));
            String value=cell.optString("value","");
            if(!value.equals(cellInput.getText().toString())){
                settingCell=true;cellInput.setText(value);settingCell=false;
            }
        }
        refreshCellButtons();
    }
    private void focusCell(){
        JSONObject selected=latest.optJSONObject("cell");
        if(selected==null||cellRow.getVisibility()!=View.VISIBLE){Toast.makeText(activity,"Select a single cell first.",Toast.LENGTH_SHORT).show();return;}
        cellInput.requestFocus();cellInput.selectAll();
        cellInput.postDelayed(()->{
            android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if(imm!=null)imm.showSoftInput(cellInput,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        },120);
    }
    private void finishCellDraft(){
        cellDraft=null;cellDirty=false;
        android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if(imm!=null)imm.hideSoftInputFromWindow(cellInput.getWindowToken(),0);
        cellInput.clearFocus();web.requestFocus();
        updateCellRow(latest.optJSONObject("cell"),"spreadsheet".equals(currentType)&&latest.optBoolean("editing"));
        refreshCellButtons();previousState="";
    }
    private void cancelCellDraft(){finishCellDraft();}
    private void commitCellDraft(){
        if(cellDraft==null){finishCellDraft();return;}
        if(!cellDirty){finishCellDraft();return;}
        String value=cellInput.getText().toString();
        if(value.length()>32767){Toast.makeText(activity,"Cell text is too long.",Toast.LENGTH_SHORT).show();return;}
        if(!nativeActive||!localPage())return;
        try{
            JSONObject request=new JSONObject();
            request.put("address",cellDraft.optString("address"));request.put("sheet",cellDraft.optString("sheet"));
            request.put("original",cellDraft.optString("value"));request.put("value",value);
            web.evaluateJavascript("window.FluxNativeChrome && window.FluxNativeChrome.commitCell("+request.toString()+")",result->{
                if("true".equals(result)){finishCellDraft();if(running){handler.removeCallbacks(tick);handler.postDelayed(tick,180);}}
                else Toast.makeText(activity,"Cell changed or is unavailable. Reselect the original cell or cancel.",Toast.LENGTH_LONG).show();
            });
        }catch(Exception ignored){Toast.makeText(activity,"Could not apply this cell value.",Toast.LENGTH_SHORT).show();}
    }
    private String typeLabel(){return "spreadsheet".equals(currentType)?"Spreadsheet":"presentation".equals(currentType)?"Presentation":"Document";}
    private void applyState(JSONObject state){
        String serialized=state.toString();if(serialized.equals(previousState))return;
        previousState=serialized;latest=state;
        boolean editing=state.optBoolean("editing");boolean formula=state.optBoolean("formula");
        currentType=state.optString("type","text");
        String mode=formula?"formula":editing?"edit":"view";
        if(!currentType.equals(lastType)||!mode.equals(lastMode)){
            rebuildToolbar(currentType,editing,formula);lastType=currentType;lastMode=mode;
        }
        subtitle.setText(typeLabel()+" • "+(editing?"Editing copy":"Viewing copy"));
        done.setText(editing?"Done":"Back");done.setContentDescription(editing?"Done editing":"Back");
        done.setTextColor(editing?onPrimary:onSurface);done.setBackground(ripple(editing?primary:container,24,editing?onPrimary:onSurface));
        boolean wizard=state.optBoolean("wizard");
        updateCellRow(state.optJSONObject("cell"),editing&&!wizard&&!formula&&"spreadsheet".equals(currentType));
        menu.setContentDescription(wizard?"Close menu":"Menu");
        iconArt(menu,wizard?"close":"menu",onSurface);
        footer.setVisibility(wizard?View.GONE:View.VISIBLE);
        JSONObject states=state.optJSONObject("commands");
        for(Map.Entry<String,ImageButton> entry:icons.entrySet()){
            String key=entry.getKey();ImageButton b=entry.getValue();
            JSONObject command=states==null?null:states.optJSONObject(key);
            boolean enabled=command==null||command.optBoolean("enabled",true);
            boolean selected=command!=null&&command.optBoolean("selected");
            b.setEnabled(enabled);b.setAlpha(enabled?1f:.38f);b.setSelected(selected);
            b.setBackground(ripple(selected?primaryContainer:Color.TRANSPARENT,22,selected?onPrimaryContainer:onSurface));
            if(b.getDrawable()!=null)b.getDrawable().setTint(selected?onPrimaryContainer:onSurface);
        }
    }
    private boolean localPage(){String url=web.getUrl();return url!=null&&url.startsWith("file:///android_asset/dist/cool.html");}
    void start(){if(header==null||footer==null||running)return;running=true;handler.post(tick);}
    void stop(){running=false;handler.removeCallbacks(tick);if(sheet!=null){sheet.dismiss();sheet=null;}}
    private void refresh(){
        if(!running||activity.isFinishing()||activity.isDestroyed())return;
        if(inFlight||!localPage()){handler.postDelayed(tick,450);return;}
        inFlight=true;
        web.evaluateJavascript("window.FluxNativeChrome ? JSON.stringify(window.FluxNativeChrome.state()) : null",raw->{
            inFlight=false;
            if(!running)return;
            try{
                Object decoded=new JSONTokener(raw).nextValue();
                if(decoded instanceof String){
                    JSONObject state=new JSONObject((String)decoded);
                    if(state.optBoolean("ready")){
                        if(!nativeActive){
                            web.evaluateJavascript("window.FluxNativeChrome.activate()",result->{
                                if(!running||!"true".equals(result))return;
                                nativeActive=true;header.setVisibility(View.VISIBLE);footer.setVisibility(View.VISIBLE);applyState(state);
                            });
                        } else applyState(state);
                    }
                }
            }catch(Exception ignored){/* Keep the original web editor as fallback. */}
            if(running)handler.postDelayed(tick,nativeActive?650:300);
        });
    }
    private void perform(String key){
        if(!nativeActive||!localPage())return;
        // The native Cell button must return Android input focus to the
        // WebView before the upstream formula editor focuses its text input.
        // A JS focus alone cannot open Android IME after a native click.
        final boolean cellEditor="editcell".equals(key);
        if(cellEditor){web.setFocusableInTouchMode(true);web.requestFocusFromTouch();web.requestFocus();}
        // Internal keys only; JSONObject.quote prevents string injection.
        String expression="window.FluxNativeChrome && window.FluxNativeChrome.perform("+JSONObject.quote(key)+")";
        web.evaluateJavascript(expression,result->{
            if(cellEditor&&"true".equals(result)){
                web.postDelayed(()->{
                    if(!running||!localPage())return;
                    web.requestFocus();
                    android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                    if(imm!=null)imm.showSoftInput(web,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                    if(android.os.Build.VERSION.SDK_INT>=30&&web.getWindowInsetsController()!=null)
                        web.getWindowInsetsController().show(android.view.WindowInsets.Type.ime());
                },150);
            }
            if(!"true".equals(result)&&!"closeWizard".equals(key))Toast.makeText(activity,"This tool is unavailable in the current selection.",Toast.LENGTH_SHORT).show();
            if(running) {handler.removeCallbacks(tick);handler.postDelayed(tick,120);}
        });
    }
    private void sheetAction(String action){
        if(sheet!=null){sheet.dismiss();sheet=null;}
        handler.postDelayed(()->perform(action),120);
    }
    private LinearLayout sheetContent(String heading,String hint){
        if(sheet!=null)sheet.dismiss();
        sheet=new BottomSheetDialog(activity);
        LinearLayout content=vertical();content.setPadding(dp(16),dp(10),dp(16),dp(20));content.setBackground(rounded(surface,28));
        View handle=new View(activity);handle.setBackground(rounded(outline,4));LinearLayout.LayoutParams h=new LinearLayout.LayoutParams(dp(36),dp(4));h.gravity=Gravity.CENTER_HORIZONTAL;h.bottomMargin=dp(15);content.addView(handle,h);
        TextView titleView=text(heading,23,onSurface,true);content.addView(titleView,new LinearLayout.LayoutParams(-1,-2));
        TextView detail=text(hint,13,onMuted,false);LinearLayout.LayoutParams desc=new LinearLayout.LayoutParams(-1,-2);desc.topMargin=dp(6);desc.bottomMargin=dp(14);content.addView(detail,desc);
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);scroll.addView(content,new android.widget.ScrollView.LayoutParams(-1,-2));
        sheet.setContentView(scroll);
        sheet.setOnShowListener(d->{
            FrameLayout frame=sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if(frame!=null)frame.setBackgroundColor(Color.TRANSPARENT);
            if(sheet.getWindow()!=null)sheet.getWindow().setNavigationBarColor(surface);
        });
        return content;
    }
    private void row(LinearLayout content,String glyph,String heading,String hint,Runnable action){
        LinearLayout r=horizontal();r.setPadding(dp(14),dp(9),dp(12),dp(9));r.setBackground(ripple(container,18,onSurface));
        ImageButton b=icon(glyph,heading,primaryContainer,onPrimaryContainer,action);b.setClickable(false);b.setFocusable(false);b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(b,new LinearLayout.LayoutParams(dp(40),dp(40)));
        LinearLayout words=vertical();TextView main=text(heading,15,onSurface,true);TextView sub=text(hint,12,onMuted,false);words.addView(main);if(!hint.isEmpty()){LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(-1,-2);sl.topMargin=dp(4);words.addView(sub,sl);}
        LinearLayout.LayoutParams w=new LinearLayout.LayoutParams(0,-2,1);w.setMarginStart(dp(12));r.addView(words,w);
        r.setContentDescription(heading);r.setFocusable(true);r.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);action.run();});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(4);lp.bottomMargin=dp(3);content.addView(r,lp);
    }
    private void showMenu(){
        if(cellDirty){Toast.makeText(activity,"Save or cancel the current cell first.",Toast.LENGTH_SHORT).show();return;}
        LinearLayout c=sheetContent("Editor tools",typeLabel()+" • changes stay in your editable copy");
        if(latest.optBoolean("editing")){
            if("text".equals(currentType))row(c,"edit","Insert text","Write or paste text at the cursor",()->{if(sheet!=null){sheet.dismiss();sheet=null;}showText();});
            row(c,"format","Format","Text, alignment and more",()->{if(sheet!=null){sheet.dismiss();sheet=null;}showFormat();});
            row(c,"add","Insert","Add document elements",()->{if(sheet!=null){sheet.dismiss();sheet=null;}showInsert();});
        }
        row(c,"search","Find","Search this document",()->sheetAction("search"));
        row(c,"comment","Comments","Read or add comments",()->sheetAction("comments"));
        row(c,"menu","All editor tools","File, edit, page setup and advanced commands",()->sheetAction("menu"));
        sheet.show();
    }
    private void showFormat(){
        if(cellDirty){Toast.makeText(activity,"Save or cancel the current cell first.",Toast.LENGTH_SHORT).show();return;}
        LinearLayout c=sheetContent("Formatting","Applies to the current selection");
        if(!"presentation".equals(currentType)){
            row(c,"bold","Bold","Toggle bold text",()->sheetAction("bold"));
            row(c,"italic","Italic","Toggle italic text",()->sheetAction("italic"));
            row(c,"underline","Underline","Toggle underline",()->sheetAction("underline"));
        }
        if("text".equals(currentType))row(c,"format","Paragraph styles","Body, headings and lists",()->{if(sheet!=null){sheet.dismiss();sheet=null;}showStyles();});
        row(c,"alignleft","Align left","Set paragraph or cell alignment",()->sheetAction("alignleft"));
        row(c,"aligncenter","Center","Center the selected text",()->sheetAction("aligncenter"));
        row(c,"alignright","Align right","Align selected text to the right",()->sheetAction("alignright"));
        row(c,"format","More formatting","Fonts, colors, size, borders and other tools",()->sheetAction("formatAdvanced"));
        sheet.show();
    }
    private void showInsert(){
        if(cellDirty){Toast.makeText(activity,"Save or cancel the current cell first.",Toast.LENGTH_SHORT).show();return;}
        LinearLayout c=sheetContent("Insert","Add content to the editable copy");
        if("text".equals(currentType))row(c,"edit","Insert text","Compose text at the cursor",()->{if(sheet!=null){sheet.dismiss();sheet=null;}showText();});
        if("presentation".equals(currentType))row(c,"addslide","New slide","Add a slide",()->sheetAction("newslide"));
        if("spreadsheet".equals(currentType))row(c,"add","New sheet","Add a spreadsheet sheet",()->sheetAction("newsheet"));
        row(c,"table","Insert options","Tables, images, shapes and other content",()->sheetAction("insertAdvanced"));
        sheet.show();
    }
    private void showStyles(){
        LinearLayout c=sheetContent("Paragraph styles","Choose a structure for the current paragraph");
        row(c,"format","Body text","Regular paragraph",()->sheetAction("body"));
        row(c,"format","Heading 1","Main heading",()->sheetAction("heading1"));
        row(c,"format","Heading 2","Subheading",()->sheetAction("heading2"));
        row(c,"format","Bulleted list","Toggle unordered list",()->sheetAction("bullets"));
        row(c,"format","Numbered list","Toggle ordered list",()->sheetAction("numbers"));
        sheet.show();
    }
    private void showText(){
        if(!latest.optBoolean("editing")||!"text".equals(currentType))return;
        LinearLayout c=sheetContent("Insert text","Adds text at the current cursor or replaces selected text");
        // Put the confirmation in the title row; it must stay above the IME
        // with a real editable text field, not below an occluded scroll area.
        TextView oldTitle=(TextView)c.getChildAt(1);c.removeView(oldTitle);
        LinearLayout titleRow=horizontal();
        titleRow.addView(oldTitle,new LinearLayout.LayoutParams(0,-2,1));
        TextView insert=text("Insert",15,onPrimary,true);insert.setGravity(Gravity.CENTER);insert.setBackground(ripple(primary,24,onPrimary));
        insert.setContentDescription("Insert text into document");
        LinearLayout.LayoutParams actionLP=new LinearLayout.LayoutParams(dp(88),dp(44));actionLP.setMarginStart(dp(8));titleRow.addView(insert,actionLP);
        c.addView(titleRow,1,new LinearLayout.LayoutParams(-1,-2));
        android.widget.EditText input=new android.widget.EditText(activity);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMinLines(3);input.setMaxLines(6);input.setGravity(Gravity.TOP|Gravity.START);
        input.setTextSize(16);input.setTextColor(onSurface);input.setHintTextColor(onMuted);
        input.setHint("Write or paste text…");input.setContentDescription("Text to insert");
        input.setPadding(dp(16),dp(12),dp(16),dp(12));input.setBackground(rounded(containerHigh,20));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);c.addView(input,p);
        insert.setOnClickListener(v->{
            String value=input.getText().toString();
            if(value.isEmpty()||value.length()>32767){input.setError("Enter text to insert");return;}
            insert.setEnabled(false);
            android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if(imm!=null)imm.hideSoftInputFromWindow(input.getWindowToken(),0);
            if(sheet!=null){sheet.dismiss();sheet=null;}
            handler.postDelayed(()->{
                if(!nativeActive||!localPage())return;
                web.requestFocus();
                web.evaluateJavascript("window.FluxNativeChrome && window.FluxNativeChrome.insertText("+JSONObject.quote(value)+")",result->{
                    if(!"true".equals(result))Toast.makeText(activity,"Text insertion is unavailable for this selection.",Toast.LENGTH_SHORT).show();
                });
            },250);
        });
        sheet.show();
        if(sheet.getWindow()!=null)sheet.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        sheet.getBehavior().setSkipCollapsed(true);
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        input.requestFocus();
        input.postDelayed(()->{
            android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if(imm!=null)imm.showSoftInput(input,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        },180);
    }
}
