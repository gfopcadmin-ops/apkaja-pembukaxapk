package com.apkaja.pembukaxapk;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Pemeriksa arsip XAPK / APKS / APKM / APK (murni Java, tanpa Android).
 * Membaca daftar split APK, ABI, OBB, dan AndroidManifest.xml tiap APK memakai Axml.
 */
public class XapkLogic {

    public static class ApkPart {
        public String entry = "";
        public String packageName = "";
        public String versionName = "";
        public String minSdk = "";
        public String targetSdk = "";
        public String split = "";
        public String label = "";
        public int versionCode = 0;
        public long size = 0;
        public final List<String> abis = new ArrayList<String>();
        public final List<String> permissions = new ArrayList<String>();
        public boolean isBase() { return split == null || split.length() == 0; }
    }

    public static class Obb {
        public String entry = "";
        public long size = 0;
    }

    public static class Info {
        public String kind = "ZIP";
        public String packageName = "";
        public String versionName = "";
        public String minSdk = "";
        public String targetSdk = "";
        public String appName = "";
        public int versionCode = 0;
        public long totalBytes = 0;
        public long apkBytes = 0;
        public long obbBytes = 0;
        public long otherBytes = 0;
        public int entryCount = 0;
        public final List<ApkPart> apks = new ArrayList<ApkPart>();
        public final List<Obb> obbs = new ArrayList<Obb>();
        public final List<String> permissions = new ArrayList<String>();
        public final List<String> abis = new ArrayList<String>();
        public ApkPart base = null;
    }

    public interface Progress { void onStep(String label); }

    public static String human(long bytes) {
        Locale id = new Locale("id", "ID");
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(id, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(id, "%.1f MB", mb);
        return String.format(id, "%.2f GB", mb / 1024.0);
    }

    private static String lower(String s) { return s == null ? "" : s.toLowerCase(Locale.US); }

    public static Info analyze(File file) throws IOException {
        Info info = new Info();
        info.totalBytes = file.length();
        ZipFile zf = new ZipFile(file);
        try {
            List<ZipEntry> entries = new ArrayList<ZipEntry>();
            Enumeration<? extends ZipEntry> en = zf.entries();
            boolean hasManifestJson = false, hasToc = false, hasInfoJson = false;
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                entries.add(e);
                String n = lower(e.getName());
                if (n.equals("manifest.json")) hasManifestJson = true;
                else if (n.equals("toc.pb")) hasToc = true;
                else if (n.equals("info.json")) hasInfoJson = true;
            }
            info.entryCount = entries.size();
            if (hasManifestJson) info.kind = "XAPK";
            else if (hasToc) info.kind = "APKS";
            else if (hasInfoJson) info.kind = "APKM";
            else info.kind = "ZIP";

            String jsonText = null;
            for (ZipEntry e : entries) {
                if (e.isDirectory()) continue;
                String n = e.getName();
                String ln = lower(n);
                if (ln.endsWith(".apk")) {
                    ApkPart p = readApkPart(zf, e);
                    info.apks.add(p);
                    info.apkBytes += Math.max(0, e.getSize());
                } else if (ln.endsWith(".obb")) {
                    Obb o = new Obb();
                    o.entry = n;
                    o.size = Math.max(0, e.getSize());
                    info.obbs.add(o);
                    info.obbBytes += o.size;
                } else if (ln.equals("manifest.json") && jsonText == null) {
                    jsonText = readText(zf, e, 262144);
                } else if (ln.equals("info.json") && jsonText == null) {
                    jsonText = readText(zf, e, 131072);
                } else {
                    info.otherBytes += Math.max(0, e.getSize());
                }
            }
            if (info.apks.isEmpty()) {
                // File APK langsung: AndroidManifest.xml ada di root arsip
                ZipEntry rootManifest = null;
                for (ZipEntry e : entries) {
                    if (!e.isDirectory() && lower(e.getName()).equals("androidmanifest.xml")) { rootManifest = e; break; }
                }
                if (rootManifest != null) {
                    info.kind = "APK";
                    ApkPart p = new ApkPart();
                    p.entry = file.getName();
                    p.size = info.totalBytes;
                    Set<String> abis = new TreeSet<String>();
                    for (ZipEntry e : entries) {
                        String n = e.getName();
                        if (!e.isDirectory() && n.startsWith("lib/")) {
                            String[] seg = n.split("/");
                            if (seg.length > 2 && seg[2].length() > 0) abis.add(seg[1]);
                        }
                    }
                    p.abis.addAll(abis);
                    parseManifest(readLimited(zf.getInputStream(rootManifest), 4 * 1024 * 1024), p);
                    info.apks.add(p);
                    info.base = p;
                    info.apkBytes = info.totalBytes;
                    info.otherBytes = 0;
                    info.packageName = p.packageName;
                    info.versionCode = p.versionCode;
                    info.versionName = p.versionName;
                    info.minSdk = p.minSdk;
                    info.targetSdk = p.targetSdk;
                    info.appName = p.label;
                    info.permissions.addAll(p.permissions);
                    info.abis.addAll(p.abis);
                }
            }
            if (!info.apks.isEmpty()) {
                // base = split kosong (utamakan yang namanya base.apk)
                for (ApkPart p : info.apks) {
                    if (p.isBase()) {
                        if (info.base == null || lower(p.entry).endsWith("base.apk")) info.base = p;
                    }
                }
                if (info.base == null) {
                    long best = -1;
                    for (ApkPart p : info.apks) if (p.size > best) { best = p.size; info.base = p; }
                }
                ApkPart b = info.base;
                info.packageName = b.packageName;
                info.versionCode = b.versionCode;
                info.versionName = b.versionName;
                info.minSdk = b.minSdk;
                info.targetSdk = b.targetSdk;
                info.appName = b.label;
                Set<String> perms = new LinkedHashSet<String>();
                Set<String> abis = new TreeSet<String>();
                for (ApkPart p : info.apks) {
                    perms.addAll(p.permissions);
                    abis.addAll(p.abis);
                }
                if (perms.size() == 0) perms.addAll(b.permissions);
                info.permissions.addAll(perms);
                info.abis.addAll(abis);
            }
            // manifest.json (XAPK) / info.json (APKM) sebagai pelengkap
            if (jsonText != null) {
                if (info.packageName.length() == 0) info.packageName = pick(jsonText, new String[]{"package_name", "pname", "package"});
                if (info.versionName.length() == 0) info.versionName = pick(jsonText, new String[]{"version_name", "versionname", "version"});
                if (info.versionCode == 0) { try { info.versionCode = Integer.parseInt(pick(jsonText, new String[]{"version_code", "versioncode"})); } catch (Exception ignore) {} }
                if (info.minSdk.length() == 0) info.minSdk = pick(jsonText, new String[]{"min_sdk_version", "minapi", "min_sdk"});
                if (info.targetSdk.length() == 0) info.targetSdk = pick(jsonText, new String[]{"target_sdk_version", "target_sdk"});
                if (info.appName.length() == 0) info.appName = pick(jsonText, new String[]{"app_name", "name"});
            }
        } finally {
            zf.close();
        }
        return info;
    }

    private static ApkPart readApkPart(ZipFile zf, ZipEntry e) {
        ApkPart p = new ApkPart();
        p.entry = e.getName();
        p.size = Math.max(0, e.getSize());
        ZipInputStream zis = null;
        try {
            zis = new ZipInputStream(new BufferedInputStream(zf.getInputStream(e), 32768));
            ZipEntry ze;
            Set<String> abis = new TreeSet<String>();
            byte[] manifest = null;
            while ((ze = zis.getNextEntry()) != null) {
                String n = ze.getName();
                if (n.equals("AndroidManifest.xml") && manifest == null) {
                    manifest = readLimited(zis, 4 * 1024 * 1024);
                } else if (n.startsWith("lib/")) {
                    String[] parts = n.split("/");
                    if (parts.length > 2 && parts[2].length() > 0) abis.add(parts[1]);
                }
            }
            p.abis.addAll(abis);
            if (manifest != null) parseManifest(manifest, p);
        } catch (Exception ignore) {
        } finally {
            try { if (zis != null) zis.close(); } catch (IOException ignore) {}
        }
        return p;
    }

    private static void parseManifest(byte[] data, ApkPart p) {
        try {
            List<Axml.Element> els = Axml.parse(data);
            for (Axml.Element el : els) {
                String tag = el.tag == null ? "" : el.tag;
                if (tag.equals("manifest")) {
                    p.packageName = nvl(el.get("package"));
                    p.versionName = nvl(el.get("versionName"));
                    p.split = nvl(el.get("split"));
                    String vc = el.get("versionCode");
                    if (vc != null) {
                        try { p.versionCode = Integer.parseInt(vc.trim()); } catch (Exception ignore) {}
                    }
                } else if (tag.equals("uses-sdk")) {
                    p.minSdk = nvl(el.get("minSdkVersion"));
                    p.targetSdk = nvl(el.get("targetSdkVersion"));
                } else if (tag.equals("uses-permission") || tag.equals("uses-permission-sdk-23")) {
                    String nm = el.get("name");
                    if (nm != null && nm.length() > 0 && !p.permissions.contains(nm)) p.permissions.add(nm);
                } else if (tag.equals("application")) {
                    String lb = el.get("label");
                    if (lb != null && lb.length() > 0 && !lb.startsWith("@")) p.label = lb;
                }
            }
        } catch (Exception ignore) {
        }
    }

    private static String nvl(String s) { return s == null ? "" : s; }

    private static byte[] readLimited(InputStream in, int max) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            int allow = Math.min(n, max - total);
            if (allow > 0) bos.write(buf, 0, allow);
            total += n;
            if (total >= max) break;
        }
        return bos.toByteArray();
    }

    private static String readText(ZipFile zf, ZipEntry e, int max) {
        InputStream in = null;
        try {
            in = zf.getInputStream(e);
            return new String(readLimited(in, max), "UTF-8");
        } catch (Exception ex) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (IOException ignore) {}
        }
    }

    /** ambil nilai string/angka pertama dari JSON teks untuk salah satu key (tanpa pustaka JSON). */
    public static String pick(String json, String[] keys) {
        if (json == null) return "";
        for (String k : keys) {
            try {
                Matcher m = Pattern.compile("\"" + Pattern.quote(k) + "\"\\s*:\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|-?[0-9]+)").matcher(json);
                if (m.find()) {
                    String v = m.group(2);
                    if (v != null) return unescape(v).trim();
                    return m.group(1).trim();
                }
            } catch (Exception ignore) {
            }
        }
        return "";
    }

    private static String unescape(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                if (n == 'n') sb.append('\n');
                else if (n == 't') sb.append('\t');
                else if (n == 'u' && i + 4 < s.length()) {
                    try {
                        sb.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                        i += 4;
                    } catch (Exception e) { sb.append("\\u"); }
                } else sb.append(n);
            } else sb.append(c);
        }
        return sb.toString();
    }
}