# PENDAPE – Penilaian Digital Peserta Didik
CBT Android offline. Dikembangkan oleh Niko EA, M.Pd.

- **Guru** (PIN 123456): unggah PDF soal → input kunci → buat file .json → kirim.
- **Siswa**: pilih file .json → token → ujian (layar disematkan, anti screenshot).

## Build
Push ke GitHub, buka tab **Actions** → unduh artifact `PENDAPE-apk`.
Build lokal: unduh `PlusJakartaSans[wght].ttf` dari Google Fonts, simpan sebagai
`app/src/main/res/font/plus_jakarta_sans.ttf`, lalu `gradle assembleDebug`.

## Catatan layar tersemat
Tanpa Device Owner, Android meminta konfirmasi "Sematkan layar" saat ujian dimulai.
Untuk kunci penuh tanpa konfirmasi, jadikan app ini Device Owner (via adb).
