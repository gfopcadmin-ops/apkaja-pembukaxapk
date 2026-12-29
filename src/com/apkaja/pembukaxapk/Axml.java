package com.apkaja.pembukaxapk;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parser binary XML Android (AXML) murni Java: cukup untuk membaca atribut
 * manifest (package, versionCode, versionName, minSdk, targetSdk, split, izin).
 */
public class Axml {

    public static class Element {
        public String tag;
        public Map<String, String> attrs = new LinkedHashMap<String, String>();
        public String get(String k) { return attrs.get(k); }
    }

    private static final int CHUNK_XML = 0x0003;
    private static final int CHUNK_STRING_POOL = 0x0001;
    private static final int CHUNK_RESOURCE_MAP = 0x0180;
    private static final int CHUNK_START_ELEMENT = 0x0102;
    private static final int CHUNK_END_ELEMENT = 0x0103;

    /** nama atribut android dari resource id yang sering dipakai di manifest */
    private static final Map<Integer, String> RES_NAMES = new HashMap<Integer, String>();
    static {
        RES_NAMES.put(0x01010001, "label");
        RES_NAMES.put(0x01010002, "icon");
        RES_NAMES.put(0x01010003, "name");
        RES_NAMES.put(0x0101000e, "enabled");
        RES_NAMES.put(0x0101000f, "debuggable");
        RES_NAMES.put(0x0101021b, "versionCode");
        RES_NAMES.put(0x0101021c, "versionName");
        RES_NAMES.put(0x0101020c, "minSdkVersion");
        RES_NAMES.put(0x01010270, "targetSdkVersion");
        RES_NAMES.put(0x01010271, "maxSdkVersion");
        RES_NAMES.put(0x010104ea, "extractNativeLibs");
        RES_NAMES.put(0x01010572, "compileSdkVersion");
        RES_NAMES.put(0x01010573, "compileSdkVersionCodename");
        RES_NAMES.put(0x01010591, "isSplitRequired");
    }

    private final ByteBuffer buf;
    private List<String> strings = new ArrayList<String>();
    private int[] resIds = new int[0];

    private Axml(byte[] data) {
        buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
    }

    public static List<Element> parse(byte[] data) throws IOException {
        if (data == null || data.length < 8) throw new IOException("Manifest kosong");
        Axml a = new Axml(data);
        return a.run();
    }

    private int u8(int p) { return buf.get(p) & 0xff; }
    private int u16(int p) { return buf.getShort(p) & 0xffff; }
    private int u32(int p) { return buf.getInt(p); }

    private String str(int idx) {
        if (idx < 0 || idx >= strings.size()) return "";
        String s = strings.get(idx);
        return s == null ? "" : s;
    }

    private List<Element> run() throws IOException {
        int type = u16(0);
        if (type != CHUNK_XML) throw new IOException("Bukan binary AndroidManifest.xml");
        int headerSize = u16(2);
        int pos = headerSize > 0 ? headerSize : 8;
        List<Element> out = new ArrayList<Element>();
        int len = buf.capacity();
        int guard = 0;
        while (pos + 8 <= len && guard++ < 100000) {
            int ctype = u16(pos);
            int chs = u16(pos + 2);
            int csize = u32(pos + 4);
            if (csize < 8 || pos + csize > len) break;
            if (ctype == CHUNK_STRING_POOL) {
                readStringPool(pos, chs, csize);
            } else if (ctype == CHUNK_RESOURCE_MAP) {
                int count = (csize - chs) / 4;
                resIds = new int[Math.max(0, count)];
                for (int i = 0; i < count; i++) resIds[i] = u32(pos + chs + i * 4);
            } else if (ctype == CHUNK_START_ELEMENT) {
                int body = pos + chs;
                if (body + 20 <= len) {
                    int nameIdx = u32(body + 4);
                    int attrStart = u16(body + 8);
                    int attrSize = u16(body + 10);
                    int attrCount = u16(body + 12);
                    if (attrSize < 20) attrSize = 20;
                    Element el = new Element();
                    el.tag = str(nameIdx);
                    int ab = body + attrStart;
                    for (int i = 0; i < attrCount; i++) {
                        int ap = ab + i * attrSize;
                        if (ap + 20 > len) break;
                        int nsIdx = u32(ap);
                        int anIdx = u32(ap + 4);
                        int rawVal = u32(ap + 8);
                        int valType = u8(ap + 15);
                        int valData = u32(ap + 16);
                        String an = attrName(nsIdx, anIdx);
                        if (an == null || an.length() == 0) continue;
                        el.attrs.put(an, attrValue(valType, valData, rawVal));
                    }
                    out.add(el);
                }
            }
            pos += csize;
        }
        return out;
    }

    private String attrName(int nsIdx, int nameIdx) {
        if (nameIdx >= 0 && nameIdx < resIds.length) {
            String mapped = RES_NAMES.get(resIds[nameIdx]);
            if (mapped != null) return mapped;
        }
        String s = str(nameIdx);
        if (s.length() > 0) return s;
        if (nameIdx >= 0 && nameIdx < resIds.length) return "android:" + Integer.toHexString(resIds[nameIdx]);
        return null;
    }

    private String attrValue(int type, int data, int rawVal) {
        switch (type) {
            case 0x03: // string
                return data >= 0 && data < strings.size() ? str(data) : (rawVal >= 0 && rawVal < strings.size() ? str(rawVal) : "");
            case 0x12: // boolean
                return data != 0 ? "true" : "false";
            case 0x04: // float
                return Float.toString(Float.intBitsToFloat(data));
            case 0x01: // reference
                return "@0x" + Integer.toHexString(data);
            case 0x02: // attribute
                return "?0x" + Integer.toHexString(data);
            case 0x1c: // null
                return "";
            case 0x10:
            case 0x11:
            default:
                if (rawVal >= 0 && rawVal < strings.size() && type == 0x03) return str(rawVal);
                return Integer.toString(data);
        }
    }

    private void readStringPool(int pos, int chs, int csize) {
        int count = u32(pos + 8);
        int flags = u32(pos + 16);
        int stringsStart = u32(pos + 20);
        boolean utf8 = (flags & (1 << 8)) != 0;
        List<String> list = new ArrayList<String>(Math.max(0, count));
        int offs = pos + chs;
        int pool = pos + stringsStart;
        int len = buf.capacity();
        Charset cs = Charset.forName("UTF-8");
        for (int i = 0; i < count; i++) {
            int off = u32(offs + i * 4);
            int sp = pool + off;
            if (sp < 0 || sp >= len) { list.add(""); continue; }
            try {
                if (utf8) {
                    int cl = u8(sp);
                    if ((cl & 0x80) != 0) { cl = ((cl & 0x7f) << 8) | u8(sp + 1); sp += 2; } else sp += 1;
                    int bl = u8(sp);
                    if ((bl & 0x80) != 0) { bl = ((bl & 0x7f) << 8) | u8(sp + 1); sp += 2; } else sp += 1;
                    if (sp + bl > len) bl = Math.max(0, len - sp);
                    byte[] b = new byte[bl];
                    buf.position(sp);
                    buf.get(b);
                    list.add(new String(b, cs));
                } else {
                    int cl = u16(sp);
                    if ((cl & 0x8000) != 0) { cl = ((cl & 0x7fff) << 16) | u16(sp + 2); sp += 4; } else sp += 2;
                    int bytes = cl * 2;
                    if (sp + bytes > len) bytes = Math.max(0, (len - sp) & ~1);
                    byte[] b = new byte[bytes];
                    buf.position(sp);
                    buf.get(b);
                    list.add(new String(b, "UTF-16LE"));
                }
            } catch (Exception e) {
                list.add("");
            }
        }
        strings = list;
    }
}