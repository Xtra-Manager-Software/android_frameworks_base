# Glass Style di Notifikasi dan Volume Bar — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Sambungkan kustomisasi Liquid Glass (`henshin_glass_style`, model `GlassStyle`) ke kartu notifikasi dan volume bar, sehingga semua knob (sudut, refraksi, tepi, sorotan, bayangan, warna, interaksi) benar-benar dipakai di kedua tempat.

**Architecture:** Teruskan `GlassStyle` utuh ke `HenshinCards` (kartu notifikasi, kode view lama) dan ke modifier `henshinGlass()` (volume). Hemat, tanpa perubahan arsitektur. Sudut/reffraksi/tepi/bayangan/interaksi diambil dari style yang sudah dibaca oleh `rememberPanelGlass` di pemanggil.

**Tech Stack:** Kotlin, Jetpack Compose (volume), View-based (kartu notifikasi), SystemUI scene/shade, JUnit host tests, device build + adb verifikasi.

**Spec:** `docs/superpowers/specs/2026-12-18-glass-style-notifications-volume-design.md`

## Global Constraints

- Apply ke mode Terpisah dan Gabungan, portrait dan landscape, gelap/terang.
- Apply ke Liquid Glass dan Solid; blur sistem di volume tidak diubah.
- Jangan ubah kunci setelan baru; hanya konsumen `henshin_glass_style` ditambah.
- Host suite `checks/layout.sh` harus tetap hijau (56/56 atau lebih).
- Build SystemUI di server, pasang via tmpfs, restart SystemUI, verifikasi di HP `5fc99726`.

## Review Focus

- Kartu notifikasi: sudut, refraksi, tepi, `surfaceColor` benar di gelap/terang dan solid/glass.
- Volume: kapsul/tombol sudut dari style; tepi/sorotan/bayangan ikut style; tekan (press scale/depth/highlight) hidup.
- Preset Cair/Cerah/Gaussian: semuanya kelihatan beda di notifikasi dan volume.
- Fallback: `henshin_glass_intensity` lama tetap jadi blur sampai style disimpan sekali.
- RTL, font besar, mode solid: tidak pecah; teks tetap terbaca.

---

### Task 1: Perluas `HenshinCards` menerima `GlassStyle` utuh

**Files:**
- Modify: `packages/SystemUI/src/com/android/systemui/henshin/glass/HenshinCards.kt`
- Modify: `packages/SystemUI/src/com/android/systemui/henshin/controls/HenshinControlsRepository.kt`
- Test: `packages/SystemUI/multivalentTests/src/com/android/systemui/henshin/glass/HenshinCardsTest.kt` (baru)

**Interfaces:**
- Consumes: `GlassStyle` (dari `rememberPanelGlass` → `HenshinGlass.style`).
- Produces: `HenshinCards.Glass` membawa `style: GlassStyle`; `setStyle(isOn, style, isSolid)`; `HenshinCard.draw` memakai style utuh.

- [ ] **Step 1: Tulis test gagal untuk `HenshinCards.Glass` membawa style dan `setStyle` memakai `style.corner`**

```kotlin
@Test fun glassCarriesStyle() {
    val style = GlassStyle.Liquid.copy(corner = 80, refractionHeight = 10f, refractionAmount = 20f)
    val glass = HenshinCards.Glass(null, 1f, 1f, 0xFF111111, true, style = style)
    assertEquals(style, glass.style)
}

@Test fun setStyleUsesCorner() {
    HenshinCards.setStyle(true, GlassStyle.Liquid.copy(corner = 60), false)
    assertEquals(HenshinGlass.corner(60), HenshinCards.corner)
}
```

- [ ] **Step 2: Jalankan test host dan pastikan gagal (tipe/field belum ada)**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
# Expected: kompilasi gagal pada HenshinCards.Glass.style / setStyle signature
```

- [ ] **Step 3: Implement `HenshinCards.Glass(style: GlassStyle)` dan `setStyle(isOn, style: GlassStyle, isSolid)`**

- `HenshinCards.Glass` tambahkan field `val style: GlassStyle = GlassStyle.Liquid`
- `setStyle(isOn: Boolean, style: GlassStyle, isSolid: Boolean)`: simpan `corner = HenshinGlass.corner(style.corner)`, `this.isSolid = isOn && isSolid`, panggil `onStyleChange()`.
- `HenshinCardsGlass(glass: HenshinGlass)` isi `HenshinCards.Glass(..., style = glass.style)`.

- [ ] **Step 4: Jalankan test host, pastikan lulus**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
# Expected: semua test lulus (termasuk yang baru)
```

- [ ] **Step 5: Commit**

```bash
git add packages/SystemUI/src/com/android/systemui/henshin/glass/HenshinCards.kt
git add packages/SystemUI/multivalentTests/src/com/android/systemui/henshin/glass/HenshinCardsTest.kt
git commit -m "henshin: Glass carries full GlassStyle; setStyle uses style.corner"
```

---

### Task 2: Repository menyuplai style utuh ke `HenshinCards`

**Files:**
- Modify: `packages/SystemUI/src/com/android/systemui/henshin/controls/HenshinControlsRepository.kt`
- Test: (host test existing akan meliput melalui `GlassStyleTest`)

**Interfaces:**
- Consumes: `glassStyle: StateFlow<GlassStyle>`, `isSolid: StateFlow<Boolean>`, `isHenshin: StateFlow<Boolean>`.
- Produces: `combine(isHenshin, glassStyle, isSolid) → HenshinCards.setStyle(isHenshin, glassStyle, isSolid)`.

- [ ] **Step 1: Tulis test gagal bahwa flow baru mengirim style utuh (bisa dicek via `GlassStyleTest` existing atau tambah assertions di `HenshinControlsRepositoryTest` jika ada; untuk sekarang gunakan test host existing)**

```bash
# Gunakan test host existing; pastikan kombinasi baru tidak merusak test GlassStyleTest
```

- [ ] **Step 2: Implement `combine(isHenshin, glassStyle, isSolid)` menggantikan `combine(isHenshin, corner, isSolid)`**

- Hapus dependensi `corner` lama (flow `henshin_controls_corner` tidak lagi dipakai kartu).
- `HenshinCards.setStyle(isHenshin, style, isSolid)` dipanggil saat salah satu berubah.

- [ ] **Step 3: Jalankan test host, pastikan lulus (termasuk `GlassStyleTest`)**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
```

- [ ] **Step 4: Commit**

```bash
git add packages/SystemUI/src/com/android/systemui/henshin/controls/HenshinControlsRepository.kt
git commit -m "henshin: repository feeds full GlassStyle to HenshinCards"
```

---

### Task 3: `HenshinCard.draw` memakai style utuh (refraksi, tepi, ground)

**Files:**
- Modify: `packages/SystemUI/src/com/android/systemui/henshin/glass/HenshinCards.kt` (method `draw`, class `HenshinCard`)

**Interfaces:**
- Consumes: `HenshinCards.Glass.style` (via `HenshinCards.glass`).
- Produces: lensa dari `style.refractionHeight/Amount`, tepi dari `style.border/borderColor/borderAlpha`, ground dari `style.surfaceColor`.

- [ ] **Step 1: Tulis test gagal (host) bahwa lensa pakai style.refraction* dan tepi pakai style.border***

```kotlin
// Di HenshinCardsTest — verifikasi nilai yang dipakai LensEffect.of(...) dan stroke edge
```

- [ ] **Step 2: Jalankan test host, pastikan gagal (nilai masih hardcode)**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
```

- [ ] **Step 3: Implement `HenshinCard.draw`:**

- Lensa: ganti `16 * density, 32 * density` dengan `style.refractionHeight.dp.toPx(), style.refractionAmount.dp.toPx()`.
- Edge: jika `style.border && style.borderColor != null` → stroke `Color(style.borderColor).copy(alpha = style.borderAlpha)`. Jika `style.border` tapi tidak ada `borderColor` → gradient lama diskalakan `style.borderAlpha`. Jika `!style.border` → tanpa garis.
- Ground: `val chosenSurface = style.surfaceColor?.let { Color(it) } ?: glass.surface`; gambar itu (tanpa mengganti logika app color pekat).

- [ ] **Step 4: Jalankan test host, pastikan lulus**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
```

- [ ] **Step 5: Commit**

```bash
git add packages/SystemUI/src/com/android/systemui/henshin/glass/HenshinCards.kt
git commit -m "henshin: cards use style.refractionHeight/Amount, border, surfaceColor"
```

---

### Task 4: Volume `henshinGlass()` memakai style utuh (bayangan, tepi, ground, sudut)

**Files:**
- Modify: `packages/SystemUI/src/com/android/systemui/henshin/volume/HenshinGlass.kt` (modifier `henshinGlass`)
- Modify: `packages/SystemUI/src/com/android/systemui/henshin/volume/HenshinVolume.kt` (ganti `CORNER` dengan `glass.corner`)

**Interfaces:**
- Consumes: `HenshinGlass.style` (via `rememberHenshinGlass`).
- Produces: shadow layer dari `style.shadow*`, rim/edge dari `style.border*`, ground dari `style.surfaceColor`, sudut dari `style.corner` (via `glass.corner`).

- [ ] **Step 1: Tulis test gagal (host) bahwa `henshinGlass` menggambar shadow/border/ground dari style**

```kotlin
// Di GlassStyleTest atau test baru — verifikasi parameter shadow/rim/surfaceColor
```

- [ ] **Step 2: Jalankan test host, pastikan gagal**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
```

- [ ] **Step 3: Implement `Modifier.henshinGlass`:**

- Shadow: `if (glass.style.shadow) { radius=style.shadowRadius.dp, offset=(0, style.shadowOffset.dp), color=style.shadowColor?.let{Color(it)}?:Color(0xFF0B1220).copy(alpha=if(night)..else..) }` else tidak gambar shadow layer.
- Rim/edge: jika `glass.style.border && glass.style.borderColor != null` → stroke `Color(borderColor).copy(alpha=borderAlpha)`. Jika `border` tapi tidak ada `borderColor` → gradient `glass.rimTop/bottom` diskalakan `borderAlpha`. Jika `!border` → tanpa rim.
- Ground: `drawRect(glass.style.surfaceColor?.let{Color(it)} ?: glass.tint)` di atas tint.
- Sudut: `val radius = min(glass.corner.toPx(), size.minDimension / 2)` (pakai `glass.corner` yang sudah dari style via `rememberHenshinGlass`).

- [ ] **Step 4: `HenshinVolume.kt` ganti `CORNER = 31.dp` → `glass.corner` (sudah dari style). `TRACK_CORNER` tetap internal.**

- [ ] **Step 5: Jalankan test host, pastikan lulus**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
```

- [ ] **Step 6: Commit**

```bash
git add packages/SystemUI/src/com/android/systemui/henshin/volume/HenshinGlass.kt
git add packages/SystemUI/src/com/android/systemui/henshin/volume/HenshinVolume.kt
git commit -m "henshin: volume uses style.shadow, border, surfaceColor, corner"
```

---

### Task 5: Volume press/interaksi pakai `glassPress(style, ...)`

**Files:**
- Modify: `packages/SystemUI/src/com/android/systemui/henshin/volume/HenshinVolume.kt` (kapsul kaca, `GlassButton`)

**Interfaces:**
- Consumes: `glass.style` (sudah ada), `MutableInteractionSource` baru untuk kapsul.
- Produces: press scale/depth/touchHighlight dari `glass.style` pada kapsul dan tombol.

- [ ] **Step 1: Tulis test gagal (host) bahwa kapsul dan tombol animasi press**

```kotlin
// Verifikasi Modifier.glassPress dipakai di kapsul dan GlassButton
```

- [ ] **Step 2: Jalankan test host, pastikan gagal**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
```

- [ ] **Step 3: Implement:**

- Kapsul: bungkus `Track(...).block(glass)` dengan `.glassPress(glass.style, remember { MutableInteractionSource() }, glass.shape)`.
- `GlassButton`: tambahkan `interactionSource = remember { MutableInteractionSource() }`, bungkus modifier dengan `.glassPress(glass.style, interactionSource, CircleShape)`.

- [ ] **Step 4: Jalankan test host, pastikan lulus**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
```

- [ ] **Step 5: Commit**

```bash
git add packages/SystemUI/src/com/android/systemui/henshin/volume/HenshinVolume.kt
git commit -m "henshin: volume press uses glassPress with style.pressScale/Depth/Highlight"
```

---

### Task 6: Build server, install, verifikasi di HP

**Files:** (tidak ada file kode; langkah build/deploy)

- [ ] **Step 1: Build SystemUI di server**

```bash
cd /serverhive/steambot12/los && \
ulimit -n 65536 && \
export ROOMSERVICE_DRYRUN=true TARGET_PRODUCT=lineage_marble TARGET_RELEASE=cp2a TARGET_BUILD_VARIANT=userdebug TARGET_BUILD_TYPE=release TARGET_BUILD_APPS= LINEAGE_BUILD=marble INLINE_KERNEL_BUILDING=true WITH_GMS=true && \
source build/envsetup.sh >/dev/null && \
m SystemUI 2>&1 | tee /tmp/sysui-build.log
# Expected: "#### build completed successfully ####"
```

- [ ] **Step 2: Download APK, upload ke workspace**

```bash
# Dari server: out/target/product/marble/system_ext/priv-app/SystemUI/SystemUI.apk
# md5 harus cocok build sebelumnya
```

- [ ] **Step 3: Pasang via tmpfs, restart SystemUI**

```bash
cd ~/Android/Sdk/platform-tools
./adb root; sleep 3
./adb shell 'mount -t tmpfs -o rw,seclabel,nosuid,nodev,noexec,relatime,size=409600k,mode=755 tmpfs /system_ext/priv-app/SystemUI'
./adb shell 'cp /data/local/tmp/SystemUI-new.apk /system_ext/priv-app/SystemUI/SystemUI.apk && chmod 644 /system_ext/priv-app/SystemUI/SystemUI.apk && restorecon /system_ext/priv-app/SystemUI/SystemUI.apk'
./adb shell 'killall com.android.systemui; sleep 5; pidof com.android.systemui'
# Expected: SystemUI hidup (pid baru), tidak crash
```

- [ ] **Step 4: Verifikasi di HP**

```bash
# Buka Setelan → Tampilan → Liquid Glass
# Ganti preset Cair/Cerah/Gaussian → Terapkan
# Buka shade (notifikasi), buka volume bar
# Pastikan: sudut, refraksi, tepi, bayangan, surfaceColor, press animasi ikut style
# Mode gelap: cmd uimode night yes → cek sama
# Solid: setelan "Solid material" → cek tidak blur, warna solid
```

- [ ] **Step 5: Pulihkan baseline device**

```bash
# Reboot untuk drop tmpfs
./adb reboot; sleep 75; ./adb wait-for-device
# Setelan: henshin_glass_style=null, henshin_glass_intensity=13, henshin_controls=null
./adb shell 'settings delete secure henshin_glass_style; settings put secure henshin_glass_intensity 13; settings delete secure henshin_controls'
# sysui_qs_tiles baseline
./adb shell 'settings put secure sysui_qs_tiles "wifi,bt,cell,cast,dnd,airplane,rotation,flashlight,controls,screenrecord,saver,dark,alarm,wallet,cameratoggle,mictoggle,battery,nfc"'
```

- [ ] **Step 6: Update progress.md ledger dan NOTES.md, commit branch**

```bash
cd /home/gustyxpower/Documents/android_frameworks_base_henshin_expanded
git add docs/superpowers/specs/2026-12-18-glass-style-notifications-volume-design.md
git add docs/superpowers/plans/2026-12-18-glass-style-notifications-volume.md
git commit -m "docs: add spec and plan for glass style in notifications and volume"
```

---

### Task 7: Host suite sanity (sudah dijalankan tiap task, tapi pastikan akhir)

- [ ] **Step 1: Jalankan `checks/layout.sh` terakhir kali**

```bash
cd /home/gustyxpower/Documents/settings-ios-tools && ./checks/layout.sh
# Expected: 56/56 atau lebih, semua hijau
```

- [ ] **Step 2: Commit final kalau ada perubahan test**

```bash
git add -A
git commit -m "henshin: glass style wired to notifications and volume"
```

---

## Execution Handoff

**Plan complete and saved to `docs/superpowers/plans/2026-12-18-glass-style-notifications-volume.md`. Please review the plan. Which execution approach would you prefer?**

- **Subagent-driven** - A fresh subagent implements each task and a fresh reviewer checks it before the next one starts, then a whole-branch review at the end. Most thorough; costs a fresh context per task and per review.
- **Native** - I implement every task myself in this session, the way this harness runs work, then one fresh reviewer on the most capable model checks the whole branch. Cheapest and fastest; no independent review until the end. Runs well with a mid-tier session model, since the plan carries the design.

**For this plan I recommend Native, because the tasks are tightly coupled (each modifies the same few files in sequence), the interfaces are fully specified, and a shipped mistake would be caught by the device verification step. Does the plan capture what you want, and which approach should we use?**