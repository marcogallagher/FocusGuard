# FocusGuard

Aplikasi Android untuk membatasi aplikasi yang bikin lupa waktu (TikTok, Instagram, dan lainnya) berdasarkan jadwal buatan sendiri.

## Fitur

- Pilih aplikasi yang dibatasi, dengan saklar per aplikasi dan saklar utama
- Banyak jadwal per aplikasi, dengan pilihan hari masing-masing
- Blokir 24 jam atau jam tertentu, dengan jam akses yang diizinkan
- Layar pemblokiran menutupi aplikasi, termasuk saat waktu akses habis ketika sedang dipakai
- Kalender mingguan (hijau: bisa dibuka, merah: diblokir)
- Menu Anti Mati untuk menjaga layanan tetap aktif
- Tampilan neo brutalism dengan ikon buatan sendiri

## Kebutuhan

Android 8.0 atau lebih baru.

## Build APK

1. Push ke branch `main`, atau jalankan manual di tab **Actions** > **Build APK** > **Run workflow**.
2. Setelah selesai, unduh `FocusGuard-apk` di bagian **Artifacts**.
3. Ekstrak zip dan pasang `app-debug.apk`.

APK debug dari GitHub Actions bisa berbeda tanda tangan di tiap build. Hapus versi lama sebelum memasang yang baru. Jadwal dan izin ADB akan ikut terhapus.

## Pemakaian

1. Buka FocusGuard, lalu tekan **NYALAKAN** untuk mengaktifkan layanan Aksesibilitas. Di Android 13+, mungkin perlu **Info aplikasi** > menu titik tiga > **Izinkan setelan terbatas** dulu.
2. Nyalakan saklar pada aplikasi yang ingin dibatasi.
3. Ketuk aplikasinya untuk mengatur hari dan jam.

Jadwal bawaan: blokir 24 jam, boleh dibuka 17.00-18.00, setiap hari.

## Anti Mati

1. Kecualikan FocusGuard dari penghemat baterai.
2. Aktifkan Autostart dan kunci aplikasi di recent.
3. Opsional, agar Aksesibilitas dinyalakan ulang otomatis, jalankan sekali:

```bash
adb shell pm grant com.focusguard android.permission.WRITE_SECURE_SETTINGS
```

## Struktur

| File | Isi |
| --- | --- |
| `Data.kt` | Jadwal, logika blokir, penyimpanan |
| `GuardService.kt` | Deteksi aplikasi aktif dan layar blokir |
| `KeepAlive.kt` | Layanan penjaga dan mulai saat boot |
| `MainActivity.kt` | Dashboard dan pengaturan jadwal |
| `SettingsActivity.kt` | Menu Anti Mati |
| `Ui.kt` | Komponen tampilan |

## Batasan

- Ini bukan penguncian tingkat sistem. Blokir bisa dilewati dengan mematikan layanan, memaksa berhenti aplikasi, safe mode, atau menghapus aplikasi.
- Nyala ulang otomatis tidak berjalan selama aplikasi dihentikan paksa, sampai FocusGuard dibuka lagi.
