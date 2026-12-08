package de.stellantisapp;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;

/** Visible press feedback while preserving the status icon's own color. */
final class TouchFeedback {
    static void apply(View view){
        GradientDrawable mask=new GradientDrawable();mask.setColor(Color.WHITE);mask.setCornerRadius(12*view.getResources().getDisplayMetrics().density);
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(0x66ffd500),null,mask));
    }
}
