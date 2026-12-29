package com.apkaja.pembukaxapk;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pembuka XAPK - APK Aja (com.apkaja.pembukaxapk)
 * Memeriksa isi .xapk / .apks / .apkm / .apk: paket, versi, minSdk, split APK, ABI, OBB, izin, SHA-256.
 * Lalu bisa mengekstrak semuanya ke folder pilihan lewat SAF (tanpa izin). Tanpa iklan, tanpa internet.
 */
public class MainActivity extends Activity {

    private static final int BG = 0xFF0B0A1C;
    private static final int CARD = 0xFF171533;
    private static final int ACCENT = 0xFF8B7CF6;
    private static final int GOLD = 0xFFFFD166;
    private static final int TEXT = 0xFFF4F3FF;
    private static final int MUTED = 0xFF9B98C0;
    private static final int DARK = 0xFF12102B;

    private static final int REQ_PICK = 2001;
    private static final int REQ_DIR = 2002;

    private File cacheDir;
    private File cacheFile;
    private String fileName = "";
    private String sha256 = "";
    private XapkLogic.Info info = null;
    private boolean busy = false;

    private TextView tvFile, tvInfo, tvStatus, btnPick, btnExtract;

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable round(int fill, int stroke, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(r));
        if (stroke != 0) g.setStroke(dp(1.2f), stroke);
        return g;
    }

    private TextView label(String s, int color, float size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(size);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView button(String s, int bg, int fg) {
        TextView b = label(s, fg, 16, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(bg, 0, 14));
        b.setPadding(dp(8), dp(13), dp(8), dp(13));
        return b;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, 0, 22));
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        cacheDir = new File(getCacheDir(), "xapkkerja");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        cacheFile = new File(cacheDir, "sumber.xapk");

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(26), dp(16), dp(24));
        sv.addView(root);

        root.addView(label("Pembuka XAPK", GOLD, 23, true));
        root.addView(label("Cek isi & ekstrak XAPK / APKS / APKM + OBB \u2022 offline, tanpa izin", MUTED, 12, false));

        // Kartu pilih file
        LinearLayout c1 = card();
        root.addView(c1);
        btnPick = button("Pilih File XAPK / APKS / APKM / APK", ACCENT, DARK);
        c1.addView(btnPick, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        btnPick.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pilih(); }
        });
        tvFile = label("Belum ada file dipilih.", MUTED, 12.5f, false);
        tvFile.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.topMargin = dp(10);
        c1.addView(tvFile, lp1);

        // Kartu hasil
        LinearLayout c2 = card();
        root.addView(c2);
        c2.addView(label("Hasil pemeriksaan", GOLD, 15, true));
        tvInfo = label("Pilih file untuk melihat paket, versi, split APK, ABI, OBB, izin, dan SHA-256.", MUTED, 12.5f, false);
        tvInfo.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp2.topMargin = dp(8);
        c2.addView(tvInfo, lp2);

        btnExtract = button("Ekstrak Semua ke Folder\u2026", GOLD, DARK);
        btnExtract.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp3.topMargin = dp(12);
        c2.addView(btnExtract, lp3);
        btnExtract.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pilihFolder(); }
        });
        tvStatus = label("", TEXT, 12.5f, false);
        tvStatus.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams lp4 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp4.topMargin = dp(8);
        c2.addView(tvStatus, lp4);

        // Kartu panduan
        LinearLayout c3 = card();
        root.addView(c3);
        c3.addView(label("Cara memasang XAPK (panduan singkat)", GOLD, 15, true));
        TextView g = label("1. Ekstrak XAPK ke folder pilihan lewat tombol di atas. Kamu akan mendapat base.apk, beberapa split APK (config\u2026), OBB, dan fail pendukung.\n"
                + "2. Pasang APK base + semua split sekaligus. Cara termudah di PC: \u201cadb install-multiple base.apk config.arm64_v8a.apk \u2026\u201d. Di HP, pakai pengelola paket yang mendukung split APK (mis. Install with Options / SAI).\n"
                + "3. Salin file OBB ke folder Android/obb/<nama paket>/ (struktur folder di arsip XAPK biasanya sudah sesuai; di Android 11+ folder Android/obb tidak bisa ditulis aplikasi lain, jadi salin lewat pengelola file atau PC).\n"
                + "4. Jalankan aplikasi. Jika muncul error \u201cApp not installed\u201d, pastikan semua split untuk ABI HP-mu ikut dipasang dan versi lama sudah di-uninstall.\n"
                + "Aplikasi ini hanya memeriksa dan mengekstrak \u2014 tidak memasang APK dan tidak meminta izin pemasangan.", MUTED, 12.5f, false);
        g.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams lp5 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp5.topMargin = dp(6);
        c3.addView(g, lp5);

        TextView footer = label("APK Aja \u2022 apkaja.com \u2022 v1.0.0", 0xFF5F5C8A, 11, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp6 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp6.topMargin = dp(18);
        root.addView(footer, lp6);

        setContentView(sv);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        deleteTree(cacheDir);
    }

    private void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteTree(k);
        }
        f.delete();
    }

    private void pilih() {
        if (busy) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/octet-stream", "application/zip", "application/vnd.android.package-archive"});
        try {
            startActivityForResult(i, REQ_PICK);
        } catch (Exception e) {
            i.removeExtra(Intent.EXTRA_MIME_TYPES);
            startActivityForResult(i, REQ_PICK);
        }
    }

    private void pilihFolder() {
        if (busy || info == null) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        startActivityForResult(i, REQ_DIR);
    }

    private String displayName(Uri uri) {
        String name = uri.getLastPathSegment();
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) {
                String s = c.getString(0);
                if (s != null && s.length() > 0) name = s;
            }
        } catch (Exception ignore) {
        } finally {
            if (c != null) c.close();
        }
        if (name == null) name = "file";
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        return name;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == REQ_PICK) {
            Uri uri = data.getData();
            if (uri != null) muat(uri);
        } else if (req == REQ_DIR) {
            Uri tree = data.getData();
            if (tree != null) mulaiEkstrak(tree);
        }
    }

    private void muat(final Uri uri) {
        busy = true;
        btnPick.setEnabled(false);
        btnExtract.setVisibility(View.GONE);
        tvStatus.setText("");
        info = null;
        tvFile.setText("Membaca file\u2026");
        tvInfo.setText("Menganalisis arsip\u2026");
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                XapkLogic.Info fi = null;
                String sha = "";
                final String nm = displayName(uri);
                try {
                    deleteTree(cacheFile);
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new IOException("Tidak bisa membuka file");
                    MessageDigest md = MessageDigest.getInstance("SHA-256");
                    FileOutputStream fos = new FileOutputStream(cacheFile);
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        md.update(buf, 0, n);
                    }
                    fos.close(); in.close();
                    sha = hex(md.digest());
                    fi = XapkLogic.analyze(cacheFile);
                    if (fi.entryCount == 0 && fi.apks.isEmpty()) throw new IOException("Arsip kosong atau rusak");
                } catch (Exception e) {
                    err = e instanceof java.util.zip.ZipException ? "Bukan file XAPK/APKS/APKM/APK yang valid (atau ZIP terenkripsi)." : ("Gagal membaca: " + e.getMessage());
                }
                final String ferr = err;
                final XapkLogic.Info finfo = fi;
                final String fsha = sha;
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy = false;
                        btnPick.setEnabled(true);
                        if (ferr != null || finfo == null) {
                            fileName = ""; sha256 = ""; info = null;
                            tvFile.setText(nm);
                            tvInfo.setText(ferr);
                            return;
                        }
                        fileName = nm;
                        sha256 = fsha;
                        info = finfo;
                        tvFile.setText(nm + "  \u2022  " + XapkLogic.human(info.totalBytes) + "\nSHA-256: " + sha256);
                        tvInfo.setText(ringkas(info));
                        btnExtract.setVisibility(View.VISIBLE);
                    }
                });
            }
        }).start();
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.US, "%02x", x & 0xff));
        return sb.toString();
    }

    private static String ringkas(XapkLogic.Info i) {
        StringBuilder sb = new StringBuilder();
        sb.append("Jenis arsip: ").append(i.kind).append("\n");
        sb.append("Nama paket: ").append(len(i.packageName)).append("\n");
        sb.append("Versi: ").append(len(i.versionName)).append(" (versionCode ").append(i.versionCode > 0 ? i.versionCode : "?").append(")\n");
        sb.append("Android: minSdk ").append(len(i.minSdk)).append(" \u2192 targetSdk ").append(len(i.targetSdk)).append("\n");
        if (i.appName.length() > 0) sb.append("Nama aplikasi: ").append(i.appName).append("\n");
        sb.append("Ukuran arsip: ").append(XapkLogic.human(i.totalBytes)).append(" \u2022 ").append(i.entryCount).append(" entri\n");

        sb.append("\nSPLIT APK (").append(i.apks.size()).append("):\n");
        for (XapkLogic.ApkPart p : i.apks) {
            sb.append("\u2022 ").append(p.entry).append(" \u2014 ").append(XapkLogic.human(p.size));
            if (p.isBase()) sb.append(" \u2014 BASE");
            if (p.abis.size() > 0) sb.append(" \u2014 ").append(p.abis.toString());
            sb.append("\n");
            if (!p.isBase() && p.packageName.length() > 0 && !p.packageName.equals(i.packageName)) {
                sb.append("    (paket di dalam: ").append(p.packageName).append(")\n");
            }
        }
        sb.append("ABI terdeteksi: ").append(i.abis.isEmpty() ? "tidak ada folder lib/ (mungkin Java murni atau split ABI terpisah)" : i.abis.toString()).append("\n");

        sb.append("\nOBB (").append(i.obbs.size()).append("):\n");
        if (i.obbs.isEmpty()) sb.append("\u2022 tidak ada file .obb di arsip ini\n");
        for (XapkLogic.Obb o : i.obbs) sb.append("\u2022 ").append(o.entry).append(" \u2014 ").append(XapkLogic.human(o.size)).append("\n");

        sb.append("\nIZIN (").append(i.permissions.size()).append("):\n");
        if (i.permissions.isEmpty()) sb.append("\u2022 tidak ada izin yang diminta\n");
        for (String pm : i.permissions) sb.append("\u2022 ").append(pm).append("\n");

        if (i.otherBytes > 0) sb.append("\nFile lain: ").append(XapkLogic.human(i.otherBytes)).append(" (icon, metadata, dsb.)\n");
        return sb.toString();
    }

    private static String len(String s) { return (s == null || s.length() == 0) ? "?" : s; }

    // ==================== ekstrak (SAF tree) ====================

    private class TreeSink implements ZipX.Sink {
        final Uri treeUri;
        final ContentResolver cr;
        final Map<String, String> dirIds = new HashMap<String, String>();

        TreeSink(Uri treeUri) {
            this.treeUri = treeUri;
            this.cr = getContentResolver();
            dirIds.put("", DocumentsContract.getTreeDocumentId(treeUri));
        }

        String findChild(String parentId, String name) {
            Cursor c = null;
            try {
                Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId);
                c = cr.query(children, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
                if (c != null) {
                    while (c.moveToNext()) {
                        if (name.equals(c.getString(1))) return c.getString(0);
                    }
                }
            } catch (Exception ignore) {
            } finally {
                if (c != null) c.close();
            }
            return null;
        }

        String ensureDir(String path) throws IOException {
            String have = dirIds.get(path);
            if (have != null) return have;
            int slash = path.lastIndexOf('/');
            String parent = slash > 0 ? path.substring(0, slash) : "";
            String leaf = slash > 0 ? path.substring(slash + 1) : path;
            String pid = ensureDir(parent);
            String id = findChild(pid, leaf);
            if (id == null) {
                Uri pu = DocumentsContract.buildDocumentUriUsingTree(treeUri, pid);
                Uri created = DocumentsContract.createDocument(cr, pu, DocumentsContract.Document.MIME_TYPE_DIR, leaf);
                if (created == null) throw new IOException("Tidak bisa membuat folder " + path);
                id = DocumentsContract.getDocumentId(created);
            }
            dirIds.put(path, id);
            return id;
        }

        public void dir(String path) throws IOException { ensureDir(path); }

        public OutputStream open(String path, long size) throws IOException {
            int slash = path.lastIndexOf('/');
            String parent = slash > 0 ? path.substring(0, slash) : "";
            String leaf = slash > 0 ? path.substring(slash + 1) : path;
            String pid = ensureDir(parent);
            String id = findChild(pid, leaf);
            Uri doc;
            if (id != null) {
                doc = DocumentsContract.buildDocumentUriUsingTree(treeUri, id);
            } else {
                Uri pu = DocumentsContract.buildDocumentUriUsingTree(treeUri, pid);
                doc = DocumentsContract.createDocument(cr, pu, "application/octet-stream", leaf);
                if (doc == null) throw new IOException("Tidak bisa membuat file " + leaf);
            }
            OutputStream os = cr.openOutputStream(doc, "wt");
            if (os == null) throw new IOException("Tidak bisa menulis " + leaf);
            return os;
        }
    }

    private void mulaiEkstrak(final Uri tree) {
        if (busy || info == null) return;
        busy = true;
        btnExtract.setEnabled(false);
        btnPick.setEnabled(false);
        final int[] lastTotal = {0};
        tvStatus.setText("Mengekstrak\u20260/0");
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                ZipX.Result r = null;
                try {
                    TreeSink sink = new TreeSink(tree);
                    r = ZipX.extractAll(cacheFile, sink, new ZipX.Listener() {
                        public void onProgress(final int done, final int total, final String name) {
                            if (done == 0 || done == total || total != lastTotal[0]) {
                                lastTotal[0] = total;
                                runOnUiThread(new Runnable() {
                                    public void run() {
                                        tvStatus.setText("Mengekstrak\u2026 " + done + "/" + total + (name.length() > 0 ? "  \u2022  " + name : ""));
                                    }
                                });
                            }
                        }
                        public boolean cancelled() { return false; }
                    });
                } catch (Exception e) {
                    err = e.getMessage() == null ? e.toString() : e.getMessage();
                }
                final String ferr = err;
                final ZipX.Result fr = r;
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy = false;
                        btnExtract.setEnabled(true);
                        btnPick.setEnabled(true);
                        if (ferr != null || fr == null) {
                            tvStatus.setText("Gagal mengekstrak: " + ferr);
                            return;
                        }
                        StringBuilder sb = new StringBuilder();
                        sb.append("Selesai: ").append(fr.files).append(" file (").append(XapkLogic.human(fr.bytes)).append(") diekstrak, ").append(fr.dirs).append(" folder dibuat.");
                        if (fr.failed > 0) {
                            sb.append("\n").append(fr.failed).append(" entri gagal:");
                            for (String e : fr.errors) sb.append("\n\u2022 ").append(e);
                        }
                        sb.append("\nLangkah berikutnya: pasang base.apk + semua split APK (adb install-multiple), lalu salin folder OBB ke Android/obb/.");
                        tvStatus.setText(sb.toString());
                    }
                });
            }
        }).start();
    }
}