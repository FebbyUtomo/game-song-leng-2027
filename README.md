# SONG LENG

Permainan kartu Android berbahasa Indonesia untuk satu pemain melawan Ayu, Bima, Citra, dan Dian. Tanpa akun, iklan, izin internet, atau pembelian. Android 6.0 (API 23) atau lebih baru.

## Bermain

Pilih **Mulai bermain** dan isi nama. Nama keempat komputer sudah terisi dan boleh diganti. Kelima nama harus berbeda, disimpan di perangkat, dan terkunci selama permainan. Pilih **Main lagi** untuk menyesuaikannya sebelum pertandingan berikutnya.

Ketuk kartu untuk memilih atau membatalkan, lalu **Turunkan**. **Petunjuk** memilihkan langkah tanpa langsung memainkannya. **Urut** mengubah susunan antara jenis dan nilai.

Ini varian ringkas Leng, bukan aturan baku semua daerah:

- Dua dek berisi 108 kartu. Empat joker cetak (★) dan dua As sekop (A♠★) menjadi enam kartu pengganti. Lima pemain masing-masing mendapat 20 kartu; delapan kartu disisihkan. Rujukan: [Pagat](https://www.pagat.com/rummy/joker_karo.html) dan [Nisura](https://nisura.blogspot.com/2012/12/cara-bermain-kartu-leng.html).
- Ronde pertama tiap meja: setiap pemain mendapat satu dari enam kartu pengganti secara acak dan 19 kartu biasa. Satu kartu pengganti dan tujuh kartu biasa tidak dimainkan. Kocok ulang sampai semua punya seri pembuka.
- Mulai ronde kedua, kocok bebas seluruh 108 kartu tanpa syarat pembuka. Tiap pemain mendapat 20 kartu dengan nol, satu, atau lebih joker. Delapan kartu disisihkan. Satu ronde meja berbeda dari satu putaran giliran. Permainan luring baru selalu dimulai dari ronde pertama.
- Untuk kocokan bebas independen dan seragam, peluang mengulang satu susunan lengkap tidak lebih besar dari peluang mengulang tangan pemain pertama. Dari C(108,20) pilihan kartu fisik, paling banyak 4²⁰ pilihan menghasilkan wajah kartu yang sama (maksimal empat salinan per wajah). Batas 4²⁰ / C(108,20) lebih kecil dari 1/100.000. Kartu individual bisa berulang.
- Tiap pemain membuka dengan minimal tiga kartu berurutan satu lambang. As bisa rendah atau tinggi, bukan K–A–2. Satu joker dapat mengisi satu posisi kosong per seri. Tanda ★ menunjukkan posisi tetap joker.
- Berikutnya pilih satu tindakan per giliran: buka seri lagi, turunkan tiga atau empat kartu senilai berbeda lambang, atau sambungkan satu kartu biasa ke kelompok di meja. Pilih baris yang dituju bila ada beberapa kemungkinan. Tanpa ambil atau buang.
- Lewat hanya jika tidak ada langkah. Pemain yang sudah lewat menunggu pembagian kartu berikutnya, meskipun ada sambungan baru. Yang habis duluan menang. Bila semua sudah lewat, yang paling sedikit sisanya menang; jika sama, seri.
- LENG +50 jika kartu terakhir habis lewat Sambung. SONG +100 jika kartu habis dengan seri atau kelompok minimal tiga kartu senilai. SONG awal +150 menggantikan bonus biasa bila semua 20 kartu habis sekaligus pada giliran pertama pemain tersebut. **Petunjuk** memilih seluruh kartu jika bisa dikelompokkan secara sah dengan minimal satu seri pembuka, lalu ketuk **Turunkan**.
- Semua kartu tersisa mengurangi poin: joker cetak dan As sekop −50, As lainnya serta K, Q, J −10, dan kartu 2–10 sesuai angka. Contoh: ★ + K♠ + 7♠ = −50 − 10 − 7 = −67 poin.

## Membuat APK uji

Gunakan JDK 17, zip, Android SDK Platform 35 dan Build Tools 35.0.0. Atur ANDROID_HOME jika SDK bukan di ~/android. Tidak perlu Gradle atau pustaka eksternal.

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
