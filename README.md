# SONG LENG

Permainan kartu Android berbahasa Indonesia untuk satu pemain melawan Ayu, Bima, Citra, dan Dian. Tanpa akun, iklan, izin internet, atau pembelian. Android 6.0 (API 23) atau lebih baru.

## Bermain

Pilih **Mulai bermain** dan isi nama. Nama keempat komputer sudah terisi dan boleh diganti. Kelima nama harus berbeda, disimpan di perangkat, dan terkunci selama permainan. Pilih **Main lagi** untuk menyesuaikannya sebelum pertandingan berikutnya.

Ketuk kartu untuk memilih atau membatalkan, lalu **Turunkan**. **Petunjuk** memilihkan langkah tanpa langsung memainkannya. **Urut** mengubah susunan antara jenis dan nilai.

Ini varian ringkas Leng, bukan aturan baku semua daerah:

- Dua dek berisi 108 kartu. Empat joker cetak (★) dan dua As sekop (A♠★) menjadi enam kartu pengganti. Lima pemain masing-masing mendapat 20 kartu; delapan kartu disisihkan. Rujukan: [Pagat](https://www.pagat.com/rummy/joker_karo.html) dan [Nisura](https://nisura.blogspot.com/2012/12/cara-bermain-kartu-leng.html).
- Khusus versi ini, setiap pemain mendapat tepat satu dari enam kartu pengganti secara acak dan 19 kartu biasa. Satu kartu pengganti dan tujuh kartu biasa tidak dimainkan. Kocok ulang sampai semua punya seri pembuka.
- Tiap pemain membuka dengan minimal tiga kartu berurutan satu lambang. As bisa rendah atau tinggi, bukan K–A–2. Satu joker dapat mengisi satu posisi kosong per seri. Tanda ★ menunjukkan posisi tetap joker.
- Berikutnya pilih satu tindakan per giliran: buka seri lagi, turunkan tiga atau empat kartu senilai berbeda lambang, atau sambungkan satu kartu biasa ke kelompok di meja. Pilih baris yang dituju bila ada beberapa kemungkinan. Tanpa ambil atau buang.
- Lewat hanya jika tidak ada langkah. Yang habis duluan menang. Setelah lima kali lewat berturut-turut, yang paling sedikit sisanya menang; jika sama, seri.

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

## Log hasil dan berbagi

Setiap permainan yang selesai tercatat sekali di **Log hasil** pada perangkat ini. Pilih entri untuk melihat waktu, pemenang atau seri, putaran, jumlah kartu tersisa, total poin dan rinciannya untuk kelima pemain. Log lama tetap bisa dibaca tanpa rincian baru.

Ketuk **Bagikan** di layar akhir atau detail log, lalu pilih aplikasi dan penerima. Teks menyertakan nama pemain, hasil, dan rincian poin kartu yang tersisa jika tersedia. Tidak ada publikasi otomatis.

Untuk meja daring yang selesai, **Rekap akhir** berisi nama, poin per ronde dan total tiap pemain selama 3–10 ronde. Dari Log, pilih **Simpan** untuk memilih lokasi berkas atau **Bagikan** untuk memilih aplikasi. Periksa pratinjau lalu pilih **PNG** atau **JPEG**. Gambar tidak memuat nomor ruang atau isi kartu.

Di layar akhir, Log, dan gambar, peringkat tampil di atas rincian ronde. Total poin tertinggi menempati posisi pertama. Total yang sama berbagi peringkat, misalnya 1, 1, 3, 4, 5.

Uji format ringkasan setelah menjalankan `./build.sh`:

```sh
cp="build/classes:${ANDROID_HOME:-$HOME/android}/platforms/android-35/android.jar"
mkdir -p build/tests
javac --release 8 -encoding UTF-8 -cp "$cp" -d build/tests tests/ResultLogTest.java
java -cp "$cp:build/tests" id.febby.songleng.ResultLogTest
```
