# SONG LENG

Permainan kartu Android berbahasa Indonesia untuk satu pemain melawan Ayu, Bima, Citra, dan Dewi (lima pemain). Tanpa akun, iklan, izin internet, atau pembelian. Android 6.0 (API 23) atau lebih baru.

## Bermain

Pilih **Mulai bermain**. Ketuk kartu untuk memilih atau membatalkan, lalu **Turunkan**. **Petunjuk** memilihkan langkah tanpa langsung memainkannya. **Urut** mengubah susunan antara jenis dan nilai.

Ini varian ringkas Leng, bukan aturan baku semua daerah:

- Dua pak remi, termasuk empat joker. Masing-masing mendapat 20 kartu, sisanya tidak dimainkan. Kocok ulang sampai semua punya seri pembuka.
- Tiap pemain membuka dengan minimal tiga kartu berurutan satu lambang. As bisa rendah atau tinggi, bukan K–A–2. Satu joker dapat mengisi satu posisi kosong per seri. Tanda ★ menunjukkan posisi tetap joker.
- Berikutnya pilih satu tindakan per giliran: buka seri lagi, turunkan tiga atau empat kartu senilai berbeda lambang, atau sambungkan satu kartu biasa ke kelompok di meja. Pilih baris yang dituju bila ada beberapa kemungkinan. Tanpa ambil atau buang.
- Lewat hanya jika tidak ada langkah. Yang habis duluan menang. Setelah lima kali lewat berturut-turut, yang paling sedikit sisanya menang; jika sama, seri.

## Membuat APK uji

Gunakan JDK 17, zip, Android SDK Platform 36 dan Build Tools 36.0.0. Atur ANDROID_HOME jika SDK bukan di ~/android. Tidak perlu Gradle atau pustaka eksternal.

```sh
./build.sh
adb install -r build/SONG-LENG.apk
```

APK ini ditandatangani dengan kunci debug lokal untuk dicoba langsung, bukan untuk Play Store. Pemasangan pembaruan memerlukan kunci yang sama.

## Uji aturan tanpa Android

```sh
mkdir -p build/tests
javac --release 8 -encoding UTF-8 -d build/tests src/id/febby/songleng/Game.java tests/GameTest.java
java -cp build/tests id.febby.songleng.GameTest
```
