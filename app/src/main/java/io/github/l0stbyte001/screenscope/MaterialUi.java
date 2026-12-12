package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textview.MaterialTextView;
import com.google.android.material.R;

final class MaterialUi {
    private MaterialUi() {}
    static int dp(Context c,int n) { return Math.round(n*c.getResources().getDisplayMetrics().density); }
    static int color(Context c,int attr) { return MaterialColors.getColor(c,attr,"ScreenScope"); }
    static MaterialButton button(Context c,String label,boolean filled) {
        MaterialButton b=new MaterialButton(c,null,filled?R.attr.materialButtonStyle:R.attr.materialButtonOutlinedStyle);
        b.setText(label); b.setAllCaps(false);
        return b;
    }
    static AlertDialog confirmation(Context c,String title,String detail,String approve,Runnable approved) {
        var dialog=new MaterialAlertDialogBuilder(c)
            .setTitle(title).setMessage(detail).setNegativeButton("Cancel",null)
            .setPositiveButton(approve,(d,which) -> approved.run()).create();
        dialog.setOnShowListener(ignored -> {
            int ink=color(dialog.getContext(),R.attr.colorOnSurface);
            for(int which : new int[]{DialogInterface.BUTTON_NEGATIVE,DialogInterface.BUTTON_POSITIVE}) {
                var button=dialog.getButton(which);
                button.setAllCaps(false);
                button.setTextColor(ink);
                button.setMinimumHeight(dp(c,48));
                if(which==DialogInterface.BUTTON_POSITIVE) button.setTypeface(button.getTypeface(),Typeface.BOLD);
            }
        });
        return dialog;
    }
    static TextView text(Context c,String value,int size,int colorAttr) {
        TextView t=new MaterialTextView(c);
        t.setText(value); t.setTextSize(size); t.setTextColor(color(c,colorAttr)); return t;
    }
    static LinearLayout page(Context c) {
        LinearLayout l=new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(color(c,R.attr.colorSurface));
        inset(l,20,12,20,16);
        return l;
    }
    static void inset(View root,int left,int top,int right,int bottom) {
        Context c=root.getContext();
        root.setOnApplyWindowInsetsListener((v,insets) -> {
            var b=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(dp(c,left)+b.left,dp(c,top)+b.top,dp(c,right)+b.right,dp(c,bottom)+b.bottom);
            return insets;
        });
        root.setPadding(dp(c,left),dp(c,top),dp(c,right),dp(c,bottom));
    }
}
