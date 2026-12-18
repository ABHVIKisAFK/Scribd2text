package com.pageforge.capture;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int ACCENT = Color.rgb(230,103,37);
    private int bg(){return darkMode()?Color.rgb(25,25,27):Color.rgb(255,248,242);}
    private int surface(){return darkMode()?Color.rgb(38,38,41):Color.WHITE;}
    private int textColor(){return darkMode()?Color.rgb(245,240,235):Color.rgb(48,37,29);}
    private int mutedColor(){return darkMode()?Color.rgb(190,180,170):Color.rgb(126,108,94);}
    private boolean darkMode(){return getSharedPreferences("pageforge",MODE_PRIVATE).getBoolean("dark_mode",false);}
    private float fontScale(){return getSharedPreferences("pageforge",MODE_PRIVATE).getFloat("font_scale",1.0f);}
    private int font(int base){return Math.round(base*fontScale());}
    private LinearLayout root, content, nav;
    private CheckBox authorizationCheck;
    private TextView statusText;
    private int selectedTab = 0;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(bg());
        getWindow().setNavigationBarColor(bg());
        getWindow().getDecorView().setSystemUiVisibility(darkMode()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg());
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content);
        nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setPadding(dp(8),dp(8),dp(8),dp(8));
        nav.setBackgroundColor(surface());
        root.addView(nav,new LinearLayout.LayoutParams(-1,dp(58)));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        setContentView(root);
        if(state!=null) selectedTab=state.getInt("selected_tab",0);
        showTab(selectedTab);
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("selected_tab",selectedTab);
        super.onSaveInstanceState(outState);
    }

    private void showTab(int tab) {
        selectedTab=tab;
        content.removeAllViews();
        content.setPadding(dp(20),dp(24),dp(20),dp(24));
        switch(tab) {
            case 0: buildHome(); break;
            case 1: buildCapture(); break;
            case 2: buildOcr(); break;
            case 3: buildAi(); break;
            case 4: buildSettings(); break;
        }
        buildNav();
    }

    private void buildHome() {
        TextView title=new TextView(this);
        title.setText("PageForge");
        title.setTextSize(font(31));
        title.setTextColor(textColor());
        title.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams=params(12,10);
        titleParams.gravity=Gravity.CENTER_HORIZONTAL;
        content.addView(title,titleParams);

        TextView subtitle=body("Your document workspace");
        subtitle.setGravity(Gravity.CENTER);
        content.addView(subtitle,params(0,26));

        addCard("PDF VIEWER", "Open a PDF stored on your device and read it inside PageForge.", "Open PDF viewer", () -> startActivity(new Intent(this,PdfViewerActivity.class)));
        addCard("EXTRACTION MODE", "Capture pages from a viewer you can access normally, or use a saved scroll profile.", "Open extraction mode", () -> showTab(1));
    }

    private void buildCapture() {
        addEyebrow("WORKSPACE  /  CAPTURE");
        addTitle("Viewer capture");
        addBody("Use the built-in scrolling controls with a document you are authorised to reproduce. Map a swipe once, then choose Default or My mapped scroll each time you extract.");
        LinearLayout c=card();
        c.addView(label("PERMISSION CHECK"));
        authorizationCheck=new CheckBox(this);
        authorizationCheck.setText("I own this document or have permission to capture and reproduce it.");
        authorizationCheck.setTextColor(textColor()); authorizationCheck.setTextSize(font(14));
        authorizationCheck.setButtonTintList(ColorStateList.valueOf(ACCENT));
        c.addView(authorizationCheck);
        content.addView(c,params(0,14));
        addCard("SCROLL MAPPER","Record and save a custom swipe pattern. You can choose it before each extraction.","Open scroll mapper",()->startActivity(new Intent(this,GestureRecorderActivity.class)));
        addCard("AUTO-SCROLL ACCESS","Enable PageForge's accessibility service for automatic scrolling.","Accessibility settings",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addCard("FLOATING CONTROLS","Enable the extraction controls after confirming permission.","Enable extraction tool",()->enablePill());
        statusText=body("Capture status and permission guidance will appear here.");
        content.addView(statusText,params(0,12));
    }

    private void buildOcr() {
        addEyebrow("WORKSPACE  /  OCR");
        addTitle("Extract readable text.");
        addBody("Import a PDF or image. PageForge uses Groq vision OCR for handwriting and difficult scans when connected, with on-device OCR as a fallback.");
        addCard("OCR DOCUMENTS", "Recognise printed text in PDF pages and images. Handwriting may need manual correction.", "Open OCR workspace", () -> startActivity(new Intent(this,OcrActivity.class)));
        addCard("PDF CONVERTER", "The original page-to-image converter remains available.", "Open converter", () -> startActivity(new Intent(this,PdfSnapPageActivity.class)));
    }

    private void buildAi() {
        addEyebrow("WORKSPACE  /  AI READER");
        addTitle("Ask your document.");
        addBody("Use Groq to ask questions about text extracted in the OCR workspace. Answers are grounded in the selected document excerpts.");
        addCard("GROQ AI", "PageForge connects to its hosted AI service automatically. The Groq API key stays on the server, never inside the APK.", "Open AI Reader", () -> startActivity(new Intent(this,AiReaderActivity.class)));
    }

    private void buildConvert() {
        addEyebrow("WORKSPACE  /  CONVERT");
        addTitle("PDF snap-page");
        addBody("Import a PDF stored on your device. Render pages as images and optionally rebuild them into a visual PDF.");
        addCard("LOCAL PDF","Choose a file, set image resolution and quality, then export the pages.","Choose a PDF",()->startActivity(new Intent(this,PdfSnapPageActivity.class)));
        addCard("NO VIEWER REQUIRED","This workflow works independently from viewer capture and its scrolling permissions.","Open converter",()->startActivity(new Intent(this,PdfSnapPageActivity.class)));
    }

    private void buildFiles() {
        addEyebrow("WORKSPACE  /  LIBRARY");
        addTitle("Saved files");
        addBody("Your captures and converted documents, organised in one place.");
        addCard("PAGEFORGE LIBRARY","Browse images and finished PDFs saved by PageForge.","Open library",()->startActivity(new Intent(this,SavedFilesActivity.class)));
    }

    private void buildSettings() {
        addEyebrow("PAGEFORGE  /  SETTINGS");
        addTitle("Preferences");
        addBody("Manage the permissions, appearance and behaviour used by PageForge.");
        addCard("APPEARANCE", "Switch between the warm light theme and a low-glare dark theme.", darkMode()?"Use light theme":"Use dark theme", () -> {
            getSharedPreferences("pageforge",MODE_PRIVATE).edit().putBoolean("dark_mode",!darkMode()).apply();
            recreate();
        });
        addCard("FONT FAMILY", "Current font: "+PageForgeStyle.fontFamilyLabel(this)+". Cycle between sans, serif and monospace.", "Change font", () -> { PageForgeStyle.cycleFontFamily(this); recreate(); });
        LinearLayout fontCard=card();
        fontCard.addView(label("TEXT SIZE"));
        TextView sizeValue=body("Text scale: "+Math.round(fontScale()*100)+"%");
        fontCard.addView(sizeValue,params(0,8));
        SeekBar sizeSlider=new SeekBar(this);
        sizeSlider.setMax(80); sizeSlider.setProgress(Math.max(0,Math.min(80,Math.round((fontScale()-0.8f)*100))));
        sizeSlider.setProgressTintList(ColorStateList.valueOf(ACCENT));
        sizeSlider.setThumbTintList(ColorStateList.valueOf(ACCENT));
        fontCard.addView(sizeSlider,new LinearLayout.LayoutParams(-1,dp(42)));
        sizeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar seekBar,int progress,boolean fromUser){float scale=0.8f+progress/100f;sizeValue.setText("Text scale: "+Math.round(scale*100)+"%");if(fromUser)getSharedPreferences("pageforge",MODE_PRIVATE).edit().putFloat("font_scale",scale).apply();}
            public void onStartTrackingTouch(SeekBar seekBar){}
            public void onStopTrackingTouch(SeekBar seekBar){recreate();}
        });
        content.addView(fontCard,params(0,14));
        addCard("RESET DISPLAY", "Return the app to its default font size and light appearance.", "Reset appearance", () -> {
            getSharedPreferences("pageforge",MODE_PRIVATE).edit().putBoolean("dark_mode",false).putFloat("font_scale",1.0f).putString("font_family","hubhead").apply();
            recreate();
        });
        addCard("ACCESSIBILITY","Enable or disable the auto-scroll service in Android settings.","Accessibility settings",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addCard("DISPLAY OVER OTHER APPS","Required for the floating capture controls.","Overlay permission",()->{
            Intent i=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName()));
            startActivity(i);
        });
        addCard("AI CONNECTION", "Open the AI document assistant. Its secure connection is built in.", "Configure AI", () -> startActivity(new Intent(this,AiReaderActivity.class)));
        addCard("GITHUB", "View the PageForge source code and release notes.", "Open repository", () -> { Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/ABHVIKisAFK/PageForge")); startActivity(i); });
        addBody("Captured pages are saved in Pictures/PageForge/Captures. Finished PDFs go to Documents/PageForge.");
    }

    private void buildNav() {
        nav.removeAllViews();
        String[] labels={"Home","Capture","OCR","AI","Settings"};
        for(int i=0;i<labels.length;i++) {
            final int target=i;
            TextView item=new TextView(this);
            item.setText(labels[i]);
            item.setTextSize(font(11));
            item.setGravity(Gravity.CENTER);
            item.setTypeface(PageForgeStyle.typeface(this,i==selectedTab?Typeface.BOLD:Typeface.NORMAL));
            item.setTextColor(i==selectedTab?ACCENT:mutedColor());
            item.setBackground(round(i==selectedTab?(darkMode()?Color.rgb(75,48,35):Color.rgb(255,239,226)):Color.TRANSPARENT,dp(13)));
            item.setOnClickListener(v->showTab(target));
            nav.addView(item,new LinearLayout.LayoutParams(0,-1,1f));
        }
    }

    private void addEyebrow(String s){ TextView v=label(s); v.setLetterSpacing(.08f); content.addView(v); }
    private void addTitle(String s){ TextView v=new TextView(this); v.setText(s); v.setTextSize(font(29)); v.setTextColor(textColor()); v.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD)); v.setLineSpacing(0,.98f); LinearLayout.LayoutParams p=params(0,8); content.addView(v,p); }
    private void addBody(String s){ TextView v=body(s); content.addView(v,params(0,16)); }
    private TextView label(String s){ TextView v=new TextView(this); v.setText(s); v.setTextSize(font(11)); v.setTextColor(ACCENT); v.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD)); return v; }
    private TextView body(String s){ TextView v=new TextView(this); v.setText(s); v.setTextSize(font(14)); v.setTextColor(mutedColor()); v.setLineSpacing(dp(3),1f); return v; }

    private void addCard(String heading,String detail,String action,Runnable click) {
        LinearLayout c=card(); c.addView(label(heading));
        TextView d=body(detail); c.addView(d,params(0,12));
        Button b=new Button(this); b.setText(action+"  →"); b.setAllCaps(false); b.setTextSize(font(14)); b.setTextColor(Color.WHITE);
        b.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD)); b.setBackground(round(Color.rgb(226,91,31),dp(14)));
        b.setOnClickListener(v->click.run()); c.addView(b,new LinearLayout.LayoutParams(-1,dp(48)));
        content.addView(c,params(0,14));
    }

    private LinearLayout card(){ LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(17),dp(17),dp(17),dp(17)); c.setBackground(round(surface(),dp(18))); return c; }
    private GradientDrawable round(int color,int radius){ GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); d.setStroke(dp(1),darkMode()?Color.rgb(65,58,53):Color.rgb(245,232,220)); return d; }
    private LinearLayout.LayoutParams params(int top,int bottom){ LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.topMargin=dp(top); p.bottomMargin=dp(bottom); return p; }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}

    private void enablePill() {
        if(authorizationCheck==null || !authorizationCheck.isChecked()) {
            Toast.makeText(this,"Confirm that you have permission to reproduce this document.",Toast.LENGTH_LONG).show(); return;
        }
        getSharedPreferences("pageforge",MODE_PRIVATE).edit().putBoolean("authorized_use_confirmed",true).apply();
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},4202); return;
        }
        if(!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))); return;
        }
        Intent service=new Intent(this,PillService.class);
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) startForegroundService(service); else startService(service);
        Toast.makeText(this,"PageForge capture controls enabled",Toast.LENGTH_SHORT).show();
    }
}
