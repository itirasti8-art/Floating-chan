# Floating Chan

Aplikasi Android native (Kotlin + XML, tanpa Compose) dengan tema senja ala *Kimi no Na wa*.
Package: `com.floatingchan.app` · minSdk 24 · targetSdk 34.

## Build otomatis
Push ke GitHub (branch `main`) → tab **Actions** → workflow **Build APK** →
unduh artifact **FloatingChan-app-debug** (berisi `app-debug.apk`).

## Setelah install
1. Buka aplikasi → **Buka Pengaturan Aksesibilitas** → aktifkan **Floating Chan Service**.
2. Tekan **Tampilkan Bubble** → izinkan "Tampil di atas aplikasi lain".
3. Tap bubble → pilih Search / Translate / Gallery.

Catatan: pilih-area-layar (tangkapan layar via Accessibility) butuh Android 11+. OCR memakai ML Kit (teks Latin).
