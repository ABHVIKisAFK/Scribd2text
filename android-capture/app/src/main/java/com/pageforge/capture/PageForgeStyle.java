package com.pageforge.capture;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.view.View;

final class PageForgeStyle {
    private PageForgeStyle() {}
    static boolean dark(Context c) {
        return c.getSharedPreferences("pageforge", Context.MODE_PRIVATE).getBoolean("dark_mode", false);
    }
    static int background(Context c) { return dark(c) ? Color.rgb(25,25,27) : Color.rgb(255,248,242); }
    static int surface(Context c) { return dark(c) ? Color.rgb(38,38,41) : Color.WHITE; }
    static int primaryText(Context c) { return dark(c) ? Color.rgb(245,240,235) : Color.rgb(48,37,29); }
    static int mutedText(Context c) { return dark(c) ? Color.rgb(190,180,170) : Color.rgb(126,108,94); }
    static int stroke(Context c) { return dark(c) ? Color.rgb(65,58,53) : Color.rgb(242,228,216); }
    static String fontFamily(Context c) {
        return c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("font_family","hubhead");
    }
    static Typeface typeface(Context c, int style) {
        String family=fontFamily(c);
        if ("hubhead".equals(family)) {
            try { return Typeface.create(Typeface.createFromAsset(c.getAssets(), "fonts/hubhead.otf"), style); }
            catch (RuntimeException missing) { return Typeface.create("sans-serif", style); }
        }
        return Typeface.create(family,style);
    }
    static String fontFamilyLabel(Context c) {
        String family=fontFamily(c);
        if ("hubhead".equals(family)) return "Hubhead";
        if ("serif".equals(family)) return "Serif";
        if ("monospace".equals(family)) return "Monospace";
        return "Sans";
    }
    static void cycleFontFamily(Context c) {
        String current=fontFamily(c);
        String next="hubhead".equals(current)?"sans-serif":"sans-serif".equals(current)?"serif":"hubhead";
        c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).edit().putString("font_family",next).apply();
    }
    static int font(Context c, int base) {
        float scale=c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getFloat("font_scale",1.0f);
        return Math.round(base*Math.max(0.85f,Math.min(1.3f,scale)));
    }
    static void applyBars(Activity a) {
        int bg=background(a);
        a.getWindow().setStatusBarColor(bg);
        a.getWindow().setNavigationBarColor(bg);
        int flags=dark(a)?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        a.getWindow().getDecorView().setSystemUiVisibility(flags);
    }
}
