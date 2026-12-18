package com.pageforge.capture;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PdfSnapPageActivity extends Activity {
    private static final int REQUEST_PDF = 5101;
    private static final int BG = Color.rgb(255, 248, 242);
    private static final int TEXT = Color.rgb(48, 37, 29);
    private static final int MUTED = Color.rgb(126, 108, 94);
    private static final int ACCENT = Color.rgb(230, 103, 37);

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Uri selectedPdf;
    private TextView selectedText, status;
    private Spinner formatSpinner, dpiSpinner;
    private android.widget.SeekBar qualityBar;
    private TextView qualityValue;
    private CheckBox rebuildPdf, permissionCheck;
    private Button renderButton;
    private boolean running;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PageForgeStyle.background(this));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(25), dp(22), dp(30));

        TextView eyebrow = text("PAGEFORGE  /  PDF CONVERTER", 11, ACCENT, true);
        eyebrow.setLetterSpacing(.09f);
        content.addView(eyebrow, wrap());
        TextView title = text("Every page,\none image.", 30, TEXT, true);
        title.setLetterSpacing(-.025f);
        LinearLayout.LayoutParams titleParams = wrap();
        titleParams.topMargin = dp(10);
        content.addView(title, titleParams);
        TextView intro = text("Render a PDF you already have on your device. PageForge keeps page order and orientation, and processes one page at a time.", 14, MUTED, false);
        intro.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams introParams = wrap();
        introParams.topMargin = dp(8);
        introParams.bottomMargin = dp(20);
        content.addView(intro, introParams);

        LinearLayout sourceCard = card();
        sourceCard.addView(label("01  ·  SOURCE PDF"), wrap());
        Button choose = button("Choose a PDF", false);
        LinearLayout.LayoutParams chooseParams = wrap();
        chooseParams.topMargin = dp(12);
        sourceCard.addView(choose, chooseParams);
        selectedText = text("No PDF selected yet.", 13, MUTED, false);
        LinearLayout.LayoutParams selectedParams = wrap();
        selectedParams.topMargin = dp(9);
        sourceCard.addView(selectedText, selectedParams);
        choose.setOnClickListener(v -> choosePdf());
        content.addView(sourceCard, withBottom(14));

        LinearLayout settings = card();
        settings.addView(label("02  ·  IMAGE SETTINGS"), wrap());
        settings.addView(fieldLabel("Image format"), withTop(12));
        formatSpinner = spinner(new String[]{"PNG · lossless", "JPEG · smaller files"});
        settings.addView(formatSpinner, wrap());
        settings.addView(fieldLabel("Resolution"), withTop(12));
        dpiSpinner = spinner(new String[]{"96 DPI · smaller", "144 DPI · balanced", "180 DPI · detailed", "240 DPI · high detail", "300 DPI · largest"});
        dpiSpinner.setSelection(2);
        settings.addView(dpiSpinner, wrap());
        settings.addView(fieldLabel("JPEG quality"), withTop(12));
        LinearLayout qualityRow = new LinearLayout(this);
        qualityRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        qualityBar = new android.widget.SeekBar(this);
        qualityBar.setMax(99);
        qualityBar.setProgress(89);
        qualityBar.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        qualityBar.setThumbTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        qualityRow.addView(qualityBar, new LinearLayout.LayoutParams(0, dp(42), 1f));
        qualityValue = text("90%", 13, TEXT, true);
        qualityRow.addView(qualityValue, new LinearLayout.LayoutParams(dp(48), -2));
        qualityBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                qualityValue.setText((progress + 1) + "%");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seekBar) {}
        });
        settings.addView(qualityRow, wrap());
        TextView qualityHint = text("JPEG quality only applies when JPEG is selected.", 11, MUTED, false);
        settings.addView(qualityHint, wrap());
        rebuildPdf = new CheckBox(this);
        rebuildPdf.setText("Also create a visual PDF from the images");
        rebuildPdf.setTextColor(PageForgeStyle.primaryText(this));
        rebuildPdf.setTextSize(13);
        rebuildPdf.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        LinearLayout.LayoutParams rebuildParams = wrap();
        rebuildParams.topMargin = dp(13);
        settings.addView(rebuildPdf, rebuildParams);
        content.addView(settings, withBottom(14));

        LinearLayout consent = card();
        permissionCheck = new CheckBox(this);
        permissionCheck.setText("I own this PDF or am authorised to reproduce its pages.");
        permissionCheck.setTextColor(PageForgeStyle.primaryText(this));
        permissionCheck.setTextSize(13);
        permissionCheck.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        consent.addView(permissionCheck, wrap());
        content.addView(consent, withBottom(14));

        renderButton = button("Render page images", true);
        renderButton.setOnClickListener(v -> startRender());
        content.addView(renderButton, withBottom(12));
        status = text("Your original PDF is not modified. Images are saved in Pictures/PageForge/Converted.", 12, MUTED, false);
        status.setLineSpacing(dp(4), 1f);
        content.addView(status, wrap());

        Button back = button("Back to PageForge", false);
        LinearLayout.LayoutParams backParams = wrap();
        backParams.topMargin = dp(18);
        content.addView(back, backParams);
        back.setOnClickListener(v -> finish());

        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    private void choosePdf() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_PDF);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PDF && resultCode == RESULT_OK && data != null && data.getData() != null) {
            selectedPdf = data.getData();
            String name = selectedPdf.getLastPathSegment();
            selectedText.setText(name == null ? "PDF selected." : "Selected: " + name);
            status.setText("Ready to render. Choose the output settings and start.");
        }
    }

    private void startRender() {
        if (running) return;
        if (selectedPdf == null) {
            Toast.makeText(this, "Choose a PDF first.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!permissionCheck.isChecked()) {
            Toast.makeText(this, "Confirm that you are authorised to reproduce this PDF.", Toast.LENGTH_LONG).show();
            return;
        }
        final Uri source = selectedPdf;
        final String format = formatSpinner.getSelectedItemPosition() == 0 ? "PNG" : "JPEG";
        final int[] dpis = {96, 144, 180, 240, 300};
        final int dpi = dpis[dpiSpinner.getSelectedItemPosition()];
        final int quality = qualityBar.getProgress() + 1;
        final boolean alsoPdf = rebuildPdf.isChecked();
        running = true;
        renderButton.setEnabled(false);
        renderButton.setText("Rendering…");
        status.setText("Opening the PDF…");
        worker.execute(() -> {
            try {
                RenderResult result = render(source, format, dpi, quality, alsoPdf);
                main.post(() -> {
                    status.setText("Complete. " + result.count + " page image(s) saved to Pictures/PageForge/Converted/" + result.folder
                            + (result.pdfUri != null ? "\nVisual PDF also saved to Documents/PageForge/Converted." : ""));
                    renderButton.setText("Render another PDF");
                    renderButton.setEnabled(true);
                    running = false;
                    Toast.makeText(this, "PageForge rendered " + result.count + " page(s).", Toast.LENGTH_LONG).show();
                });
            } catch (Exception error) {
                main.post(() -> {
                    status.setText("Could not render this PDF: " + error.getMessage());
                    renderButton.setText("Try again");
                    renderButton.setEnabled(true);
                    running = false;
                });
            }
        });
    }

    private RenderResult render(Uri source, String format, int dpi, int quality, boolean alsoPdf) throws Exception {
        String folder = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())
                + "_" + UUID.randomUUID().toString().substring(0, 6);
        List<Uri> created = new ArrayList<>();
        PdfDocument visualPdf = alsoPdf ? new PdfDocument() : null;
        int count = 0;
        try (ParcelFileDescriptor descriptor = getContentResolver().openFileDescriptor(source, "r")) {
            if (descriptor == null) throw new IllegalArgumentException("Android could not open the selected PDF.");
            try (PdfRenderer renderer = new PdfRenderer(descriptor)) {
                if (renderer.getPageCount() < 1) throw new IllegalArgumentException("The PDF contains no pages.");
                float scale = dpi / 72f;
                for (int index = 0; index < renderer.getPageCount(); index++) {
                    try (PdfRenderer.Page page = renderer.openPage(index)) {
                        int width = Math.max(1, Math.round(page.getWidth() * scale));
                        int height = Math.max(1, Math.round(page.getHeight() * scale));
                        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                        bitmap.eraseColor(Color.WHITE);
                        Matrix transform = new Matrix();
                        transform.setScale(scale, scale);
                        page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);

                        String extension = format.equals("PNG") ? "png" : "jpg";
                        String mime = format.equals("PNG") ? "image/png" : "image/jpeg";
                        ContentValues imageValues = new ContentValues();
                        imageValues.put(MediaStore.Images.Media.DISPLAY_NAME,
                                String.format(Locale.US, "page_%04d.%s", index + 1, extension));
                        imageValues.put(MediaStore.Images.Media.MIME_TYPE, mime);
                        imageValues.put(MediaStore.Images.Media.RELATIVE_PATH,
                                Environment.DIRECTORY_PICTURES + "/PageForge/Converted/" + folder + "/");
                        imageValues.put(MediaStore.Images.Media.IS_PENDING, 1);
                        Uri imageUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imageValues);
                        if (imageUri == null) throw new IllegalStateException("Could not create output image " + (index + 1));
                        created.add(imageUri);
                        try (OutputStream output = getContentResolver().openOutputStream(imageUri, "w")) {
                            if (output == null) throw new IllegalStateException("Could not write output image " + (index + 1));
                            boolean saved = format.equals("PNG")
                                    ? bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                                    : bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output);
                            if (!saved) throw new IllegalStateException("Image encoder failed on page " + (index + 1));
                        }
                        ContentValues ready = new ContentValues();
                        ready.put(MediaStore.Images.Media.IS_PENDING, 0);
                        getContentResolver().update(imageUri, ready, null, null);

                        if (visualPdf != null) {
                            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(width, height, index + 1).create();
                            PdfDocument.Page pdfPage = visualPdf.startPage(info);
                            pdfPage.getCanvas().drawBitmap(bitmap, 0, 0, null);
                            visualPdf.finishPage(pdfPage);
                        }
                        bitmap.recycle();
                        count = index + 1;
                        final int progress = count;
                        final int total = renderer.getPageCount();
                        main.post(() -> status.setText("Rendering page " + progress + " of " + total + "…"));
                    }
                }
            }
            Uri pdfUri = null;
            if (visualPdf != null) {
                ContentValues pdfValues = new ContentValues();
                pdfValues.put(MediaStore.MediaColumns.DISPLAY_NAME, "PageForge_" + folder + ".pdf");
                pdfValues.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                pdfValues.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/PageForge/Converted/");
                pdfValues.put(MediaStore.MediaColumns.IS_PENDING, 1);
                pdfUri = getContentResolver().insert(MediaStore.Files.getContentUri("external"), pdfValues);
                if (pdfUri == null) throw new IllegalStateException("Could not create the combined PDF.");
                created.add(pdfUri);
                try (OutputStream output = getContentResolver().openOutputStream(pdfUri, "w")) {
                    if (output == null) throw new IllegalStateException("Could not write the combined PDF.");
                    visualPdf.writeTo(output);
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(pdfUri, ready, null, null);
            }
            if (visualPdf != null) visualPdf.close();
            return new RenderResult(count, folder, pdfUri);
        } catch (Exception error) {
            if (visualPdf != null) visualPdf.close();
            for (Uri uri : created) {
                try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
            }
            throw error;
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        worker.shutdownNow();
    }

    private static class RenderResult {
        final int count; final String folder; final Uri pdfUri;
        RenderResult(int count, String folder, Uri pdfUri) { this.count=count; this.folder=folder; this.pdfUri=pdfUri; }
    }

    private Spinner spinner(String[] values) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        return spinner;
    }
    private TextView fieldLabel(String value) {
        TextView label = text(value, 13, TEXT, true);
        return label;
    }
    private TextView label(String value) {
        TextView label = text(value, 11, ACCENT, true);
        label.setLetterSpacing(.08f);
        return label;
    }
    private Button button(String value, boolean primary) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextSize(PageForgeStyle.font(this,14));
        button.setTypeface(PageForgeStyle.typeface(this, Typeface.BOLD));
        button.setTextColor(primary ? Color.WHITE : Color.rgb(177,77,29));
        button.setBackground(gradientRound(primary
                ? new int[]{Color.rgb(255,158,75), Color.rgb(224,83,27)}
                : new int[]{Color.rgb(255,239,226), Color.rgb(255,226,203)}, dp(16)));
        button.setElevation(0);
        button.setPadding(dp(18), dp(7), dp(18), dp(7));
        return button;
    }
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable background = gradientRound(new int[]{Color.WHITE, Color.rgb(255,252,249)}, dp(18));
        background.setStroke(dp(1), Color.rgb(245,232,220));
        card.setBackground(background);
        return card;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value); text.setTextSize(size); text.setTextColor(color);
        text.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return text;
    }
    private GradientDrawable gradient(int[] colors) {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
    }
    private GradientDrawable gradientRound(int[] colors, int radius) {
        GradientDrawable shape = gradient(colors); shape.setCornerRadius(radius); return shape;
    }
    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
    private LinearLayout.LayoutParams withTop(int margin) {
        LinearLayout.LayoutParams params = wrap(); params.topMargin = dp(margin); return params;
    }
    private LinearLayout.LayoutParams withBottom(int margin) {
        LinearLayout.LayoutParams params = wrap(); params.bottomMargin = dp(margin); return params;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
