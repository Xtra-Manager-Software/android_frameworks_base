# Glass Style di Notifikasi dan Volume Bar — Desain

Tanggal: 2026-12-18
Status: Disetujui (pendekatan 1 dari diskusi)

## Maksud

Kustomisasi Liquid Glass (`henshin_glass_style`, model `GlassStyle`) saat ini benar-benar
dipakai hanya oleh Pusat Kontrol (QS) dan beberapa bagiannya. Kartu notifikasi dan volume
bar menggambar kacanya sendiri dengan nilai tetap, sehingga knob seperti sudut, refraksi,
sorotan, tepi, bayangan, dan `surfaceColor` tidak berpengaruh di sana. Desain ini
menyambungkan keduanya ke style yang sama.

## Goals

- Sudut kartu notifikasi dan kapsul volume mengikuti `style.corner`.
- Refraksi kartu notifikasi mengikuti `style.refractionHeight`/`refractionAmount`.
- Garis tepi kartu notifikasi dan kaca volume menghormati `style.border`,
  `style.borderColor`, dan `style.borderAlpha`.
- `style.surfaceColor` menjadi ground kartu notifikasi dan kaca volume (jika ada).
- Bayangan volume mengikuti `style.shadow*` (radius, offset, alpha, color, on/off).
- Interaksi (press scale/depth, touch highlight) berlaku pada kapsul dan tombol volume.
- Mode solid dan gelap/terang tetap benar; preset lama (`henshin_glass_intensity`)
  tetap sebagai fallback blur.

## Non-goals

- Tidak menulis ulang kartu notifikasi sebagai Compose.
- Tidak menambahkan capture backdrop untuk jendela volume (blur sistem dipertahankan).
- Tidak mengubah kunci setelan baru; hanya konsumen `henshin_glass_style` ditambah.

## Pendekatan

1. **Samakan dengan jalur QS, secukupnya (dipilih).** Teruskan `GlassStyle` utuh ke
   `HenshinCards` (kartu notifikasi, kode view) dan ke modifier `henshinGlass()`
   (volume). Hemat, tanpa perubahan arsitektur.
2. Volume dengan `drawBackdrop` seperti QS — ditolak: jendela overlay volume butuh
   capture layar sendiri, berat dan rawan flicker.
3. Tulis ulang kartu notifikasi sebagai Compose — ditolak: proyek besar di luar cakupan.

## Rancangan

### Notifikasi (`henshin/glass/HenshinCards.kt`, `henshin/controls/HenshinControlsRepository.kt`)

- `HenshinCards.Glass` membawa `GlassStyle`. `HenshinCardsGlass(glass)` mengisinya dari
  `glass.style` (sudah tersedia di kedua pemanggil via `rememberPanelGlass`).
- `HenshinCards.setStyle(isOn, style, isSolid)`: sudut dari `style.corner`; perubahan
  style memicu `onStyleChange()` seperti sekarang.
- Repository: `combine(isHenshin, glassStyle, isSolid)` → `HenshinCards.setStyle(...)`.
  Flow `corner` lama (`henshin_controls_corner`) tidak lagi menyuplai kartu.
- `HenshinCard.draw`:
  - Lensa: `refractionHeight`/`refractionAmount` dari style (dp→px), bukan 16/32 tetap.
  - Edge: jika `borderColor` ada dan `border` hidup → stroke warna itu dengan
    `borderAlpha`; jika tidak → gradient lama diskalakan `borderAlpha`; jika `!border`
    → tanpa garis.
  - Ground: `style.surfaceColor` menggantikan `glass.surface` bila ada (selama bukan
    warna pilihan app yang pekat).

### Volume (`henshin/volume/HenshinVolume.kt`, `henshin/volume/HenshinGlass.kt`)

- `henshinGlass()` memakai style: bayangan dari `style.shadow*` (tanpa shadow layer bila
  `!style.shadow`); tepi menghormati `border`/`borderColor`/`borderAlpha` (rim gradient
  lama sebagai warna bawaan); `surfaceColor` digambar di atas tint.
- `HenshinVolume.kt`: `CORNER = 31.dp` diganti `glass.corner` (sudah dari style via
  `rememberHenshinGlass`). `TRACK_CORNER` dalam tetap.
- Tekan: `glassPress(glass.style, interaction, shape)` pada kapsul kaca dan `GlassButton`
  (interaction source baru), sehingga pressScale/pressDepth/touchHighlight berlaku.

## Yang tersisa untuk pembangun

- Urutan dan detail kecil gambar (mis. alpha sorotan di gelap) disesuaikan agar teks
  tetap terbaca; aturan: efek tidak boleh membuat kartu/kapsul sulit dibaca.
- Uji host (`checks/layout.sh`) harus tetap hijau; tambahkan penyesuaian bila ada test
  yang menyentuh `setStyle`.

## Verifikasi

- Build SystemUI di server, pasang via tmpfs, restart SystemUI.
- Di HP: ubah sudut/refraksi/warna tepi di Setelan → Liquid Glass → Terapkan; pastikan
  kartu notifikasi dan volume bar berubah. Uji preset Cair/Cerah/Gaussian, mode solid,
  gelap/terang. Pulihkan baseline setelan setelah uji.