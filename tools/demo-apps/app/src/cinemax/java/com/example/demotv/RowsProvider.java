package com.example.demotv;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * Demo of docs/CONTENT_ROWS.md: "Continuar viendo" (16:9, with progress) and "Novedades"
 * (posters). Images are drawn on the fly. Fictional titles.
 */
public class RowsProvider extends ContentProvider {
    private static final String[][] CONTINUE = {
        // id, title, subtitle, progress, color
        {"faro", "El último faro", "T1 · E4 · La tormenta", "0.62", "#1E5A8C"},
        {"marea", "Marea roja", "T2 · E1 · Bajamar", "0.18", "#8C2A1E"},
        {"ecos", "Ecos del norte", "Película · 2025", "0.85", "#2E6B4F"},
        {"orbita", "Órbita baja", "T3 · E7 · Ventana", "0.40", "#4B2E7A"},
    };
    private static final String[][] LATEST = {
        {"ciudad", "La ciudad sumergida", "2026", "", "#0F6E7A"},
        {"zorro", "El zorro de plata", "2026", "", "#7A5A0F"},
        {"noche", "Noche de cometas", "2025", "", "#2A2A6E"},
        {"pista", "Pista 9", "2026", "", "#6E2A4F"},
        {"isla", "La isla del viento", "2024", "", "#3E6E2A"},
        {"reloj", "El relojero", "2026", "", "#5A3E2A"},
    };

    @Override
    public boolean onCreate() {
        return true;
    }

    private String authority() {
        return getContext().getPackageName() + ".contentrows";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        List<String> p = uri.getPathSegments();
        if (p.size() == 1 && p.get(0).equals("rows")) {
            MatrixCursor c = new MatrixCursor(new String[]{"id", "title", "style"});
            c.addRow(new Object[]{"continue", "Continuar viendo", "landscape"});
            c.addRow(new Object[]{"latest", "Novedades", "poster"});
            return c;
        }
        if (p.size() == 3 && p.get(0).equals("rows") && p.get(2).equals("items")) {
            boolean cont = p.get(1).equals("continue");
            MatrixCursor c = new MatrixCursor(new String[]{"id", "title", "subtitle", "image", "backdrop", "progress", "intent"});
            for (String[] it : cont ? CONTINUE : LATEST) {
                String base = "content://" + authority() + "/image/" + it[0];
                c.addRow(new Object[]{
                    it[0], it[1], it[2],
                    base + (cont ? "/landscape" : "/poster"),
                    base + "/backdrop",
                    it[3].isEmpty() ? null : Float.parseFloat(it[3]),
                    openIntent(),
                });
            }
            return c;
        }
        return null;
    }

    /** Opens CineMax itself (a real app would open the item). */
    private String openIntent() {
        PackageManager pm = getContext().getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(getContext().getPackageName());
        if (i == null) i = pm.getLaunchIntentForPackage(getContext().getPackageName());
        if (i == null) return null;
        i.setPackage(getContext().getPackageName());
        return i.toUri(Intent.URI_INTENT_SCHEME);
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws java.io.FileNotFoundException {
        List<String> p = uri.getPathSegments();
        if (p.size() != 3 || !p.get(0).equals("image")) throw new java.io.FileNotFoundException(uri.toString());
        String id = p.get(1);
        String kind = p.get(2);
        String title = id;
        String color = "#333333";
        for (String[][] list : new String[][][]{CONTINUE, LATEST}) {
            for (String[] it : list) if (it[0].equals(id)) { title = it[1]; color = it[4]; }
        }
        int w = kind.equals("poster") ? 400 : kind.equals("backdrop") ? 1280 : 640;
        int h = kind.equals("poster") ? 600 : w * 9 / 16;
        final Bitmap bmp = draw(title, Color.parseColor(color), w, h, kind.equals("backdrop"));
        try {
            final ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            new Thread(() -> {
                try (FileOutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
                } catch (IOException ignored) {
                }
            }).start();
            return pipe[0];
        } catch (IOException e) {
            throw new java.io.FileNotFoundException(e.getMessage());
        }
    }

    private static Bitmap draw(String title, int color, int w, int h, boolean backdrop) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // A small landscape per title: sky, a glowing moon, stars and three ridges of mountains.
        java.util.Random rnd = new java.util.Random(title.hashCode());
        int dark = mix(color, Color.BLACK, 0.8f);
        p.setShader(new LinearGradient(0, 0, 0, h, mix(color, Color.WHITE, 0.25f), dark, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        float mx = w * (0.25f + rnd.nextFloat() * 0.5f), my = h * (0.18f + rnd.nextFloat() * 0.16f), mr = Math.min(w, h) * 0.11f;
        p.setShader(new android.graphics.RadialGradient(mx, my, mr * 4.5f, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(mx, my, mr * 4.5f, p);
        p.setShader(null);
        p.setColor(mix(color, Color.WHITE, 0.85f));
        c.drawCircle(mx, my, mr, p);
        for (int i = 0; i < 45; i++) {
            p.setColor(Color.argb(60 + rnd.nextInt(140), 255, 255, 255));
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.5f, 0.6f + rnd.nextFloat() * Math.max(1.2f, w / 400f), p);
        }
        for (int layer = 0; layer < 3; layer++) {
            float base = h * (0.55f + layer * 0.13f);
            android.graphics.Path ridge = new android.graphics.Path();
            ridge.moveTo(0, h);
            ridge.lineTo(0, base);
            int peaks = 3 + rnd.nextInt(3);
            for (int i = 1; i <= peaks * 2; i++) {
                float x = w * i / (peaks * 2f);
                float y = (i % 2 == 1) ? base - h * (0.08f + rnd.nextFloat() * 0.16f) : base + h * rnd.nextFloat() * 0.03f;
                ridge.lineTo(x, y);
            }
            ridge.lineTo(w, h);
            ridge.close();
            p.setColor(mix(color, Color.BLACK, 0.45f + layer * 0.17f));
            c.drawPath(ridge, p);
        }
        if (!backdrop) {
            p.setShader(new LinearGradient(0, h * 0.45f, 0, h, 0x00000000, 0xCC000000, Shader.TileMode.CLAMP));
            c.drawRect(0, h * 0.45f, w, h, p);
            p.setShader(null);
        }
        if (!backdrop) {
            p.setColor(Color.WHITE);
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            p.setTextSize(h * (h > w ? 0.075f : 0.11f));
            String[] words = title.split(" ");
            float y = h * 0.78f;
            StringBuilder line = new StringBuilder();
            java.util.ArrayList<String> lines = new java.util.ArrayList<>();
            for (String word : words) {
                if (p.measureText(line + " " + word) > w * 0.85f && line.length() > 0) {
                    lines.add(line.toString());
                    line = new StringBuilder(word);
                } else {
                    if (line.length() > 0) line.append(' ');
                    line.append(word);
                }
            }
            lines.add(line.toString());
            y -= (lines.size() - 1) * p.getTextSize() * 1.1f;
            for (String l : lines) {
                c.drawText(l, w * 0.07f, y, p);
                y += p.getTextSize() * 1.1f;
            }
        }
        return b;
    }

    private static int mix(int a, int b, float f) {
        return Color.rgb(
            Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * f),
            Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * f),
            Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }

    @Override
    public String getType(Uri uri) {
        return uri.getPathSegments().size() > 0 && uri.getPathSegments().get(0).equals("image") ? "image/png" : null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
