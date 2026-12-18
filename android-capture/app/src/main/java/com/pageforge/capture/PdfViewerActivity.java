package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class PdfViewerActivity extends Activity {
    private static final int PICK_PDF = 8501;
    private ParcelFileDescriptor descriptor;
    private PdfRenderer renderer;
    private ImageView pageImage;
    private TextView pageLabel;
    private Button previous, next;
    private int currentPage = 0;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(12));
        root.setBackgroundColor(PageForgeStyle.background(this));
        TextView title = text("PDF Viewer", 25, true);
        root.addView(title, lp());
        TextView subtitle = text("Open and read a PDF stored on your device.", 13, false);
        root.addView(subtitle, top(5));
        Button open = button("Open PDF", true);
        root.addView(open, top(12));
        open.setOnClickListener(v -> pickPdf());
        pageImage = new ImageView(this);
        pageImage.setAdjustViewBounds(true);
        pageImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pageImage.setBackgroundColor(PageForgeStyle.surface(this));
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        imageParams.topMargin = dp(12); imageParams.bottomMargin = dp(10);
        root.addView(pageImage, imageParams);
        pageLabel = text("No PDF selected", 13, false);
        pageLabel.setGravity(Gravity.CENTER);
        root.addView(pageLabel, lp());
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        previous = button("Previous", false); next = button("Next", true);
        controls.addView(previous, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, dp(48), 1f);
        np.leftMargin = dp(10); controls.addView(next, np);
        root.addView(controls, top(10));
        previous.setEnabled(false); next.setEnabled(false);
        previous.setOnClickListener(v -> showPage(currentPage - 1));
        next.setOnClickListener(v -> showPage(currentPage + 1));
        setContentView(root);
    }
    private void pickPdf() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("application/pdf");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_PDF);
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_PDF || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try {
            closeDocument();
            try { getContentResolver().takePersistableUriPermission(data.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
            descriptor = getContentResolver().openFileDescriptor(data.getData(), "r");
            if (descriptor == null) throw new IllegalStateException("Could not open this PDF.");
            renderer = new PdfRenderer(descriptor);
            showPage(0);
        } catch (Exception error) {
            Toast.makeText(this, "Could not open PDF: " + error.getMessage(), Toast.LENGTH_LONG).show();
            closeDocument();
        }
    }
    private void showPage(int index) {
        if (renderer == null || index < 0 || index >= renderer.getPageCount()) return;
        try (PdfRenderer.Page page = renderer.openPage(index)) {
            float scale = Math.min(2.2f, 1600f / page.getWidth());
            Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int)(page.getWidth()*scale)),
                    Math.max(1, (int)(page.getHeight()*scale)), Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            pageImage.setImageBitmap(bitmap);
            currentPage = index;
            pageLabel.setText("Page " + (index + 1) + " of " + renderer.getPageCount());
            previous.setEnabled(index > 0);
            next.setEnabled(index < renderer.getPageCount() - 1);
        } catch (Exception error) { Toast.makeText(this, "Could not render this page.", Toast.LENGTH_SHORT).show(); }
    }
    private TextView text(String value, int size, boolean bold) {
        TextView view = new TextView(this); view.setText(value);
        view.setTextSize(PageForgeStyle.font(this, size));
        view.setTextColor(bold ? PageForgeStyle.primaryText(this) : PageForgeStyle.mutedText(this));
        view.setTypeface(PageForgeStyle.typeface(this, bold ? 1 : 0)); return view;
    }
    private Button button(String value, boolean primary) {
        Button b = new Button(this); b.setText(value); b.setAllCaps(false);
        b.setTextSize(PageForgeStyle.font(this, 14));
        b.setTextColor(primary ? Color.WHITE : PageForgeStyle.primaryText(this));
        b.setBackgroundColor(primary ? 0xffe65b1f : PageForgeStyle.surface(this)); return b;
    }
    private LinearLayout.LayoutParams lp() { return new LinearLayout.LayoutParams(-1, -2); }
    private LinearLayout.LayoutParams top(int value) { LinearLayout.LayoutParams p = lp(); p.topMargin = dp(value); return p; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void closeDocument() {
        if (renderer != null) { renderer.close(); renderer = null; }
        if (descriptor != null) { try { descriptor.close(); } catch (Exception ignored) {} descriptor = null; }
        if (pageImage != null) pageImage.setImageDrawable(null);
    }
    @Override protected void onDestroy() { closeDocument(); super.onDestroy(); }
}
