# SONG LENG

Permainan kartu Android berbahasa Indonesia untuk lima pemain online atau satu pemain melawan empat komputer. Android 6.0 (API 23) atau lebih baru. Izin internet hanya digunakan untuk mode online.

## Bermain

Pilih **Main luring** dan isi nama. Nama keempat komputer sudah terisi dan boleh diganti. Kelima nama harus berbeda, disimpan di perangkat, dan terkunci selama permainan. Pilih **Main lagi** untuk menyesuaikannya sebelum pertandingan berikutnya.

## Ruang online

APK tidak menyertakan layanan publik. Setelah server di bawah dihosting:

1. Pilih **Main online**, masukkan alamat HTTPS server tepercaya dan nama, lalu **Buat ruang**. Aplikasi mengingat alamat dan nama terakhir di perangkat.
2. **Bagikan undangan** ke empat teman. Masing-masing memasukkan alamat server yang sama, nama berbeda dan kode delapan karakter, lalu **Gabung**. Jangan bagikan kode di tempat umum.
3. Setelah lima orang terhubung termasuk pembuat, pembuat memilih **Mulai permainan**. Nama terkunci sejak masuk. Server membagikan kartu dan memeriksa giliran; pemain lain hanya melihat jumlah kartu lawan.

Tetap buka aplikasi selama bermain. Koneksi yang putus sementara dicoba lagi. Setelah dua menit tanpa kabar, kursi tamu di lobi dikosongkan. Jika pembuat lobi atau siapa pun yang sudah bermain keluar atau terputus lebih dari dua menit, ruang ditutup. Setelah permainan selesai, setiap perangkat harus menerima hasil dalam dua menit agar tercatat di log lokal.

### Menjalankan server

Gunakan satu layanan web Docker dari akar repositori, dengan HTTPS di depan port HTTP internal (`PORT`, bawaan 8080). Satu instans saja, tanpa database: ruang disimpan di memori dan hilang saat server dimulai ulang. Jangan buka port HTTP langsung ke internet. Untuk penggunaan publik, batasi permintaan di proksi dan jangan catat isi permintaan atau respons. Server menerima nama, menyimpan sesi dan kartu selama permainan; jangan gunakan nama sensitif.

Uji lokal dengan JDK 17 dan Docker tanpa membuka layanan publik:

```sh
docker build -t song-room .
docker run --rm -d --name song-room-test -p 127.0.0.1:18137:8080 song-room
javac -encoding UTF-8 -d build/server src/id/febby/songleng/Game.java src/id/febby/songleng/RoomApi.java server/RoomServer.java tests/RoomTest.java
java -cp build/server id.febby.songleng.RoomTest http://127.0.0.1:18137
docker stop song-room-test
```

Tanpa Docker, kompilasi seperti di atas dan jalankan RoomTest tanpa argumen untuk membuat server sementara di loopback. APK hanya menerima HTTPS.

### Konfigurasi Koyeb Free (opsional)

**Jangan masukkan kartu bila harus tanpa biaya.** [FAQ harga Koyeb](https://www.koyeb.com/docs/faqs/pricing) menyebut penahanan sementara US$29 dan tagihan Pro prorata saat mendaftar. Instans gratis tidak menjamin pendaftaran gratis. Hentikan jika paket berbayar dipilih atau biaya tidak jelas.

Setelah kode masuk ke `main`, gunakan pengaturan berikut pada akun yang sudah memiliki kuota Free. [Parameter Koyeb](https://www.koyeb.com/docs/build-and-deploy/deploy-to-koyeb-button) dapat mengisi [formulir konfigurasi](https://app.koyeb.com/deploy?type=git&repository=github.com%2FFebbyUtomo%2Fgame-song-leng-2027&branch=main&builder=dockerfile&dockerfile=Dockerfile&name=song-leng&service_type=web&instance_type=free&region=fra&ports=8080%3Bhttp%3B%2F). Periksa ulang sebelum menyetujui apa pun.

| Pengaturan | Nilai |
| --- | --- |
| Sumber | GitHub, FebbyUtomo/game-song-leng-2027, direktori akar |
| Builder | Dockerfile, tanpa pengganti perintah |
| Layanan | Web Service, satu instans Free, Frankfurt (fra) |
| Jaringan | HTTP 8080, rute /, pemeriksaan TCP 8080 |
| Penyimpanan | Tanpa volume atau database |

Gunakan URL publik HTTPS layanan di APK. [Instans Free tidur setelah satu jam tanpa lalu lintas](https://www.koyeb.com/docs/run-and-scale/scale-to-zero); jika permintaan pertama gagal, tunggu layanan aktif lalu coba lagi.

Server membatasi pembuatan ruang per IP (5 per 60 detik, maksimal 10 ruang bersamaan). Batas tidak berlaku untuk bergabung atau bermain, termasuk di Wi-Fi yang sama. Di Koyeb server menggunakan [IP terakhir dari proksi Koyeb](https://www.koyeb.com/docs/reference/edge-network); di tempat lain server menggunakan alamat koneksi langsung. Jika memakai proksi lain, batas berlaku bersama untuk semua pengguna proksi itu.

## Aturan

Ketuk kartu untuk memilih atau membatalkan, lalu **Turunkan**. **Petunjuk** memilihkan langkah tanpa langsung memainkannya. **Urut** mengubah susunan antara jenis dan nilai.

Ini varian ringkas Leng, bukan aturan baku semua daerah:

- Dua dek berisi 108 kartu. Empat joker cetak (★) dan dua As sekop (A♠★) menjadi enam kartu pengganti. Lima pemain masing-masing mendapat 20 kartu; delapan kartu disisihkan. Rujukan: [Pagat](https://www.pagat.com/rummy/joker_karo.html) dan [Nisura](https://nisura.blogspot.com/2012/12/cara-bermain-kartu-leng.html).
- Khusus versi ini, setiap pemain mendapat tepat satu dari enam kartu pengganti secara acak dan 19 kartu biasa. Satu kartu pengganti dan tujuh kartu biasa tidak dimainkan. Kocok ulang sampai semua punya seri pembuka.
- Tiap pemain membuka dengan minimal tiga kartu berurutan satu lambang. As bisa rendah atau tinggi, bukan K–A–2. Satu joker dapat mengisi satu posisi kosong per seri. Tanda ★ menunjukkan posisi tetap joker.
- Berikutnya pilih satu tindakan per giliran: buka seri lagi, turunkan tiga atau empat kartu senilai berbeda lambang, atau sambungkan satu kartu biasa ke kelompok di meja. Pilih baris yang dituju bila ada beberapa kemungkinan. Tanpa ambil atau buang.
- Lewat hanya jika tidak ada langkah. Yang habis duluan menang. Setelah lima kali lewat berturut-turut, yang paling sedikit sisanya menang; jika sama, seri.

## Log hasil dan berbagi

Setiap permainan yang selesai tercatat sekali di **Log hasil** pada perangkat ini. Pilih entri untuk melihat waktu, pemenang atau seri, putaran, dan sisa kartu kelima pemain. Permainan yang ditinggalkan sebelum selesai tidak dicatat.

Ketuk **Bagikan** di layar akhir atau detail log, lalu pilih aplikasi dan penerima. Teks berisi nama pemain dan hasil, bukan isi kartu. Tidak ada publikasi otomatis.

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
