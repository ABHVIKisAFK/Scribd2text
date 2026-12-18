package com.pageforge.capture;

import android.app.Activity;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.content.SharedPreferences;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.Locale;

public class GestureRecorderActivity extends Activity {
    private static final int BG=Color.rgb(255,248,242), ACCENT=Color.rgb(230,103,37), TEXT=Color.rgb(48,37,29), MUTED=Color.rgb(126,108,94);
    private GesturePad pad;
    private TextView info;
    private Button recordButton, saveButton;
    private long recordedDuration=0;
    private boolean hasRecording=false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(20),dp(22),dp(20),dp(20)); root.setBackgroundColor(PageForgeStyle.background(this));
        TextView eyebrow=text("PAGEFORGE  /  GESTURE LAB",11,ACCENT,true); root.addView(eyebrow);
        TextView title=text("Record your swipe",27,TEXT,true); LinearLayout.LayoutParams tp=lp(); tp.topMargin=dp(8); root.addView(title,tp);
        TextView description=text("Use this separate test pad to make a natural swipe. Your document is not opened or touched while recording.",14,MUTED,false);
        LinearLayout.LayoutParams dp=lp(); dp.topMargin=dp(7); dp.bottomMargin=dp(16); root.addView(description,dp);
        pad=new GesturePad(); LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,0,1f); pp.bottomMargin=dp(14); root.addView(pad,pp);
        info=text("Ready. Tap Record, then swipe once inside the pad.",13,MUTED,false); root.addView(info,lp());
        recordButton=button("Start recording"); LinearLayout.LayoutParams bp=lp(); bp.topMargin=dp(14); root.addView(recordButton,bp);
        recordButton.setOnClickListener(v->{ if(pad.recording){pad.stopRecording();}else{pad.startRecording();} updateState(); });
        Button replay=button("Preview recorded swipe"); LinearLayout.LayoutParams rp=lp(); rp.topMargin=dp(9); root.addView(replay,rp);
        replay.setOnClickListener(v->{ if(!hasRecording){toast("Record a swipe first.");return;} pad.preview(); });
        saveButton=button("Save as auto-scroll gesture"); LinearLayout.LayoutParams sp=lp(); sp.topMargin=dp(9); root.addView(saveButton,sp);
        saveButton.setOnClickListener(v->saveGesture());
        Button reset=button("Reset to default"); LinearLayout.LayoutParams zp=lp(); zp.topMargin=dp(9); root.addView(reset,zp);
        reset.setOnClickListener(v->{getSharedPreferences("pageforge",MODE_PRIVATE).edit().remove("gesture_points").remove("gesture_duration").apply(); hasRecording=false; recordedDuration=0; pad.clear(); updateState(); toast("Default swipe restored.");});
        updateState();
    }

    private void updateState(){
        if(pad.recording){recordButton.setText("Stop recording");info.setText("Recording... lift your finger when the swipe is complete.");}
        else {recordButton.setText(hasRecording?"Record again":"Start recording");saveButton.setEnabled(hasRecording);info.setText(hasRecording?String.format(Locale.US,"Recorded %d points · %d ms. Preview it, then save.",pad.points.size(),recordedDuration):"Ready. Tap Record, then swipe once inside the pad.");}
    }
    private void saveGesture(){
        if(!hasRecording || pad.points.size()<2){toast("Record a swipe with at least two points.");return;}
        StringBuilder encoded=new StringBuilder();
        for(float[] p:pad.points){if(encoded.length()>0)encoded.append(";");encoded.append(String.format(Locale.US,"%.5f,%.5f",p[0],p[1]));}
        SharedPreferences prefs=getSharedPreferences("pageforge",MODE_PRIVATE);
        prefs.edit().putString("gesture_points",encoded.toString()).putLong("gesture_duration",recordedDuration).apply();
        toast("Gesture saved. Auto-scroll will use this profile.");
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private Button button(String s){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(PageForgeStyle.font(this,14));b.setTextColor(Color.WHITE);b.setTypeface(PageForgeStyle.typeface(this,1));b.setBackground(round(ACCENT,dp(15)));return b;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color==TEXT?PageForgeStyle.primaryText(this):color==MUTED?PageForgeStyle.mutedText(this):color);t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));return t;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    private LinearLayout.LayoutParams lp(){return new LinearLayout.LayoutParams(-1,-2);}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}

    private class GesturePad extends View {
        final ArrayList<float[]> points=new ArrayList<>();
        final Paint line=new Paint(3), dot=new Paint(3), guide=new Paint(3);
        boolean recording=false;
        long startedAt=0;
        float previewX=-1,previewY=-1;
        GesturePad(){
            super(GestureRecorderActivity.this);
            setBackground(round(PageForgeStyle.surface(GestureRecorderActivity.this),dp(20)));
            line.setColor(ACCENT);line.setStrokeWidth(dp(5));line.setStyle(Paint.Style.STROKE);line.setStrokeCap(Paint.Cap.ROUND);line.setStrokeJoin(Paint.Join.ROUND);
            dot.setColor(ACCENT);guide.setColor(PageForgeStyle.stroke(GestureRecorderActivity.this));guide.setStrokeWidth(dp(1));guide.setStyle(Paint.Style.STROKE);
        }
        void startRecording(){points.clear();recording=true;startedAt=android.os.SystemClock.uptimeMillis();previewX=previewY=-1;invalidate();}
        void stopRecording(){recording=false;recordedDuration=Math.max(1,android.os.SystemClock.uptimeMillis()-startedAt);hasRecording=points.size()>1;updateState();invalidate();}
        void clear(){points.clear();recording=false;previewX=previewY=-1;invalidate();}
        @Override public boolean onTouchEvent(MotionEvent e){
            if(!recording)return true;
            float x=Math.max(0,Math.min(1,e.getX()/Math.max(1,getWidth())));
            float y=Math.max(0,Math.min(1,e.getY()/Math.max(1,getHeight())));
            if(e.getAction()==MotionEvent.ACTION_DOWN){points.clear();startedAt=android.os.SystemClock.uptimeMillis();points.add(new float[]{x,y});invalidate();return true;}
            if(e.getAction()==MotionEvent.ACTION_MOVE){for(int i=0;i<e.getHistorySize();i++)addPoint(e.getHistoricalX(i),e.getHistoricalY(i));addPoint(e.getX(),e.getY());invalidate();return true;}
            if(e.getAction()==MotionEvent.ACTION_UP){addPoint(e.getX(),e.getY());stopRecording();return true;}
            return true;
        }
        void addPoint(float x,float y){float nx=Math.max(0,Math.min(1,x/Math.max(1,getWidth()))),ny=Math.max(0,Math.min(1,y/Math.max(1,getHeight())));if(points.isEmpty()||Math.abs(points.get(points.size()-1)[0]-nx)+Math.abs(points.get(points.size()-1)[1]-ny)>.002f)points.add(new float[]{nx,ny});}
        void preview(){
            if(points.size()<2)return;
            ValueAnimator a=ValueAnimator.ofFloat(0,1);a.setDuration(Math.max(250,Math.min(2500,recordedDuration)));a.addUpdateListener(v->{float f=(float)v.getAnimatedValue();int index=Math.min(points.size()-1,(int)(f*(points.size()-1)));float[] p=points.get(index);previewX=p[0]*getWidth();previewY=p[1]*getHeight();invalidate();});a.start();
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float w=getWidth(),h=getHeight();
            c.drawRoundRect(dp(12),dp(12),w-dp(12),h-dp(12),dp(14),dp(14),guide);
            c.drawLine(w*.5f,dp(16),w*.5f,h-dp(16),guide);
            c.drawLine(dp(16),h*.5f,w-dp(16),h*.5f,guide);
            if(points.size()>1){Path p=new Path();p.moveTo(points.get(0)[0]*w,points.get(0)[1]*h);for(int i=1;i<points.size();i++)p.lineTo(points.get(i)[0]*w,points.get(i)[1]*h);c.drawPath(p,line);float[] first=points.get(0),last=points.get(points.size()-1);c.drawCircle(first[0]*w,first[1]*h,dp(7),dot);dot.setColor(Color.rgb(72,145,94));c.drawCircle(last[0]*w,last[1]*h,dp(7),dot);dot.setColor(ACCENT);}
            if(previewX>=0)c.drawCircle(previewX,previewY,dp(9),dot);
            if(points.isEmpty()&&!recording){Paint p=new Paint(3);p.setColor(MUTED);p.setTextSize(dp(14));c.drawText("Swipe here to create a gesture",dp(22),h*.5f,p);}
        }
    }
}
