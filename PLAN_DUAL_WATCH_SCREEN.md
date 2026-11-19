# Plan: Dual Watch Screen (2 Full YouTube Watch Screens)

Dokumen ini adalah rencana perubahan **Dual Tab Mode** di **FlufPlay / PrismPlayer** (`id.flufclip.player`) agar tampilan dan interaksi di dalam `DualWatchScreen.kt` berubah dari *mini slot card* sederhana menjadi **2 Watch Screen YouTube App utuh (Split 50:50)** yang masing-masing memiliki kontrol video penuh (`PlayerControlsOverlay`), menu pengaturan resolusi/audio/kecepatan/subtitle per-layar (`QualityDialog`), serta detail video & aksi lengkap (`VideoDetails`, komentar/live chat, deskripsi, unduhan, dan rekomendasi).

> **Referensi Desain Interaktif:** [`docs/prototypes/dual-mode-prototype.html`](docs/prototypes/dual-mode-prototype.html)
> **Dokumen Dasar Dual Mode:** [`PLAN_DUAL_TAB_MODE.md`](PLAN_DUAL_TAB_MODE.md)

---

## 0. Masalah Saat Ini & Tujuan Perubahan

### Kondisi Saat Ini (`DualWatchScreen.kt`)
1. **Kontrol Video Terlalu Sederhana**:
   - Hanya menggunakan `LinearProgressIndicator` statis + 2 tombol kecil (`Pause` dan `Audio`).
   - Tidak bisa *tap* untuk buka/tutup overlay kontrol, *double-tap seek* (`-10s` / `+10s`), *long-press* `2x` speed, atau menggeser *scrubbing timebar* merah ber-chapter seperti mode Watch biasa.
2. **Tidak Bisa Pilih Resolusi & Pengaturan Player Per-Tab**:
   - Meskipun `DualTabController` (`DualTabState.kt:107-108`) sudah menyimpan `trackState1` dan `trackState2` (`PlaybackTrackState`), belum ada tombol **Settings (`⚙️`)** di masing-masing player untuk membuka `QualityDialog` (pilih resolusi `144p`–`1080p60+`, *playback speed*, *audio track*, *subtitle/CC*, dan *lock screen*).
3. **Tampilan Detail & Layout Belum Seperti Watch Screen YouTube**:
   - Di Mobile Portrait masih berupa 2 kotak player kecil di atas + 1 *drawer* gabungan di bawah.
   - Belum menampilkan informasi & aksi Watch Screen utuh (`VideoDetails`: deskripsi, channel + tombol Subscribe, Like/Dislike, Share, Download, Save, panel Komentar/Live Chat, dan daftar rekomendasi per-layar).

### Tujuan Akhir
1. **Split 2 Watch Screen Utuh (50:50)**:
   - **Mobile Portrait (`!wide`)**: Dibagi **Atas–Bawah (50:50)** — `Screen 1` di separuh atas dan `Screen 2` di separuh bawah.
   - **Tablet / Landscape (`wide`)**: Dibagi **Kiri–Kanan (50:50)** — `Screen 1` di kiri dan `Screen 2` di kanan.
   - Masing-masing separuh layar adalah **Watch Screen mandiri** yang berisi Video Player di bagian atas pane + area scroll (`LazyColumn`) berisi `VideoDetails`, teaser komentar/chat, dan daftar *Up Next / Related* di bawahnya, serta mendukung mode *Fullscreen* per-pane.
2. **Reuse Komponen Asli (Anti Over-Engineering)**:
   - Memakai ulang komponen yang sudah ada di codebase: `PlayerControlsOverlay`, `QualityDialog`, `PlaybackTrackState`, `VideoDetails`, `CommentsPanel`, `DescriptionPanel`, `ChaptersPanel`, `LiveChatPanel`, dan `DownloadDialog`.

---

## 1. Pemetaan File yang Disentuh (Scope Lock)

| File | Peran Saat Ini | Rencana Perubahan (Minimal Diff) |
|---|---|---|
| `DualTabState.kt` | Menyimpan `DualTabSlotState`, `DualTabModel`, dan `DualTabController` (`trackState1`, `trackState2`) | - Hapus pembatasan paksa `minOf(maxVideoHeight, 720)` ketika user memilih resolusi manual via `QualityDialog` pada Slot 2 (tetap gunakan batas aman `720p` hanya untuk inisialisasi awal `auto`, sementara pilihan manual mengikuti `QualityDialog`).<br>- Tambah state ringan per-slot bila diperlukan (`locked: Boolean`, `fullscreenSlot: Int?`). |
| `QualityDialog.kt` | Menampilkan popup/bottom-sheet pengaturan kualitas, speed, audio, subtitle, lock screen | - Tambah parameter opsional `forceBottomSheet: Boolean = false` pada `QualityDialog(...)` (baris 183) agar saat dipanggil dari `DualWatchScreen` di layar lebar/tablet tetap tampil sebagai `ModalBottomSheet` yang rapi (tidak memakai `Popup` dengan offset `wideWatchPlayerWidth` milik single player).<br>- Seluruh pemanggil lama (`WatchPageHost.kt`) tidak terpengaruh karena nilai default `false`. |
| `DualWatchScreen.kt` | UI layar tonton Dual Mode | - Ganti layout *stacked mini-card + single drawer* menjadi **2 pane Watch Screen mandiri (50:50)** (`DualWatchPane`: atas–bawah di Mobile Portrait, kiri–kanan di Tablet/Landscape).<br>- Pasang `PlayerControlsOverlay` di setiap viewport player beserta badge/tombol cepat Mute & indikator Screen.<br>- Pasang `VideoDetails`, panel per-pane (`description`, `comments`, `chapters`, `chat`), `QualityDialog` per-slot (terhubung ke `controller.trackStateFor(slotId)`), dan `DownloadDialog` per-slot. |
| `AppRoot.kt` | Menyambungkan `DualWatchScreen` dengan state global & aksi akun/unduhan | - Teruskan callback aksi yang sudah ada di `AppRoot.kt` ke `DualWatchScreen`: `autoplay`, `onAutoplayChange`, `onSetMaxVideoHeight`, `onOpenChannel`, `onOpenLink`, `onShareVideo`, `onCopyVideoLink`, `onClipVideo`, `onRateWatch`, `onSaveWatch`, `onSubscribeWatch`, `onNotificationPreference`, dan `onStartDownload`. |

> **Catatan Scope Lock:** File di luar 4 file di atas **tidak perlu diubah**.

---

## 2. Fase Implementasi Bertahap (Checkpoints)

### Fase 1: Penyesuaian `DualTabState.kt` & `QualityDialog.kt`

**Tujuan:** Menyiapkan dukungan pengaturan kualitas/track per-slot dan tampilan `QualityDialog` untuk mode dual tanpa merusak pemanggil yang sudah ada.

1. **`QualityDialog.kt` (Surgical Edit)**
   - Tambahkan parameter default `forceBottomSheet: Boolean = false` pada signature `QualityDialog` (baris 183).
   - Ubah kondisi popup wide (baris 218) dari:
     ```kotlin
     if (wide && page == "menu") {
     ```
     menjadi:
     ```kotlin
     if (wide && !forceBottomSheet && page == "menu") {
     ```
   - Verifikasi *call-site*: `WatchPageHost.kt:246` tetap berjalan tanpa perubahan.

2. **`DualTabState.kt`**
   - Tambahkan properti `locked: Boolean = false` pada `DualTabSlotState` (baris 21) serta helper `setLocked(slotId: Int, locked: Boolean)` pada `DualTabModel` untuk fitur **Lock Screen** per-player.
   - Tambahkan state `fullscreenSlot: Int?` (`null`, `1`, atau `2`) pada `DualTabModel` agar salah satu screen dapat diperbesar menjadi 1 layar penuh sementara waktu dan dikembalikan ke split 50:50 dengan tombol *fullscreen* atau *Back*.
   - Pastikan fungsi `retrySlot(slotId, ...)` tersedia di `DualTabController` untuk meneruskan aksi `onRetryPlayback` dari `PlayerControlsOverlay`.

---

### Fase 2: Membangun `DualWatchPane` (Watch Screen Utuh per-Layar) di `DualWatchScreen.kt`

**Tujuan:** Mengubah masing-masing slot (`Slot 1` dan `Slot 2`) menjadi satu kesatuan Watch Screen seperti `WatchPageHost` + `WatchScreen` + `FloatingPlayer`.

1. **Struktur Layout Utama di `DualWatchScreen.kt`**
   - **Header Bar Kompak (`DualWorkspaceBar`)**:
     - Tetap di bagian paling atas (tinggi kompak ~36–40dp): tombol `Back (←)`, `Swap (⇅)`, toggle `Focus Audio / Mix Audio`, dan indikator `Fokus: Screen X`. Disembunyikan otomatis saat salah satu slot sedang dalam mode `fullscreenSlot != null`.
   - **Grid 2 Watch Screen (50:50)**:
     - Jika `fullscreenSlot != null`: tampilkan hanya `DualWatchPane` milik slot tersebut secara `fillMaxSize()`.
     - Jika `wide` (`isWideWatchLayout(maxWidth, maxHeight)`): gunakan `Row(Modifier.fillMaxSize())` dengan 2 `DualWatchPane` masing-masing `Modifier.weight(1f).fillMaxHeight()`, dipisahkan `VerticalDivider(1.dp, Color(0xFF272727))`.
     - Jika `!wide` (Mobile Portrait): gunakan `Column(Modifier.fillMaxSize())` dengan 2 `DualWatchPane` masing-masing `Modifier.weight(1f).fillMaxWidth()`, dipisahkan `HorizontalDivider(1.5.dp, Color(0xFF272727))`.

2. **Bagian Video Player di Dalam `DualWatchPane`**
   - Tinggi area player:
     - Saat `paneFullscreen == true`: `Modifier.fillMaxSize()`.
     - Saat Mobile Portrait split (`!wide`): tinggi proporsional `156.dp`–`180.dp` (atau ~42% tinggi pane) agar area detail & rekomendasi di bawahnya tetap lega untuk di-scroll.
     - Saat Tablet/Landscape split (`wide`): `Modifier.fillMaxWidth().aspectRatio(16f / 9f)`.
   - Di atas `AndroidView` (`R.layout.floating_player`), pasang **`PlayerControlsOverlay`** asli dari `PlayerControls.kt`:
     - Mendukung: *tap* untuk toggle kontrol, *double-tap* kiri/kanan untuk *seek* dengan animasi `SeekRipple`, *long-press* `2x` speed, *scrubbing* `TimeBar` merah beserta *storyboard preview* (`ScrubPreview`) dan segmen chapter, tombol *Previous / Play-Pause / Next*, tombol *Autoplay*, *Subtitles (`CC`)*, *Settings (`⚙️`)*, dan *Fullscreen*.
     - Tambahkan chip/tombol kecil di pojok atas/bawah player untuk:
       - Indikator **`SCREEN 1` / `SCREEN 2`** (warna aksen biru/hijau).
       - Tombol cepat **Mute / Audio (`🔇` / `🔊`)** khusus slot tersebut.
   - Saat `slot.locked == true`, tampilkan overlay `"Screen locked · Tap to unlock"` persis seperti di `FloatingPlayer.kt:253-267`.

3. **Bagian Detail, Engagement & Rekomendasi di Bawah Player (`LazyColumn` per-Pane)**
   - Saat `info != null` dan tidak sedang `paneFullscreen`:
     - Gunakan `rememberComments(info.url)`, `rememberLiveChat(...)`, dan `rememberWatchRecommendations(info, YouTubeAuth.sessionRevision)` untuk slot tersebut.
     - Item 1: **`VideoDetails(...)`** asli dari `WatchDetails.kt` (judul + teaser deskripsi, info channel + tombol Subscribe, baris chip Like/Dislike, Share, Download, Save, More, serta kartu teaser Komentar / Live Chat).
     - Item 2: Baris aksi tambahan khusus Dual Mode (chip **"Ganti Video Screen X"** untuk memilih dari beranda/pencarian).
     - Item 3+: Daftar rekomendasi / *Up Next* (`VideoCard` atau kartu rekomendasi kompak) yang ketika diklik langsung memuat video tersebut ke dalam slot yang bersangkutan (`loadRelated(slotId, item)`).
   - **Sub-Panel di Dalam Pane (`DescriptionPanel`, `CommentsPanel`, `ChaptersPanel`, `LiveChatPanel`)**:
     - Ketika user mengetuk deskripsi, chapter, komentar, atau live chat pada `Screen 1`, panel tersebut terbuka **hanya di area bawah `Screen 1`** (menutupi daftar rekomendasi `Screen 1` saja), sehingga `Screen 2` tetap terlihat dan tidak terganggu.

4. **Dialog Pengaturan (`QualityDialog`) & Unduhan (`DownloadDialog`) per-Slot**
   - Masing-masing slot dapat membuka `QualityDialog(forceBottomSheet = true, ...)` yang terhubung langsung ke:
     - `player = slotPlayer` (`primaryPlayer` untuk Slot 1, `secondaryPlayer` untuk Slot 2)
     - `trackState = controller.trackStateFor(slotId)`
   - Perubahan kualitas (`Auto`, `Higher picture quality`, `Data saver`, maupun resolusi spesifik di `Advanced` seperti `1080p`, `720p`, `480p`, `360p`), *playback speed*, *audio track*, dan *subtitle* langsung diterapkan ke `slotPlayer` dan `trackState` milik slot tersebut.

---

### Fase 3: Integrasi Callback di `AppRoot.kt`

**Tujuan:** Menghubungkan `DualWatchScreen` dengan fungsi-fungsi aksi yang sudah ada di `AppRoot.kt` tanpa duplikasi logika.

1. Di `AppRoot.kt` (sekitar baris 2635–2656), lengkapi pemanggilan `DualWatchScreen(...)` dengan meneruskan helper yang sudah ada di `App()`:
   - `autoplay = autoplay`
   - `onAutoplayChange = { autoplay = it; watchPrefs.edit().putBoolean("autoplay", it).apply() }`
   - `onSetMaxVideoHeight = { setMaxVideoHeightPreference(it) }`
   - `onOpenChannel = { url -> dualWatchOpen = false; openChannel(url) }`
   - `onOpenLink = { info, url -> openLink(info, url) }`
   - `onShareVideo = { info -> shareVideo(info) }`
   - `onCopyVideoLink = { info -> copyVideoLink(info) }`
   - `onClipVideo = { info, slotPlayer -> ... }`
   - `onRateWatch = { info, delta -> rateWatch(info, delta) }`
   - `onSaveWatch = { info -> saveWatch(info) }`
   - `onSubscribeWatch = { info, sub -> subscribeWatch(info, sub) }`
   - `onNotificationPreference = { channelId, pref -> setChannelNotificationPref(channelId, pref) }`
   - `onStartDownload = { info, height, audio -> startDownload(info, height, audio) }`

---

## 3. Urutan Pengerjaan & Verifikasi

1. [x] **Checkpoint 1**: Edit `DualTabState.kt` dan `QualityDialog.kt` (tambah state lock/fullscreen slot & parameter `forceBottomSheet`).
2. [x] **Checkpoint 2**: Refactor `DualWatchScreen.kt` menjadi 2 `DualWatchPane` utuh dengan `PlayerControlsOverlay`, `VideoDetails`, sub-panel komentar/deskripsi/chapter/chat, serta `QualityDialog` & `DownloadDialog` per-slot.
3. [x] **Checkpoint 3**: Sambungkan parameter callback di `AppRoot.kt`.
4. [x] **Checkpoint 4 (Verifikasi & Cleanup)**:
   - Jalankan kompilasi dan unit test menggunakan `--no-daemon`:
     ```powershell
     .\gradlew.bat --no-daemon :app:compileDebugKotlin :app:testDebugUnitTest
     ```
     Hasil: `BUILD SUCCESSFUL` (22 tasks: 7 executed, 15 up-to-date).
   - Hentikan daemon Gradle segera setelah selesai sesuai aturan `AGENTS.md`:
     ```powershell
     .\gradlew.bat --stop
     ```
     Hasil: `No Gradle daemons are running.`

---

## 4. Checklist Pengujian Fungsional (Manual di Perangkat / Emulator)

- [ ] **Split 50:50 Responsif**: Mobile Portrait membagi 2 Watch Screen atas–bawah; Tablet/Landscape membagi 2 Watch Screen kiri–kanan.
- [ ] **Kontrol Player Identik Mode Biasa**: Tap tampil/sembunyikan kontrol, double-tap seek `-10s`/`+10s`, long-press `2x`, scrub timebar merah, tombol CC, Autoplay, Previous/Play-Pause/Next berfungsi di kedua layar.
- [ ] **Pilih Resolusi Independen (`QualityDialog`)**: Mengubah resolusi di Screen 1 (mis. ke `1080p`) dan di Screen 2 (mis. ke `480p` atau `720p`) berjalan independen tanpa mempengaruhi layar sebelahnya.
- [ ] **Speed, Audio Track & Subtitle Independen**: Mengubah speed (mis. `1.5x`), track bahasa audio, atau menyalakan CC di salah satu layar bekerja hanya untuk layar tersebut.
- [ ] **Detail & Engagement Per-Layar**: Like/Dislike, Subscribe, Save, Share, Download, serta buka tutup panel Deskripsi/Komentar/Chapters/Live Chat berfungsi di dalam masing-masing layar.
- [ ] **Fullscreen Per-Layar**: Menekan tombol Fullscreen (`⛶`) pada Screen 1 atau Screen 2 memperbesar layar tersebut menjadi penuh, dan menekan keluar/Back mengembalikannya ke tampilan split 2 layar.
- [ ] **Audio Focus & Swap**: Kebijakan `Focus Audio` (otomatis unmute layar yang sedang disentuh/difokuskan) dan `Mix Audio` (kedua layar berbunyi) serta tombol `Swap` tetap berfungsi normal.

---

## 5. Ringkasan Pekerjaan yang Sudah Dikerjakan

1. **`QualityDialog.kt`**
   - Menambahkan parameter opsional `forceBottomSheet: Boolean = false` pada `QualityDialog(...)` dan mengubah kondisi wide popup menjadi `if (wide && !forceBottomSheet && page == "menu")` agar mode dual tetap menggunakan `ModalBottomSheet` di layar lebar maupun sempit tanpa mengubah pemanggil di `WatchPageHost.kt`.
2. **`DualTabState.kt`**
   - Menambahkan `locked: Boolean = false` pada `DualTabSlotState` (direset ke `false` saat `loadIntoSlot`), serta `fullscreenSlot: Int?`, `setLocked(slotId, locked)`, dan `updateFullscreenSlot(slotId)` pada `DualTabModel` (dan direset di `reset()`).
   - Menambahkan `retrySlot(...)` pada `DualTabController` (mengosongkan cache `VideoRepository.evict` lalu memanggil `loadIntoSlot` dengan `resumeMs`), serta helper internal `slotItemOf(...)`.
   - Pembatasan `minOf(maxVideoHeight, 720)` tetap hanya berlaku untuk inisialisasi awal `auto` (`effectiveHeightFor`) dan decoder fallback Slot 2, sementara pilihan resolusi manual dari `QualityDialog` di `DualWatchScreen.kt` memakai `maxVideoHeight` penuh.
3. **`DualWatchScreen.kt`**
   - Mengganti layout mini slot card + single drawer menjadi 2 `DualWatchPane` mandiri (50:50 atas–bawah pada `!wide`, kiri–kanan pada `wide`, serta mode `fullscreenSlot` penuh per-pane yang bisa keluar lewat tombol fullscreen maupun `BackHandler`).
   - Mempertahankan `DualWorkspaceBar` kompak (`Back`, `Swap`, `Focus Audio` / `Mix Audio`, dan indikator `Fokus: Screen X`) yang otomatis disembunyikan saat `fullscreenSlot != null`.
   - Memasang `PlayerControlsOverlay` asli di setiap viewport player beserta badge `SCREEN 1/2`, tombol cepat Mute/Audio di luar wrapper focus-on-down, lock screen overlay (`"Screen locked · Tap to unlock"`), error handler Slot 1 & decoder fallback Slot 2, serta auto-next saat `autoplay` aktif.
   - Memasang `VideoDetails`, aksi `"Ganti Video Screen X"`, daftar `Up Next` (`VideoCard`), `QualityDialog(forceBottomSheet = true, ...)` per-slot (`controller.trackStateFor(slotId)`), `DownloadDialog` per-slot, sinkronisasi `EngagementSource` & `AccountLibrary` saat login, serta sub-panel per-pane (`ChaptersPanel`, `DescriptionPanel`, `CommentsPanel`, `LiveChatPanel`) termasuk dukungan timestamp seek per-slot dan panel samping/bawah saat pane dalam mode fullscreen.
4. **`AppRoot.kt`**
   - Memperluas `clipVideoLink(info, targetPlayer = player)` agar mendukung posisi pemutar per-slot (`primaryPlayer` maupun `secondaryPlayer`).
   - Menyambungkan seluruh callback ke `DualWatchScreen(...)`: `autoplay`, `onAutoplayChange`, `onSetMaxVideoHeight`, `onOpenChannel`, `onOpenLink` (menutup `dualWatchOpen` saat navigasi in-app ke channel/playlist/watch), `onShareVideo`, `onCopyVideoLink`, `onClipVideo`, `onRateWatch`, `onSaveWatch`, `onSubscribeWatch`, `onNotificationPreference`, dan `onStartDownload`.
