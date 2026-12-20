<div align="center">

# FlufPlay

**Dua video dalam satu layar. Pilih suara dari satu video atau dengarkan keduanya.**

Pemutar video YouTube untuk Android dengan Dual Mode, Shorts, dan pemutaran offline.

![Android 8.0 ke atas](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-3157A4?style=flat-square&logo=jetpackcompose&logoColor=white)
[![Android CI](https://github.com/aqky29/PrismPlayer/actions/workflows/android-ci.yml/badge.svg)](https://github.com/aqky29/PrismPlayer/actions/workflows/android-ci.yml)

[Dual Mode](#dual-mode) · [Galeri](#galeri) · [Fitur](#fitur) · [Instalasi](#instalasi) · [Pengujian](#pengujian)

</div>

## Dual Mode

Tonton siaran langsung sambil mengikuti video lain. Panel tampil berdampingan di layar lebar atau bertumpuk di layar sempit. Setiap panel punya kontrol pemutaran, volume, dan kualitas sendiri.

1. Buka **Settings → Dual player** dan aktifkan **Dual Tab Mode**.
2. Pilih **Open Dual Player**, lalu tekan **Pilih Video** pada masing-masing panel.
3. Atur **Audio policy** sesuai kebutuhan. Pilih **Focus** untuk mendengar panel aktif atau **Mix** untuk mendengar keduanya.
4. Tekan **Swap** untuk menukar posisi panel. Tekan kembali untuk mengecilkan pemutar ke bilah mini.

> [!TIP]
> Gunakan **Auto** untuk kedua video jika koneksi sering berubah. FlufPlay membagi anggaran bitrate dan menyesuaikannya dengan isi buffer. Pilih **Advanced** untuk mengunci resolusi dan FPS pada video tertentu.

Saat panel tersembunyi, FlufPlay dapat menghentikan decoding video sambil menjaga audio tetap berjalan. Gambar mungkin perlu dimuat sebentar saat panel dibuka kembali. Kemampuan memutar dua video sekaligus bergantung pada decoder perangkat dan koneksi.

## Galeri

<table>
  <tr>
    <th width="33%">Shorts</th>
    <th width="33%">Siaran langsung</th>
    <th width="33%">Playlist</th>
  </tr>
  <tr>
    <td><img src="docs/Capture-App/ChannelScreen/Flufplay-Channel-ShortsTab.png" alt="Video pendek di tab Shorts pada halaman channel FlufPlay" width="100%"></td>
    <td><img src="docs/Capture-App/ChannelScreen/Flufplay-Channel-LiveTab.png" alt="Daftar siaran di tab Live pada halaman channel FlufPlay" width="100%"></td>
    <td><img src="docs/Capture-App/ChannelScreen/Flufplay-Channel-Playlists.png" alt="Koleksi playlist pada halaman channel FlufPlay" width="100%"></td>
  </tr>
</table>

## Fitur

| Bagian | Yang bisa kamu lakukan |
| --- | --- |
| Beranda dan pencarian | Jelajahi kategori, cari video atau channel, dan buka kembali pencarian terakhir. |
| Pemutar | Atur kecepatan, autoplay, dan antrean. Gunakan layar penuh, miniplayer, atau picture-in-picture di perangkat yang mendukungnya. |
| Kualitas video | Bedakan `1080p` dan `1080p60` tanpa memilih codec satu per satu. Video vertikal 1080 × 1920 juga tampil sebagai `1080p`. |
| Audio dan subtitle | Pilih audio asli, bahasa Indonesia, atau bahasa perangkat. Aktifkan subtitle VTT, TTML, atau SRT jika tersedia. |
| Latar belakang | Aktifkan **Background play** untuk melanjutkan audio lewat sesi media saat meninggalkan aplikasi. |
| Shorts | Geser antarvideo pendek dan lanjutkan ke topik lain dari hasil pencarian publik. |
| Koleksi | Lanjutkan tontonan dari posisi terakhir, buka riwayat, dan putar unduhan dari perangkat. |

<details>
<summary><strong>Akun, rekomendasi, dan privasi</strong></summary>

Tanpa login, beranda dapat memakai riwayat lokal untuk mengurutkan konten publik. Setelah login, FlufPlay mencoba memuat beranda akun. Jika data kosong atau permintaan gagal, aplikasi dapat menampilkan cache, konten publik, atau hasil pencarian topik. Tab Shorts menggunakan sumber publik dan riwayat lokal.

FlufPlay menyimpan riwayat pencarian serta posisi tontonan di perangkat. Riwayat akun dan pelaporan posisi memakai jalur terpisah, sehingga sinkronisasi dapat berbeda. Fitur suka, simpan, dan langganan bergantung pada sesi akun serta respons YouTube.

Pemilih akun hanya menampilkan sesi yang ditambahkan di FlufPlay. Salinan sesi tersimpan dienkripsi menggunakan Android Keystore. Sesi aktif masih memakai mekanisme penyimpanan sebelumnya. Google dapat menolak login melalui WebView. Isolasi permintaan antar akun masih perlu pengujian lebih lanjut.

</details>

<details>
<summary><strong>Unduhan dan pemutaran offline</strong></summary>

Pilih kualitas video atau audio MP3. Hasil unduhan masuk ke `Download/video-yt-downloader`. Format akhir video bergantung pada sumber dan proses penggabungan. Preferensi bahasa audio pemutar belum berlaku untuk unduhan.

- Android 8–9 meminta izin penyimpanan. Android 10 ke atas menggunakan MediaStore.
- Sediakan ruang untuk file sementara dan hasil akhir. Progres transfer dapat dimulai lagi ketika pemrosesan beralih dari video ke audio.
- Layar Unduhan menampilkan hasil, ukuran file, dan thumbnail. File lama juga dapat dibuka lewat aplikasi File.
- Pemutar offline mendukung antrean lokal, kecepatan, layar penuh, dan miniplayer. Komentar serta rekomendasi memerlukan internet.

Gunakan fitur ini untuk konten yang boleh disimpan dan perhatikan ketentuan layanan. Jangan mengandalkan pemulihan transfer setelah proses aplikasi dihentikan.

</details>

## Instalasi

Siapkan **JDK 17**, **Android SDK Platform 36**, dan perangkat atau emulator **Android 8.0 (API 26)** ke atas. Buka folder proyek di Android Studio, pilih modul `:app`, lalu tekan **Run**.

Untuk memasang versi debug lewat terminal, hubungkan perangkat dengan USB debugging aktif dan jalankan perintah dari direktori utama proyek.

**Windows · PowerShell**

```powershell
.\gradlew.bat --no-daemon :app:assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

**Linux dan macOS**

```bash
./gradlew --no-daemon :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> [!NOTE]
> FlufPlay masih dalam pengembangan. Konfigurasi [build aplikasi](app/build.gradle.kts) saat ini juga memakai kunci debug untuk varian release. Siapkan kunci rilis sendiri sebelum mendistribusikan APK.

## Pengujian

Jalankan unit test dan lint dari direktori utama. Di Windows, ganti `./gradlew` dengan `.\gradlew.bat`.

```bash
./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug
```

Untuk pengujian emulator, lihat skrip [Pixel 10](tools/pixel10) dan [Pixel Tablet](tools/pixeltablet). Hasil pemeriksaan otomatis tersedia di [Android CI](https://github.com/aqky29/PrismPlayer/actions/workflows/android-ci.yml).

<details>
<summary><strong>Diagnostik lewat ADB</strong></summary>

```bash
adb shell dumpsys meminfo id.flufclip.player
adb shell dumpsys gfxinfo id.flufclip.player
adb logcat -s FlufPlayback FlufPlayback-1 FlufPlayback-2 FlufEngagement FlufPlayDownload
```

Untuk membandingkan penggunaan memori Dual Mode, gunakan dua video, resolusi, dan orientasi layar yang sama. Tunggu hingga kedua video berjalan, lalu ambil beberapa sampel. Bandingkan `TOTAL PSS`, `Graphics`, dan jumlah `Views` dengan kondisi sesudah kembali dari bilah mini.

Log dapat memuat detail permintaan dan kesalahan. Hapus informasi sensitif sebelum membagikannya.

</details>

### Batas pengujian

Ketersediaan format, komentar, balasan, dan rekomendasi bergantung pada respons YouTube. Pemutaran pada penerima Cast, navigasi TalkBack untuk penggeser waktu, dan tampilan dengan font besar masih perlu verifikasi di perangkat.

## Teknologi

FlufPlay menggunakan Kotlin dan Jetpack Compose untuk antarmuka, Media3 ExoPlayer untuk pemutaran, serta [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) untuk data video dan channel. Unduhan menggunakan [youtubedl-android](https://github.com/yausername/youtubedl-android), [yt-dlp](https://github.com/yt-dlp/yt-dlp), dan [FFmpeg](https://ffmpeg.org/).

Periksa lisensi setiap dependensi sebelum distribusi, termasuk GPL-3.0-or-later untuk NewPipe Extractor dan GPL-3.0 untuk youtubedl-android.
