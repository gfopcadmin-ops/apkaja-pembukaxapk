# Pembuka XAPK — APK Aja

Aplikasi Android offline buatan [APK Aja](https://apkaja.com/apk/pembuka-xapk/). Aplikasi ini tidak memasang APK; untuk memasang XAPK gunakan pengelola paket atau “adb install-multiple”. Hanya file yang kamu miliki haknya yang boleh diperiksa. Tanpa iklan, tanpa pelacakan.

## Fitur

- **Kenali file .xapk, .apks, .apkm, dan .apk**: aplikasi membaca isi arsip dan menampilkan jenisnya, nama paket, versionCode, versionName, minSdk, dan targetSdk.
- **Daftar split APK lengkap** dengan arsitektur ABI (arm64-v8a, armeabi-v7a, x86_64, …), ukuran tiap file, serta file OBB dan ukurannya.
- **Daftar izin dari AndroidManifest.xml** di dalam APK base (dibaca langsung tanpa memasang apa pun), plus SHA-256 file XAPK untuk verifikasi.
- **Ekstrak semua isi ke folder pilihanmu** (SAF, tanpa izin): base.apk, split APK, OBB, dan fail pendukung — strukturnya dipertahankan.
- **Panduan pasang XAPK di dalam aplikasi** (base + split pakai pengelola paket/ADB, OBB ke folder Android/obb). **Tanpa iklan, tanpa izin, tanpa internet.**

## Patokan perhitungan

| Bagian | Patokan |
|---|---|
| XAPK | ZIP berisi manifest.json (package_name, version_code, version_name, min_sdk_version) + base.apk/split APK + folder OBB |
| APKS | ZIP hasil bundletool (toc.pb + splits/*.apk) — isi dibaca dari tiap AndroidManifest.xml |
| APKM | ZIP bundel APKMirror (info.json + base.apk + split) — dikenali dari isi arsip |
| Cara baca manifest | Parser binary XML (AXML) bawaan: package, versionCode, versionName, minSdkVersion, targetSdkVersion, split, uses-permission |
| Ekstrak | Semua entri ditulis ke folder pilihan lewat ACTION_OPEN_DOCUMENT_TREE; nama entri disanitasi (anti zip-slip) |
| Batas | Aplikasi hanya memeriksa dan mengekstrak — tidak memasang APK/split dan tidak meminta izin REQUEST_INSTALL_PACKAGES |

## Unduh

APK resmi hanya dirilis lewat **GitHub Releases** repositori ini:

- [Rilis terbaru](../../releases/latest) — `apkaja-pembukaxapk-1.0.0.apk` + `.sha256`
- Halaman informasi & tautan: https://apkaja.com/apk/pembuka-xapk/

Verifikasi file setelah diunduh:

```bash
sha256sum apkaja-pembukaxapk-1.0.0.apk
```

Bandingkan dengan isi `apkaja-pembukaxapk-1.0.0.apk.sha256` di halaman rilis.

## Kompatibilitas

| | |
|---|---|
| Paket | `com.apkaja.pembukaxapk` |
| Versi | 1.0.0 (versionCode 1) |
| Android minimal | 7.0 (API 24) |
| Target SDK | 35 (Android 15) |
| Lisensi | MIT |
| Izin | tidak ada |
| Ukuran APK | lihat aset rilis |

## Privasi

Aplikasi membaca file arsip yang kamu pilih dan mengekstraknya ke folder pilihanmu. Tidak ada izin, tidak ada internet, tidak ada data yang dikirim keluar.

## Struktur proyek

```
AndroidManifest.xml          manifest
app.json                     metadata build (versionCode/versionName/minSdk/targetSdk)
res/values/strings.xml       nama aplikasi
res/mipmap-*/ic_launcher.png ikon peluncur
src/com/apkaja/pembukaxapk/
```

Aplikasi ini ditulis dengan **Java 8 murni + Android framework** (tanpa AndroidX, tanpa Gradle) agar mudah diaudit dan APK-nya kecil. UI disusun programatik di `MainActivity.java`.

## Cara build

Prasyarat: JDK 17, Android SDK build-tools 35.0.0 + platform `android-35`. Skrip yang dipakai APK Aja ada di `tools/build_apk.py` (aapt2 → javac → d8 → zipalign → apksigner):

```bash
python build_apk.py path/ke/proyek-ini
# hasil: dist/pembukaxapk-1.0.0.apk + dist/pembukaxapk-1.0.0.apk.sha256
```

APK publik ditandatangani dengan kunci rilis APK Aja (bukan kunci debug). Jika kamu build sendiri, tanda tangan akan berbeda sehingga harus uninstall dulu sebelum memasang build lain.

## English

**Pembuka XAPK** — offline inspector and extractor for .xapk/.apks/.apkm/.apk files: package name, version, minSdk, split APKs with ABI, OBB files, permissions parsed from binary AndroidManifest.xml, SHA-256 of the archive, one-tap extraction to a folder you choose via SAF. No ads, no permissions, no internet. MIT.

## Lisensi

[MIT](LICENSE) © 2026 APK Aja (apkaja.com)
