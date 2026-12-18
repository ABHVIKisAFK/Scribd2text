package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.os.ParcelFileDescriptor;
import android.graphics.pdf.PdfRenderer;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AiReaderActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private LinearLayout messages;
    private EditText question;
    private TextView documentStatus;
    private Button send;
    private String documentText="";
    private boolean busy=false;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        documentText=getSharedPreferences("pageforge",MODE_PRIVATE).getString("last_ocr_text","");
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(16),dp(18),dp(16),dp(14));root.setBackgroundColor(PageForgeStyle.background(this));
        TextView eyebrow=text("PAGEFORGE  /  AI READER",11,0xffe66725,true);root.addView(eyebrow);
        TextView title=text("Ask your document.",27,0xff30251d,true);LinearLayout.LayoutParams tp=wrap();tp.topMargin=dp(7);root.addView(title,tp);
        documentStatus=text(documentText.isEmpty()?"No document loaded. Open a PDF from your device or extract text in OCR.":"Document loaded · "+documentText.length()+" characters",12,0xff7e6c5e,false);
        LinearLayout.LayoutParams dp=wrap();dp.topMargin=dp(5);dp.bottomMargin=dp(6);root.addView(documentStatus,dp);
        TextView privacy=text("Privacy: when you ask a question, extracted page text is sent securely to PageForge AI and Groq. Keep sensitive documents offline.",12,0xff7e6c5e,false);
        LinearLayout.LayoutParams privacyParams=wrap();privacyParams.bottomMargin=dp(10);root.addView(privacy,privacyParams);
        TextView connection=text("AI connection is built in. No URL or key setup is needed in the app.",12,0xff7e6c5e,false);root.addView(connection,withBottom(8));
        Button openPdf=button("Open PDF from device",false);root.addView(openPdf,withBottom(10));openPdf.setOnClickListener(v->pickPdf());
        ScrollView scroll=new ScrollView(this);messages=new LinearLayout(this);messages.setOrientation(1);scroll.addView(messages);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        question=new EditText(this);question.setHint("Ask something about this document…");question.setTextSize(14);question.setMinLines(2);question.setMaxLines(4);question.setGravity(Gravity.TOP);question.setTextColor(PageForgeStyle.primaryText(this));question.setHintTextColor(PageForgeStyle.mutedText(this));question.setBackground(round(PageForgeStyle.surface(this),dp(14)));question.setPadding(dp(13),dp(10),dp(13),dp(10));LinearLayout.LayoutParams qp=wrap();qp.topMargin=dp(10);root.addView(question,qp);
        send=button("Ask Groq",true);LinearLayout.LayoutParams bp=wrap();bp.topMargin=dp(8);root.addView(send,bp);send.setOnClickListener(v->submit());
        addMessage("PageForge","Answers are based on the text extracted in the OCR tab. Page references are included when available.");
        send.setEnabled(!documentText.isEmpty());
        setContentView(root);
    }

    private void pickPdf(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/pdf");intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(intent,8401);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=8401||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
        android.net.Uri uri=data.getData();try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        send.setEnabled(false);documentStatus.setText("Reading PDF pages…");
        worker.execute(()->{TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);StringBuilder extracted=new StringBuilder();try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r");PdfRenderer pdf=fd==null?null:new PdfRenderer(fd)){if(pdf==null)throw new IllegalStateException("Could not open this PDF.");int total=Math.min(pdf.getPageCount(),40);for(int i=0;i<total;i++){try(PdfRenderer.Page page=pdf.openPage(i)){float scale=Math.min(2.0f,160f/72f);Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);bitmap.eraseColor(Color.WHITE);page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);String text=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0))).getText();bitmap.recycle();extracted.append("[Page ").append(i+1).append("]\\n").append(text).append("\\n\\n");final int progress=i+1;main.post(()->documentStatus.setText("Reading page "+progress+" of "+total+"…"));}}if(pdf.getPageCount()>40)extracted.append("[Only the first 40 pages were imported.]");String loaded=extracted.toString().trim();if(loaded.isEmpty())throw new IllegalStateException("No readable text was found in this PDF.");documentText=loaded;getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",loaded).apply();main.post(()->{documentStatus.setText("PDF loaded · "+loaded.length()+" characters");send.setEnabled(true);addMessage("PageForge","PDF imported directly from your device. Ask a question about it.");});}catch(Exception error){main.post(()->{documentStatus.setText("PDF import failed: "+(error.getMessage()==null?"Unknown error":error.getMessage()));send.setEnabled(!documentText.isEmpty());});}finally{recognizer.close();}});
    }

    private void submit(){
        if(busy)return;
        String q=question.getText().toString().trim();
        
        if(documentText.isEmpty()){Toast.makeText(this,"Import a document in OCR first.",Toast.LENGTH_SHORT).show();return;}
        if(q.isEmpty()){question.setError("Enter a question");return;}
        String context=selectRelevantPages(documentText,q,22000);
        addMessage("You",q);question.setText("");addMessage("PageForge","Thinking…");
        busy=true;send.setEnabled(false);send.setText("Connecting…");
        worker.execute(()->{
            String answer;
            try{answer=request(PageForgeApi.CHAT_URL,q,context);}
            catch(Exception e){answer="Request failed: "+(e.getMessage()==null?"Check your internet connection and PageForge AI service.":e.getMessage());}
            final String finalAnswer=answer;
            main.post(()->{int last=messages.getChildCount()-1;if(last>=0)messages.removeViewAt(last);addMessage("Groq",finalAnswer);busy=false;send.setEnabled(true);send.setText("Ask Groq");});
        });
    }

    private String request(String url,String q,String context)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setRequestMethod("POST");c.setConnectTimeout(15000);c.setReadTimeout(45000);c.setDoOutput(true);
        c.setRequestProperty("Content-Type","application/json; charset=utf-8");
        JSONObject body=new JSONObject();body.put("question",q);body.put("documentText",context);
        try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
        int code=c.getResponseCode();InputStream stream=code>=200&&code<300?c.getInputStream():c.getErrorStream();
        StringBuilder raw=new StringBuilder();try(BufferedReader r=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=r.readLine())!=null)raw.append(line);}
        JSONObject data=new JSONObject(raw.toString());
        if(code<200||code>=300)throw new Exception(data.optString("error","AI service error ("+code+")"));
        c.disconnect();return data.optString("answer","No answer returned.");
    }

    private String selectRelevantPages(String text,String question,int max){
        String[] pages=text.split("(?=\\[Page \\d+\\])");
        String[] words=question.toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}\\p{N}]+");
        java.util.ArrayList<String> ranked=new java.util.ArrayList<>();
        java.util.ArrayList<Integer> scores=new java.util.ArrayList<>();
        for(String page:pages){String lower=page.toLowerCase(java.util.Locale.ROOT);int score=0;for(String word:words)if(word.length()>2&&lower.contains(word))score++;ranked.add(page);scores.add(score);}
        java.util.ArrayList<Integer> order=new java.util.ArrayList<>();for(int i=0;i<ranked.size();i++)order.add(i);
        java.util.Collections.sort(order,(a,b)->Integer.compare(scores.get(b),scores.get(a)));
        StringBuilder out=new StringBuilder();
        for(int index:order){String page=ranked.get(index);if(out.length()+page.length()>max)continue;if(out.length()>0)out.append("\n");out.append(page);}
        return out.length()==0?text.substring(0,Math.min(max,text.length())):out.toString();
    }

    private void addMessage(String who,String value){LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(13),dp(11),dp(13),dp(11));card.setBackground(round(PageForgeStyle.surface(this),dp(15)));TextView name=text(who,11,0xffe66725,true);card.addView(name,wrap());TextView body=text(value,14,0xff30251d,false);LinearLayout.LayoutParams p=wrap();p.topMargin=dp(5);card.addView(body,p);LinearLayout.LayoutParams cp=wrap();cp.bottomMargin=dp(9);messages.addView(card,cp);}
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(PageForgeStyle.font(this,14));b.setTextColor(primary?Color.WHITE:0xffb14d1d);b.setBackground(round(primary?0xffe65b1f:0xffffead9,dp(14)));return b;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(PageForgeStyle.font(this,size));t.setTextColor(color==0xff30251d?PageForgeStyle.primaryText(this):color==0xff7e6c5e?PageForgeStyle.mutedText(this):color);t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));t.setLineSpacing(dp(3),1f);return t;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;}
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private LinearLayout.LayoutParams withBottom(int n){LinearLayout.LayoutParams p=wrap();p.bottomMargin=dp(n);return p;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
}