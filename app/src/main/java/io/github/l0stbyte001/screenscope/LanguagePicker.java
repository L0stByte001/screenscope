package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.List;
import java.util.function.IntConsumer;

/** Full-viewport language list inside the assistant; the captured screenshot stays in memory. */
final class LanguagePicker extends LinearLayout {
    static final int PAPER=0xfff8f6fc;
    private static final int INK=0xff26262e, MUTED=0xff505970, SELECTED=0xffdce2fb;
    private final List<String> options;
    private final boolean source;
    private final int selected;
    private final EditText search;
    private final TextView section;
    private final ListView list;
    private final LinearLayout auto;
    private final BaseAdapter adapter;
    private final Runnable prepareInput;
    private List<Integer> indices=List.of();

    LanguagePicker(Context context,boolean source,List<String> options,int selected,
                   Runnable close,Runnable prepareInput,IntConsumer commit) {
        super(new android.view.ContextThemeWrapper(context,R.style.ScopeResultsTheme));
        this.options=List.copyOf(options);
        this.selected=selected;
        this.source=source;
        this.prepareInput=prepareInput;
        Context c=getContext();
        setOrientation(VERTICAL);
        setBackgroundColor(PAPER);
        setClickable(true);
        setFocusableInTouchMode(true);
        setAccessibilityPaneTitle(source?"Translate from":"Translate to");
        setElevation(dp(16));

        var bar=new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        var back=new ScopeIconButton(c,R.drawable.ic_picker_back,"Back",23);
        back.setSurface(0,0);
        back.setIconColor(MUTED);
        back.setOnClickListener(v -> close.run());
        bar.addView(back,new LayoutParams(dp(54),dp(56)));
        search=new EditText(c);
        search.setSingleLine(true);
        search.setTextColor(INK);
        search.setTextSize(16);
        search.setHint("Search languages");
        search.setHintTextColor(MUTED);
        search.setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setVisibility(INVISIBLE);
        bar.addView(search,new LayoutParams(0,dp(48),1));
        var find=new ScopeIconButton(c,R.drawable.ic_mode_search,"Search languages",22);
        find.setSurface(0,0);
        find.setIconColor(MUTED);
        find.setOnClickListener(v -> toggleSearch(find));
        bar.addView(find,new LayoutParams(dp(54),dp(56)));
        addView(bar,new LayoutParams(-1,dp(56)));

        var title=label(source?"Translate from:":"Translate to:",27,INK);
        title.setAccessibilityHeading(true);
        title.setPadding(dp(18),0,dp(18),0);
        var heading=new LayoutParams(-1,-2);
        heading.topMargin=dp(24);
        heading.bottomMargin=dp(17);
        addView(title,heading);

        auto=source?row(0):null;
        if(auto!=null) {
            var autoParams=new LayoutParams(-1,dp(54));
            autoParams.setMargins(dp(8),0,dp(8),0);
            auto.setFocusable(true);
            auto.setOnClickListener(v -> commit.accept(0));
            addView(auto,autoParams);
        }
        section=label("All languages",13,MUTED);
        section.setAccessibilityHeading(true);
        section.setPadding(dp(24),dp(14),dp(24),dp(5));
        addView(section,new LayoutParams(-1,-2));

        list=new ListView(c);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setPadding(dp(8),0,dp(8),0);
        list.setClipToPadding(false);
        list.setCacheColorHint(PAPER);
        list.setSelector(new ColorDrawable(0x16000000));
        list.setContentDescription("Languages");
        adapter=new BaseAdapter() {
            @Override public int getCount() { return indices.size(); }
            @Override public Object getItem(int position) { return options.get(indices.get(position)); }
            @Override public long getItemId(int position) { return indices.get(position); }
            @Override public boolean hasStableIds() { return true; }
            @Override public View getView(int position,View convertView,ViewGroup parent) {
                int index=indices.get(position);
                LinearLayout item=convertView instanceof LinearLayout line?line:row(index);
                bind(item,index);
                item.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1,dp(54)));
                return item;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,view,position,id) -> commit.accept(indices.get(position)));
        addView(list,new LayoutParams(-1,0,1));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence value,int start,int before,int count) { filter(value.toString()); }
            @Override public void afterTextChanged(Editable value) {}
        });
        search.setOnEditorActionListener((view,action,event) -> {
            if(action!=EditorInfo.IME_ACTION_SEARCH) return false;
            hideKeyboard();
            return true;
        });
        filter("");
    }

    private LinearLayout row(int index) {
        var item=new LinearLayout(getContext());
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(14),0,dp(12),0);
        TextView check=label("✓",22,MUTED);
        check.setGravity(Gravity.CENTER);
        check.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(check,new LayoutParams(dp(25),-1));
        TextView name=label("",16,INK);
        item.addView(name,new LayoutParams(0,-2,1));
        var sparkle=new android.widget.ImageView(getContext());
        sparkle.setImageResource(R.drawable.ic_language_detect);
        sparkle.setColorFilter(MUTED);
        sparkle.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(sparkle,new LayoutParams(dp(21),dp(21)));
        bind(item,index);
        return item;
    }

    private void bind(LinearLayout item,int index) {
        boolean checked=index==selected;
        boolean pinned=source && index==0;
        var check=item.getChildAt(0);
        check.setVisibility(checked?VISIBLE:pinned?INVISIBLE:GONE);
        TextView name=(TextView)item.getChildAt(1);
        name.setPadding((checked || pinned)?dp(8):0,0,0,0);
        name.setText(options.get(index));
        item.getChildAt(2).setVisibility(pinned?VISIBLE:GONE);
        item.setBackground(GlassUi.touch(getContext(),checked?SELECTED:0,0,29));
        item.setSelected(checked);
        item.setContentDescription(options.get(index)+(checked?", selected":""));
    }

    private void filter(String input) {
        indices=LanguageChoices.matching(options,source,input);
        boolean showAuto=auto!=null && LanguageChoices.key(options.get(0)).contains(LanguageChoices.key(input));
        if(auto!=null) auto.setVisibility(showAuto?VISIBLE:GONE);
        section.setText(indices.isEmpty()?(showAuto?"":"No matching languages")
            :input.isBlank()?"All languages":"Matching languages");
        section.setVisibility(indices.isEmpty() && showAuto?GONE:VISIBLE);
        adapter.notifyDataSetChanged();
        list.setSelection(0);
    }

    private void toggleSearch(ScopeIconButton button) {
        if(search.getVisibility()==VISIBLE) {
            hideKeyboard();
            search.clearFocus();
            search.setText("");
            search.setVisibility(INVISIBLE);
            button.setContentDescription("Search languages");
            button.setTooltipText("Search languages");
            return;
        }
        prepareInput.run();
        search.setVisibility(VISIBLE);
        search.requestFocus();
        button.setContentDescription("Close language search");
        button.setTooltipText("Close language search");
        search.post(() -> {
            if(!isAttachedToWindow() || !search.hasFocus()) return;
            var input=getContext().getSystemService(InputMethodManager.class);
            if(input!=null) input.showSoftInput(search,InputMethodManager.SHOW_IMPLICIT);
        });
    }

    void hideKeyboard() {
        var controller=getWindowInsetsController();
        if(controller!=null) controller.hide(WindowInsets.Type.ime());
    }

    void setSafe(Insets safe,int keyboard) {
        setPadding(safe.left,safe.top,safe.right,Math.max(safe.bottom,keyboard));
    }

    private TextView label(String value,int sp,int color) {
        TextView tv=new TextView(getContext());
        tv.setText(value);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }
    private int dp(int value) { return MaterialUi.dp(getContext(),value); }
}
