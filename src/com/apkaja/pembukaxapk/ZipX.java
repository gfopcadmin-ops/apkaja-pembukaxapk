package com.apkaja.pembukaxapk;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Ekstraksi ZIP murni Java untuk Pembuka XAPK. */
public class ZipX {

    public static class Result {
        public int files = 0;
        public int dirs = 0;
        public int failed = 0;
        public long bytes = 0;
        public final List<String> errors = new ArrayList<String>();
    }

    public interface Listener {
        void onProgress(int done, int total, String name);
        boolean cancelled();
    }

    public interface Sink {
        void dir(String path) throws IOException;
        OutputStream open(String path, long size) throws IOException;
    }

    public static String sanitize(String name) {
        if (name == null) return "";
        String n = name.replace('\\', '/');
        if (n.length() > 1 && n.charAt(1) == ':') n = n.substring(2);
        String[] parts = n.split("/");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.length() == 0 || part.equals(".") || part.equals("..")) continue;
            if (sb.length() > 0) sb.append('/');
            sb.append(part);
        }
        return sb.toString();
    }

    public static Result extractAll(File zip, Sink sink, Listener l) throws IOException {
        Result res = new Result();
        ZipFile zf = new ZipFile(zip);
        try {
            List<ZipEntry> entries = new ArrayList<ZipEntry>();
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) entries.add(en.nextElement());
            int total = entries.size();
            byte[] buf = new byte[32768];
            for (int i = 0; i < total; i++) {
                if (l != null) {
                    if (l.cancelled()) break;
                    l.onProgress(i, total, entries.get(i).getName());
                }
                ZipEntry e = entries.get(i);
                String path = sanitize(e.getName());
                if (path.length() == 0) continue;
                try {
                    if (e.isDirectory()) {
                        sink.dir(path);
                        res.dirs++;
                        continue;
                    }
                    int slash = path.lastIndexOf('/');
                    if (slash > 0) sink.dir(path.substring(0, slash));
                    InputStream in = new BufferedInputStream(zf.getInputStream(e), 32768);
                    OutputStream os = null;
                    try {
                        os = new BufferedOutputStream(sink.open(path, Math.max(0, e.getSize())), 32768);
                        int n;
                        while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                        os.flush();
                    } finally {
                        try { if (os != null) os.close(); } catch (IOException ignore) {}
                        try { in.close(); } catch (IOException ignore) {}
                    }
                    res.files++;
                    res.bytes += Math.max(0, e.getSize());
                } catch (IOException ex) {
                    res.failed++;
                    if (res.errors.size() < 8) res.errors.add(path + ": " + ex.getMessage());
                }
            }
            if (l != null) l.onProgress(total, total, "");
        } finally {
            zf.close();
        }
        return res;
    }
}