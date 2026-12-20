# Desain inti status bar iOS

## Maksud

Gaya status bar iOS harus terlihat di ROM ini tanpa menunggu refactor Compose status icons: baterai dengan persen di dalam, isi hijau dan petir saat mengisi daya, jam semi-tebal, serta jarak ikon-baterai yang rapat. Sinyal dan label jaringan memakai ikon aktif yang sudah ada. Henshin tetap minimal seperti sekarang; OEM belum disentuh.

## Sasaran

- Berlaku di jalur yang benar-benar aktif di build `cp2a`: mobile view lama (`ModernStatusBarMobileView`), baterai Compose (`BatteryWithPercent`/`UnifiedBattery`), dan clock View.
- Pada gaya iOS, baterai selalu berbentuk ikon baterai dengan persen di dalam. Teks persen di luar dan estimasi disembunyikan. Pilihan gaya ikon baterai pengguna (teks/lingkaran) diabaikan selama gaya iOS.
- Saat mengisi daya, baterai memakai isi hijau dan petir dari `BatteryViewModel.colorProfile` dan `attribution` yang sudah ada; level kritis tetap merah.
- Jam iOS memakai `StatusBarLook.Ios` yang sudah dibaca binder clock. Jarak ikon-baterai mengikuti `StatusBarLook.iconSpacingDp`.
- Perubahan gaya berlaku langsung tanpa reboot. Nilai gaya tak dikenal tetap jatuh ke Henshin.
- Henshin tidak berubah dari tampilan minimal saat ini.

## Bukan sasaran

- Bukan dual SIM berkelompok, bukan ikon status lain (DND, lokasi, headset, earbuds, alarm, silent, Bluetooth, airplane).
- Bukan memaksa label `5GA`; label mengikuti tipe jaringan yang dilaporkan sistem (`5G`, `5G+`, dan seterusnya).
- Bukan baterai layar kunci, bukan pratinjau Setelan, bukan gaya OEM.
- Bukan menyalakan flag Compose status icons.

## Pendekatan yang dipilih

Pendekatan **A**: menyesuaikan renderer yang aktif.

Alternatif yang ditolak:

1. Overlay Compose iOS penuh akan memberi kontrol visual penuh, tetapi harus mengambil ulang data baterai dan mobile dan rawan berbeda untuk dual SIM/aktivitas.
2. Menyalakan `SystemStatusIconsInCompose` dan `NewStatusBarIcons` akan merapikan jangka panjang, tetapi menyalakan refactor platform yang belum rilis dan berisiko meregresi seluruh status bar.

## Rancangan

- Model murni `StatusBarLook` mendapat penanda kebijakan baterai, misalnya `batteryPercentInside`, dengan nilai `true` hanya untuk iOS. Model tetap bebas Android dan bisa diuji di host.
- `StatusBarRoot.addBatteryComposable` mengumpulkan `statusBarViewModel.statusBarStyle` (nilai awal Henshin) lalu meneruskan `StatusBarLook` ke `BatteryWithPercent`.
- `BatteryWithPercent` dan `UnifiedBattery` menerima `StatusBarLook` dengan nilai bawaan Henshin agar pemanggil lain (termasuk layar kunci) tidak berubah. Untuk iOS:
  - `UnifiedBattery` selalu digambar meskipun pengguna memilih gaya ikon teks, dan selalu memakai gaya ikon baterai standar.
  - Persen di dalam dipaksa memakai glyph level (`BatteryViewModel.level.glyphRepresentation()`); teks persen terpisah dan estimasi tidak digambar.
  - Warna tetap memakai `colorProfile`/`attribution` yang sudah ada, sehingga charging hijau + petir dan level kritis merah otomatis berlaku.
- `addBatteryComposable` juga menyetel padding akhir `statusIcons` ke `look.iconSpacingDp` agar jarak ikon-baterai mengikuti gaya. Henshin tetap 6dp seperti dimensi sekarang; iOS 4dp; OEM 8dp.
- Clock tidak butuh plumbing baru; `StatusBarLook.Ios` yang ada sudah mengatur weight, ukuran, dan letter spacing.
- Sinyal dan label 5G/5G+ tidak digambar ulang: ikon aktif AOSP sudah berupa empat bar vertikal bulat dan vektor `5G`/`5G+`. `5GA` hanya akan tampil bila sistem/operator memang menyediakannya.

## Uji

- Uji host untuk `StatusBarLook`: hanya iOS yang meminta persen di dalam baterai; nilai bawaan Henshin tidak berubah.
- Build ulang ROM penuh (`m bacon`), verifikasi `SystemUI.apk` ter-build dan masuk `payload.bin` lewat log, ukuran, dan hash. Tidak memeriksa gambar.
