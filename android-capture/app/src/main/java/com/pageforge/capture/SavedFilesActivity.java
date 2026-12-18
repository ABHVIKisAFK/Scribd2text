package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class SavedFilesActivity extends Activity {
    private static final int BG=Color.rgb(255,248,242), SURFACE=Color.WHITE,
            ALT=Color.rgb(245,231,218), TEXT=Color.rgb(48,37,29),
            MUTED=Color.rgb(126,108,94), ACCENT=Color.rgb(230,103,37);
    private LinearLayout fileList, tabs;
    private TextView summary, pdfTab, photoTab;
    private View pdfIndicator, photoIndicator;
    private int selectedTab=0;
    private List<Entry> pdfs=new ArrayList<>(), photos=new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PageForgeStyle.background(this));

        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(22),dp(24),dp(22),dp(12));
        TextView eyebrow=text("YOUR DOCUMENT SPACE",11,ACCENT,true);
        eyebrow.setLetterSpacing(.08f);
        header.addView(eyebrow);
        TextView title=text("Your library",29,TEXT,true);
        LinearLayout.LayoutParams tp=wrap(); tp.topMargin=dp(9);
        header.addView(title,tp);
        summary=text("Everything you have captured, together.",13,MUTED,false);
        LinearLayout.LayoutParams sp=wrap(); sp.topMargin=dp(5);
        header.addView(summary,sp);
        Button refresh=actionButton("Refresh");
        LinearLayout.LayoutParams rp=wrap(); rp.topMargin=dp(12);
        header.addView(refresh,rp);
        refresh.setOnClickListener(v->loadFiles());
        root.addView(header,wrap());

        tabs=new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(22),0,dp(22),0);
        tabs.addView(makeTab("PDFs",0),new LinearLayout.LayoutParams(0,dp(49),1f));
        tabs.addView(makeTab("Photos",1),new LinearLayout.LayoutParams(0,dp(49),1f));
        root.addView(tabs,wrap());

        ViewGroup divider=new ViewGroup(this) {
            @Override protected void onMeasure(int w,int h) {
                setMeasuredDimension(MeasureSpec.getSize(w),dp(1));
            }
            @Override protected void onLayout(boolean c,int l,int t,int r,int b) {}
        };
        divider.setBackgroundColor(PageForgeStyle.stroke(this));
        root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));

        ScrollView scroll=new ScrollView(this);
        fileList=new LinearLayout(this);
        fileList.setOrientation(LinearLayout.VERTICAL);
        fileList.setPadding(dp(22),dp(20),dp(22),dp(28));
        scroll.addView(fileList);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        setContentView(root);
        loadFiles();
    }

    @Override protected void onResume() { super.onResume(); loadFiles(); }

    private LinearLayout makeTab(String label,int index) {
        LinearLayout cell=new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        TextView tab=text(label,14,MUTED,true);
        tab.setGravity(Gravity.CENTER);
        cell.addView(tab,new LinearLayout.LayoutParams(-1,dp(46)));
        View indicator=new View(this);
        indicator.setBackgroundColor(Color.TRANSPARENT);
        cell.addView(indicator,new LinearLayout.LayoutParams(-1,dp(3)));
        if(index==0) { pdfTab=tab; pdfIndicator=indicator; }
        else { photoTab=tab; photoIndicator=indicator; }
        cell.setOnClickListener(v->{ selectedTab=index; renderTabs(); renderList(); });
        return cell;
    }

    private void renderTabs() {
        pdfTab.setText("PDFs  ·  "+pdfs.size());
        photoTab.setText("Photos  ·  "+photos.size());
        pdfTab.setTextColor(selectedTab==0?PageForgeStyle.primaryText(this):PageForgeStyle.mutedText(this));
        photoTab.setTextColor(selectedTab==1?PageForgeStyle.primaryText(this):PageForgeStyle.mutedText(this));
        pdfIndicator.setBackgroundColor(selectedTab==0?ACCENT:Color.TRANSPARENT);
        photoIndicator.setBackgroundColor(selectedTab==1?ACCENT:Color.TRANSPARENT);
    }

    private void loadFiles() {
        if(fileList==null) return;
        pdfs=query(MediaStore.Files.getContentUri("external"),
                MediaStore.MediaColumns.MIME_TYPE+"=? AND "+MediaStore.MediaColumns.RELATIVE_PATH+" LIKE ?",
                new String[]{"application/pdf","Documents/PageForge/%"});
        photos=query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Images.Media.MIME_TYPE+" LIKE ? AND "+MediaStore.MediaColumns.RELATIVE_PATH+" LIKE ?",
                new String[]{"image/%","Pictures/PageForge/%"});
        summary.setText(pdfs.size()+" PDFs  ·  "+photos.size()+" captured photos");
        renderTabs();
        renderList();
    }

    private void renderList() {
        fileList.removeAllViews();
        List<Entry> entries=selectedTab==0?pdfs:photos;
        String heading=selectedTab==0?"PDF DOCUMENTS":"CAPTURED PHOTOS";
        TextView label=text(heading.equals("PDF DOCUMENTS")?"DOCUMENTS":"PAGE IMAGES",11,ACCENT,true);
        label.setLetterSpacing(.1f);
        LinearLayout.LayoutParams lp=wrap(); lp.bottomMargin=dp(12);
        fileList.addView(label,lp);
        if(entries.isEmpty()) {
            LinearLayout empty=card();
            TextView message=text(selectedTab==0
                    ?"No PDFs saved yet. Finish a capture session or create a visual PDF from the converter."
                    :"No page images saved yet. Capture a viewer or convert a local PDF into images.",
                    14,MUTED,false);
            message.setLineSpacing(dp(4),1f);
            empty.addView(message,wrap());
            fileList.addView(empty,wrap());
            return;
        }
        for(Entry entry:entries) addFileCard(entry);
    }

    private List<Entry> query(Uri collection,String selection,String[] args) {
        List<Entry> result=new ArrayList<>();
        String[] projection={MediaStore.MediaColumns._ID,MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,MediaStore.MediaColumns.DATE_ADDED};
        try(Cursor cursor=getContentResolver().query(collection,projection,selection,args,
                MediaStore.MediaColumns.DATE_ADDED+" DESC")) {
            if(cursor==null) return result;
            int id=cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
            int name=cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
            int size=cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
            int date=cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED);
            while(cursor.moveToNext()) {
                Uri uri=Uri.withAppendedPath(collection,Long.toString(cursor.getLong(id)));
                result.add(new Entry(uri,cursor.getString(name),cursor.getLong(size),cursor.getLong(date)));
            }
        } catch(Exception e) {
            Toast.makeText(this,"Couldn't load files: "+e.getMessage(),Toast.LENGTH_LONG).show();
        }
        return result;
    }

    private void addFileCard(Entry e) {
        LinearLayout box=card();
        TextView name=text(e.name,14,TEXT,true); name.setMaxLines(2);
        box.addView(name,wrap());
        String meta=formatSize(e.size)+"  ·  "+DateFormat.getDateTimeInstance(
                DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(e.date*1000L));
        LinearLayout.LayoutParams mp=wrap(); mp.topMargin=dp(5);
        box.addView(text(meta,11,MUTED,false),mp);
        LinearLayout actions=new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL); actions.setGravity(Gravity.END);
        Button open=actionButton("Open"), share=actionButton("Share");
        LinearLayout.LayoutParams ap=wrap(); ap.leftMargin=dp(8); actions.addView(open,ap);
        LinearLayout.LayoutParams shp=wrap(); shp.leftMargin=dp(8); actions.addView(share,shp);
        LinearLayout.LayoutParams actp=wrap(); actp.topMargin=dp(10);
        box.addView(actions,actp);
        open.setOnClickListener(v->openFile(e));
        share.setOnClickListener(v->shareFile(e));
        LinearLayout.LayoutParams bp=wrap(); bp.bottomMargin=dp(10);
        fileList.addView(box,bp);
    }

    private String mime(Entry e) {
        String lower = e.name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".pdf")) return "application/pdf";
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") ? "image/jpeg" : "image/png";
    }
    private void openFile(Entry e) {
        Intent i=new Intent(Intent.ACTION_VIEW); i.setDataAndType(e.uri,mime(e));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(i); }
        catch(Exception ex) { Toast.makeText(this,"No compatible app found to open this file.",Toast.LENGTH_LONG).show(); }
    }
    private void shareFile(Entry e) {
        Intent i=new Intent(Intent.ACTION_SEND); i.setType(mime(e));
        i.putExtra(Intent.EXTRA_STREAM,e.uri); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i,"Share "+e.name));
    }
    private Button actionButton(String value) {
        Button b=new Button(this); b.setText(value); b.setAllCaps(false); b.setTextSize(PageForgeStyle.font(this,12));
        b.setTextColor(PageForgeStyle.primaryText(this)); b.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD));
        b.setBackground(gradientRound(new int[]{Color.rgb(255,239,226),Color.rgb(255,226,203)},dp(13))); return b;
    }
    private LinearLayout card() {
        LinearLayout b=new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(dp(17),dp(16),dp(17),dp(15));
        GradientDrawable surface=gradientRound(new int[]{Color.WHITE,Color.rgb(255,252,249)},dp(17));
        surface.setStroke(dp(1),Color.rgb(245,232,220));
        b.setBackground(surface);
        return b;
    }
    private TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(value); t.setTextSize(PageForgeStyle.font(this,size)); t.setTextColor(color==TEXT?PageForgeStyle.primaryText(this):color==MUTED?PageForgeStyle.mutedText(this):color);
        t.setTypeface(PageForgeStyle.typeface(this,bold?Typeface.BOLD:Typeface.NORMAL)); return t;
    }
    private Typeface appFont(boolean bold) {
        try {
            return Typeface.create(Typeface.createFromAsset(getAssets(),"fonts/hubhead.otf"),
                    bold ? Typeface.BOLD : Typeface.NORMAL);
        } catch (RuntimeException missingFont) {
            return Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL);
        }
    }
    private GradientDrawable gradient(int[] colors) { return new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors); }
    private GradientDrawable gradientRound(int[] colors,int radius) { GradientDrawable d=gradient(colors); d.setCornerRadius(radius); return d; }
    private GradientDrawable roundRect(int color,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d;
    }
    private String formatSize(long bytes) {
        if(bytes<1024) return bytes+" B";
        if(bytes<1024*1024) return String.format(java.util.Locale.US,"%.1f KB",bytes/1024f);
        return String.format(java.util.Locale.US,"%.1f MB",bytes/(1024f*1024f));
    }
    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
    }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private static class Entry {
        final Uri uri; final String name; final long size,date;
        Entry(Uri u,String n,long s,long d) { uri=u; name=n; size=s; date=d; }
    }
}