# SONG LENG

Permainan kartu Android berbahasa Indonesia untuk lima pemain online atau satu pemain melawan empat komputer. Android 6.0 (API 23) atau lebih baru. Izin internet hanya digunakan untuk mode online, izin getar untuk tanda giliran dan menang (bisa dimatikan lewat tombol suara).

## Bermain

Pilih **Main luring** dan isi nama. Nama keempat komputer sudah terisi dan boleh diganti. Kelima nama harus berbeda, disimpan di perangkat, dan terkunci selama permainan. Pilih **Main lagi** untuk menyesuaikannya sebelum pertandingan berikutnya.

## Tema, animasi, dan suara

Empat tema meja bisa dipilih di lobby maupun di meja dan tersimpan di perangkat: **Nusantara Emas** (hijau felt, emas, motif batik tipis; bawaan), **Malam Ungu**, **Kasino Merah**, dan **Samudra Biru**. Tema mengubah felt, aksen, chip kelompok, tombol, dan cincin avatar; kartu dan joker warna/hitam tetap terbaca. Kartu yang turun meluncur ke meja, tumpukan penuh ber-flip, avatar giliran berdenyut, dan menang ronde menampilkan mahkota plus confetti emas halus; animasi menghormati pengaturan kurangi gerak di web dan skala animator Android. Bunyi sintetis halus untuk turun, sambung, Pok, giliranmu, dan menang, plus getar pendek di HP saat giliran dan menang; tombol **Suara/Senyap** mematikan keduanya dan pilihannya tersimpan. Suara web baru aktif sesudah interaksi pertama pemain.

## Ruang online

Untuk meja multironde, server dan kelima pemain perlu versi 1.5 atau lebih baru. Ruang yang dibuat oleh aplikasi atau server lama tetap satu ronde; periksa jumlah ronde di lobi.

1. Pilih **Main online**. Alamat awal adalah https://song-leng.onrender.com. Isi nama, masukkan nomor ruang 8 digit atau kosongkan agar dibuat otomatis. Pilih 3–10 ronde (bawaan 5) dan jenis ruang **Umum** (bawaan; tampil di daftar ruang halaman awal, siapa pun bisa gabung) atau **Private** (hanya lewat kode/link), lalu **Buat ruang**. Halaman awal web dan dialog online Android menampilkan **Ruang umum menunggu pemain** (kode, host, pemain x/5, ronde) dengan tombol **Gabung** satu klik; ruang Private, penuh, dan yang sudah mulai tidak tampil. Aplikasi mengingat alamat dan nama terakhir di perangkat.
2. **Bagikan undangan** ke empat teman. Pada server yang sama, masing-masing cukup memasukkan nama berbeda dan nomor ruang, lalu **Gabung**. Jangan bagikan nomor di tempat umum. Untuk teman yang masih memakai APK 1.3, pilih nomor otomatis atau hindari 0 dan 1. Server lama hanya membuat kode acak; untuk kode berhuruf, centang **Gabung dengan kode server lama**.
3. Di lobby tiap pemain non-host menekan **Siap** (bisa dibatalkan); host melihat status Siap/Belum dan bisa **Kick** pemain sebelum permainan dimulai (pemain ter-kick tidak bisa masuk lagi ke ruang itu). Setelah lima orang terhubung dan semua siap, pembuat memilih **Mulai permainan**. Pemain yang heartbeat-nya berhenti 60 detik atau belum Siap dalam 3 menit dikeluarkan otomatis dari lobby; host yang hilang 60 detik digantikan pemain tertua (ruang dibubarkan bila tidak ada yang tersisa), jadi tidak ada ruang zombie di daftar umum. Nama terkunci sejak masuk. Server membagikan kartu dan memeriksa giliran; pemain lain hanya melihat jumlah kartu lawan.
4. Setelah setiap ronde, lihat peringkat, tabel Rekap per ronde (baris pemain urut peringkat total, kolom Ronde 1 sampai ronde terakhir plus Total; ronde yang belum dimainkan bertanda —), dan rincian poin. Khusus Main online (PvP), ronde berikutnya dibuka pemain dengan poin tertinggi ronde sebelumnya (minus terkecil/plus terbesar); bila seri, pemecahnya urutan kursi mulai dari penurun pertama ronde sebelumnya. Ronde pertama dibuka pembuat ruang. Layar hasil menyebut siapa yang turun pertama ronde berikutnya. Server membagikan kartu baru setelah jeda 15 detik jika setidaknya satu pemain masih tersambung. Setelah ronde terakhir, rekap per ronde dan total tiap pemain tersimpan di **Log hasil**. Pilih **Simpan gambar** atau **Bagikan rekap** untuk PNG/JPEG.

Selama pertandingan, khusus pemain yang **sedang giliran** ada batas 2 menit; timer baru muncul kalau 1 menit tidak ada pergerakan, lalu hitung mundur 1 menit terakhir untuk semua pemain dan penonton (mis. “Giliran Ayu · 0:59”); pemain lain tidak ada timer. Timer habis berarti **PASS** otomatis. Pemain yang putus lebih dari 10 detik ditandai **putus…** (avatar abu-abu) di web, Tonton, dan Android; kursinya terkunci selama ronde dan tidak bisa diambil orang lain. Balik sebelum timer habis: lanjut main ronde berjalan. Sudah kena PASS otomatis: tetap bisa masuk lagi ke kursi yang sama dengan kartu utuh, tapi **menunggu ronde berikutnya** dan tidak ikut main ronde berjalan; gilirannya di-skip otomatis tanpa menunggu 2 menit lagi. Ronde berikutnya dia main normal lagi.

Server baru mengirim status PASS selama permainan, tetapi baru mengirim sisa kartu lawan dan bonus setelah pertandingan selesai. APK 1.3 tetap dapat bermain tanpa menampilkan rincian poin. Jika memakai server lama, aturan giliran mengikuti server tersebut dan aplikasi baru menandai poin yang tidak tersedia.

Sesi kursi (kode ruang + token kursi) tersimpan di perangkat: web di localStorage, Android di SharedPreferences dengan tombol **Masuk lagi ruang …** di layar awal. Tutup tab/aplikasi lalu buka lagi untuk kembali ke kursi yang sama; token tidak pernah tampil di UI, log, atau gambar hasil. Memilih **Keluar** menghapus sesi tersimpan dan saat bermain tetap menutup ruang. Jika semua pemain terputus, ruang ditutup setelah sepuluh menit tanpa koneksi. Di lobi, setelah 60 detik tanpa kabar kursi tamu dikosongkan otomatis, dan bila pembuatnya yang terputus 60 detik, pemain tertua menjadi host baru. Setelah permainan selesai, setiap perangkat harus menerima hasil dalam dua menit agar tercatat di log lokal.

### Menjalankan server

Gunakan satu layanan web Docker dari akar repositori, dengan HTTPS di depan port HTTP internal (`PORT`, bawaan 8080). Satu instans saja, tanpa database: ruang disimpan di memori dan hilang saat server dimulai ulang. Jangan buka port HTTP langsung ke internet. Untuk penggunaan publik, batasi permintaan di proksi dan jangan catat isi permintaan atau respons. Server menerima nama, menyimpan sesi dan kartu selama permainan; jangan gunakan nama sensitif.

Uji lokal dengan JDK 17 dan Docker tanpa membuka layanan publik:

```sh
docker build -t song-room .
docker run --rm -d --name song-room-test -p 127.0.0.1:18137:8080 song-room
javac -encoding UTF-8 -d build/server src/id/febby/songleng/Game.java src/id/febby/songleng/RoomApi.java server/Spectator.java server/RoomServer.java web/WebServer.java tests/RoomTest.java
java -cp build/server id.febby.songleng.RoomTest http://127.0.0.1:18137
docker stop song-room-test
```

Tanpa Docker, kompilasi seperti di atas dan jalankan RoomTest tanpa argumen untuk membuat server sementara di loopback. APK hanya menerima HTTPS.

### Render Free untuk uji coba

1. [Buka konfigurasi Render](https://render.com/deploy?repo=https://github.com/FebbyUtomo/game-song-leng-2027/tree/devin/1798258582-online-room) dari cabang ruang online. Setelah cabang itu digabung ke `main`, gunakan [konfigurasi utama](https://render.com/deploy?repo=https://github.com/FebbyUtomo/game-song-leng-2027). Jika pemilih cabang tidak mengenali garis miring, gunakan [New Web Service](https://dashboard.render.com/web/new), pilih **Public Git Repository**, masukkan `https://github.com/FebbyUtomo/game-song-leng-2027`, lalu pilih cabang yang memuat server.
2. Periksa satu **Web Service** Docker, direktori akar, **Free ($0)**, Singapura, pemeriksaan kesehatan `/`, dan deploy otomatis nonaktif. Tanpa database atau disk. Gunakan paket akun gratis tanpa metode pembayaran. Hentikan jika diminta kartu, biaya, atau paket berbayar. [Batas gratis Render](https://render.com/docs/free): 750 jam instans per bulan dibagi dalam satu workspace; bandwidth dan waktu build juga dibatasi. Kelebihan pemakaian bisa ditagih bila ada metode pembayaran.
3. Sesudah layanan aktif, buka URL HTTPS yang diberikan Render: root `/` adalah halaman game web publik (lawan komputer, main online, Tonton), dan alamat yang sama dipakai di APK untuk ruang online. Setelah 15 menit tanpa trafik, layanan tidur dan perlu sekitar satu menit untuk aktif kembali. Ruang tidak bertahan saat layanan tidur atau dimulai ulang.

Server membatasi pembuatan ruang per IP koneksi langsung (5 per 60 detik, maksimal 10 ruang bersamaan). Setelah 5 kegagalan bergabung dalam semenit dari IP yang sama, server melayani permintaan gabung dengan jeda satu detik tanpa mengunci nama atau jaringan. Maksimal empat permintaan dapat menunggu sekaligus. Pemain di belakang proksi yang sama dapat berbagi batas ini. Giliran dan sambung ulang tidak memakai kuota gabung. Gunakan nomor acak dan bagikan secara pribadi; nomor ruang bukan autentikasi identitas.

## Aturan

Ketuk kartu untuk memilih atau membatalkan, lalu **Turunkan**. Semua kartu tangan tampil terang normal. **Petunjuk** memilihkan langkah tanpa langsung memainkannya: kartu sarannya menyala dan naik, kartu lain meredup selama mode Petunjuk; ketuk kartu sendiri atau **Batal** untuk kembali normal. **Urut** mengubah susunan antara jenis dan nilai.

Ini varian ringkas Leng, bukan aturan baku semua daerah. Rujukan: [Pagat](https://www.pagat.com/rummy/joker_karo.html) dan [Nisura](https://nisura.blogspot.com/2012/12/cara-bermain-kartu-leng.html).

### Tujuan & giliran

- 5 pemain, masing-masing 20 kartu. Tidak ada ambil atau buang kartu.
- Pemenang ronde adalah pemain berpoin tertinggi ronde itu.
- Satu giliran hanya satu tindakan: buka kelompok baru atau sambung ke meja.
- Tidak ada langkah? Pilih **Lewat**. Pemain yang sudah lewat menunggu pembagian berikutnya, meskipun ada sambungan baru.
- Bila semua sudah lewat, poin tertinggi tetap menang; poin tertinggi sama berarti seri.

### Pembagian kartu

- Dua dek berisi 108 kartu. Lima pemain masing-masing mendapat 20 kartu; delapan kartu disisihkan.
- Ronde pertama tiap meja: setiap pemain mendapat satu dari enam kartu pengganti secara acak dan 19 kartu biasa. Satu kartu pengganti dan tujuh kartu biasa tidak dimainkan. Kocok ulang sampai semua punya seri pembuka.
- Mulai ronde kedua, kocok bebas seluruh 108 kartu tanpa syarat pembuka. Tiap pemain mendapat 20 kartu dengan nol, satu, atau lebih joker.
- Satu ronde meja berbeda dari satu putaran giliran. Permainan luring baru selalu dimulai dari ronde pertama.
- Untuk kocokan bebas independen dan seragam, peluang mengulang satu susunan lengkap tidak lebih besar dari peluang mengulang tangan pemain pertama. Dari C(108,20) pilihan kartu fisik, paling banyak 4²⁰ pilihan menghasilkan wajah kartu yang sama (maksimal empat salinan per wajah). Batas 4²⁰ / C(108,20) lebih kecil dari 1/100.000. Kartu individual bisa berulang.

### Buka kelompok baru

- **Seri:** 3–5 kartu berurutan satu lambang, mis. 5♥ 6♥ 7♥. Maksimal 5 kartu sekali turun.
- As bisa rendah atau tinggi (A-2-3 atau Q-K-A), bukan K–A–2 dan tidak di tengah. Khusus sekop serinya cuma 2–K, karena As Sekop sudah jadi joker; joker tidak bisa mewakili As Sekop di seri, jadi Q♠-K♠-★ bukan seri dan tidak ada sambungan di atas K♠ atau di bawah 2♠.
- **Pok:** 3–5 kartu sama angka sekali turun, lambang boleh dobel (mis. 2♠ 2♠ 2♥ sah). Maksimal 5 sekali turun.
- Joker di Pok bebas berapa saja ★/☆/A♠★, total kelompok tetap 3–5 kartu sekali turun: 2+2+3 joker sah, 1 kartu + 4 joker sah, Pok semua joker (3–5) juga sah. Pok semua joker tidak punya angka, jadi hanya bisa diisi joker.
- Boleh membuka Pok baru angka sama terpisah walau Pok angka itu sudah ada di meja, jadi bisa ada dua Pok angka sama berdampingan.
- Joker di seri baru juga bebas berapa saja ★/☆/A♠★ selama urutan sah, total tetap 3–5 kartu sekali turun: 5-★-★-8 sah (joker = 6, 7), 5-★-★-★-9 sah (joker = 6, 7, 8). Seri butuh minimal 2 kartu biasa berjangkar angka dan lambang; satu kartu + joker-joker (mis. 5-★-★) bukan seri, jatuhnya Pok 5. Joker semua bukan seri, melainkan Pok ★. Tanda ★ menunjukkan posisi tetap joker.

### Joker

- Ada 6 kartu pengganti: 2 JOKER WARNA ★ dan 2 JOKER HITAM ☆ bergambar Jester Klasik seperti kartu joker asli, plus 2 As sekop A♠★ yang tetap tampil As sekop berbintang.
- Kedua varian joker cetak sama-sama wild dan aturan mainnya sama.
- As hati, keriting, dan wajik adalah As biasa. Hanya As sekop yang menjadi joker.
- Nilai joker tidak bergeser: 5-6-★ berarti joker = 7, sambungan berikutnya 8.
- **Matikan kartu:** joker di ujung seri menempati nilai berikutnya dan mematikan kartu itu, pilihan pemain mau pasang di atas atau di bawah.
- Di atas: 5♠–6♠–7♠–★(8♠) membuat 8♠ mati dan tidak bisa masuk lagi, sambungan berikutnya cuma 9♠.
- Di bawah: ★(4♠)–5♠–6♠–7♠ membuat 4♠ mati, sambungan bawah berikutnya cuma 3♠.

### Sambung

- Ketuk kelompok di meja untuk menyambung.
- **Seri:** maksimal 2 kartu satu lambang tanpa celah, di satu ujung saja: atas atau bawah.
- Dua kartu harus urutan di ujung yang sama, mis. 8♥+9♥ di atas 5♥–6♥–7♥. Tidak bisa 4♥ dan 8♥ sekaligus.
- Sambung tidak dibatasi 5 kartu; seri boleh terus memanjang sampai penuh. Batas 5 hanya untuk open seri baru.
- **Pok:** isi dengan 1–2 kartu angka sama per satu kali turun (joker ikut mewakili angka itu, boleh dua joker sekaligus), termasuk kartu identik dari dek kedua. Contoh: 7♥+7♥ bisa diisi ke Pok 7 yang sudah turun. Tidak ada batas total Pok selain kartu yang tersedia.
- Kartu tunggal yang bisa masuk Pok sekaligus menyambung seri otomatis masuk Pok, tidak ditawari pilihan.
- Kartu itu baru bisa menyambung seri bila ditemani kartu urutan pendampingnya, mis. 4♠+5♠ di bawah seri yang mulai 6♠ atau 5♠+6♠ di atas seri yang berakhir 4♠.
- Tanpa Pok senilai di meja, sambung seri satu kartu tetap boleh.
- Joker tunggal tidak auto masuk Pok: semua pilihan seri yang sah, termasuk matikan kartu, dan pilihan Pok ditampilkan. Pemain yang memilih.
- Aturan sambung baru berlaku luring dan di ruang multironde yang dibuat dengan aplikasi serta server baru. Meja versi lama tetap memakai aturan satu kartu tanpa duplikat agar semua pemain di satu meja memakai urutan langkah yang sama.

### Seri penuh

- Seri penuh = 2–As atau As–K, total 13 kartu. Khusus sekop penuhnya 2–K, total 12 kartu, karena As Sekop adalah joker.
- Seri penuh terkunci, tidak bisa disambung lagi di ujung mana pun. As lain tidak bisa masuk di ujung satunya.
- Tampil ter-flip tutup menjadi satu tumpukan kartu berbadge jumlah dan rentangnya, mis. ×13 · 2♦–A♦ atau ×12 · 2♠–K♠, di web, Tonton, dan Android.
- Ketuk tumpukan untuk mengintip isinya, ketuk lagi untuk melipat.
- Seri yang belum penuh tetap tampil terbuka semua kartunya.

### Poin & menang

- Kartu tersisa mengurangi poin: joker cetak dan As Sekop −50, As biasa −15, K/Q/J −10, kartu 2–10 sesuai angka.
- Contoh: ★ + K♠ + 7♠ = −50 − 10 − 7 = −67 poin.
- Mati di awal (tidak pernah turun kartu sepanjang ronde, selalu Lewat): sisa kartu dikenakan maksimal **−100**. Pernah turun walau sekali — termasuk sambung/isi Pok — sisa kartu dihitung apa adanya. Rincian poin menampilkan batasnya, mis. “Sisa kartu −137, mati di awal dibatasi −100”, dan rekap per ronde memakai angka sesudah batas.
- Habis dengan sambungan: **LENG +50**.
- Habis dengan seri atau kelompok minimal tiga kartu senilai: **SONG +100**.
- Semua 20 kartu habis sekaligus pada giliran pertama: **SONG awal +150**, menggantikan bonus biasa.
- Pemenang ronde ditentukan poin tertinggi ronde itu, sesudah bonus LENG/SONG dan batas mati di awal −100; bukan sisa kartu paling sedikit.
- **Petunjuk** memilih seluruh kartu jika bisa dikelompokkan secara sah dengan minimal satu seri pembuka, lalu ketuk **Turunkan**.

### Main online

- Ruang Umum tampil di daftar halaman awal; ruang Private hanya lewat kode/link. Lobby: tekan Siap, host bisa Kick sebelum mulai, auto-kick tidak aktif 60 detik / belum Siap 3 menit, host hilang digantikan pemain tertua.
- Reconnect: batas 2 menit hanya untuk pemain yang sedang giliran, timer muncul sesudah 1 menit tanpa pergerakan; putus >10 detik ditandai putus… dan kursi terkunci selama ronde. Balik sebelum timer habis lanjut main; sesudah PASS otomatis tetap bisa masuk lagi tapi menunggu ronde berikutnya. Sesi kursi tersimpan di perangkat (web localStorage, Android SharedPreferences), Keluar menghapusnya.
- Khusus Main online, ronde berikutnya dibuka pemain berpoin tertinggi ronde sebelumnya (minus terkecil/plus terbesar; seri dipecah urutan kursi mulai dari penurun pertama ronde sebelumnya).
- Layar hasil menyebut nama penurun pertama ronde berikutnya.
- Rekap per ronde tampil sebagai tabel pemain × ronde plus Total.
- Di ruang online, ngobrol dengan pemain lain lewat panel Ngobrol.
- Hasil ronde bisa disimpan jadi gambar dan dibagikan, lengkap dengan detail room, waktu main, dan durasi.

### Tema & suara

- Empat tema meja bisa dipilih di lobby maupun di meja dan tersimpan di perangkat.
- Tombol Suara/Senyap mengatur bunyi dan getar, pilihannya tersimpan.
- Semua kartu tangan terang; hanya mode Petunjuk yang menyorot kartu saran dan meredupkan kartu lain.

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

Saat melawan komputer, **Peringkat akhir** muncul sebelum rekap kartu di layar hasil, Log, dan teks yang dibagikan. Urutan berdasarkan poin, bukan jumlah kartu. Jika semua lewat, pemenang tetap ditentukan dari poin tertinggi ronde itu.

Setiap permainan yang selesai tercatat sekali di **Log hasil** pada perangkat ini. Pilih entri untuk melihat waktu, pemenang atau seri, putaran, jumlah kartu tersisa, total poin dan rinciannya untuk kelima pemain. Log lama tetap bisa dibaca tanpa rincian baru.

Di setiap layar hasil (web PvP, Lawan komputer, dan Android) ada tombol **Simpan gambar** dan **Bagikan**. Gambar PNG-nya berisi peringkat, tabel Rekap per ronde, rincian poin ronde terakhir, detail room (mode, kode ruang PvP, host, pemain), waktu mulai–selesai, dan durasi permainan. Web mengunduh PNG; Bagikan memakai share sheet berkas bila peramban mendukung, selain itu PNG diunduh dan ringkasan teks tersalin. Android membuka pratinjau lalu **Simpan PNG/JPEG** lewat pemilih berkas sistem atau **Bagikan PNG/JPEG** ke aplikasi lain. Gambar hasil PvP memuat kode ruang, jadi bagikan hanya ke orang yang boleh tahu kodenya; token kursi tidak pernah ikut. Tidak ada publikasi otomatis.

Untuk meja daring yang selesai, **Rekap akhir** berisi nama, poin per ronde dan total tiap pemain selama 3–10 ronde. Dari Log, pilih **Simpan** untuk memilih lokasi berkas atau **Bagikan** untuk memilih aplikasi. Periksa pratinjau lalu pilih **PNG** atau **JPEG**. Gambar rekap lama dari Log tidak memuat nomor ruang atau isi kartu; gambar hasil dari layar hasil memuat kode ruang sesuai detail di atas, tanpa isi kartu tangan.

Di layar akhir, Log, dan gambar, peringkat tampil di atas rincian ronde. Total poin tertinggi menempati posisi pertama. Total yang sama berbagi peringkat, misalnya 1, 1, 3, 4, 5.

Uji format ringkasan setelah menjalankan `./build.sh`:

```sh
cp="build/classes:${ANDROID_HOME:-$HOME/android}/platforms/android-35/android.jar"
mkdir -p build/tests
javac --release 8 -encoding UTF-8 -cp "$cp" -d build/tests tests/ResultLogTest.java
java -cp "$cp:build/tests" id.febby.songleng.ResultLogTest
```

### Web publik dan pratinjau lokal (JDK 17)

Dari akar repositori:

```sh
javac -encoding UTF-8 -d build/web src/id/febby/songleng/Game.java src/id/febby/songleng/RoomApi.java server/Spectator.java server/RoomServer.java web/WebServer.java
java -cp build/web id.febby.songleng.WebServer
```

Di Render, versi web ini terdeploy publik satu proses dengan RoomServer di https://song-leng.onrender.com/. Untuk pratinjau lokal terpisah, buka http://127.0.0.1:8170. Mode komputer dijalankan oleh proses Java lokal. Nama terkunci selama bermain. Pilih kartu, lalu **Turunkan**; untuk menyambung pilih juga kelompok tujuan. **Petunjuk** hanya memilih kartu, bukan memainkan langkah.

Untuk pengujian lokal, jalankan RoomServer pada port 8080 dan gunakan `java -Droom.server=http://127.0.0.1:8080 -Dweb.port=8170 -cp build/web id.febby.songleng.WebServer`. Alamat server tampil di formulir; jangan menyertakan kredensial. Di mode online, Enter dengan nomor terisi berarti **Gabung**, sedangkan tombol **Buat ruang** tetap dapat membuat nomor khusus.

Untuk bermain bersama Android v1.10-uji3, pilih **Main online**. Web memakai protokol APK melalui server web ke https://song-leng.onrender.com. Pastikan APK memakai alamat yang sama dan versi server mendukung aturan yang diinginkan. Gunakan nomor ruang 8 digit dan lima nama berbeda. Pembuat ruang memulai saat semua terhubung. Jika layanan tidur, tunggu sekitar satu menit dan coba lagi.

Pemain web di ruang online bisa **ngobrol (chat)** dengan pemain lain di ruang yang sama dari panel Ngobrol di bawah meja (maksimal 200 karakter, jeda anti-spam 1 detik). Chat hanya untuk pemain berkursi; penonton tidak bisa membaca atau ikut chat, dan chat tidak bocor ke ruang lain. Pemain Android belum menampilkan chat.

**Tonton** → masukkan nomor ruang 8 digit → **Tonton pertandingan**. Siapa pun yang mengetahui nomor dan dapat mengakses server baru bisa melihat nama, jumlah kartu, kelompok di meja, giliran serta skor, bukan isi tangan. Bagikan nomor hanya kepada orang yang diizinkan. Penonton tidak mengambil kursi dan tidak bisa bermain atau menutup ruang. Tombol **Kembali** hanya menghentikan tampilan.

Untuk meja lima APK v1.10-uji3 tanpa pemain web, gunakan RoomServer baru di atas pada alamat yang sama untuk semua klien. Server lama belum menyediakan akses penonton; web hanya dapat menampilkan data publik dari pemain yang aktif di proses web yang sama (maksimal 30 detik sejak pembaruan terakhir).

Sesi kursi PvP disimpan di localStorage perangkat ini, jadi tutup tab lalu buka lagi langsung kembali ke meja yang sama selama ruang masih hidup; Keluar atau ruang berakhir menghapusnya. Log 20 hasil terakhir disimpan di peramban jika penyimpanan diizinkan; pilih **Simpan gambar**/**Bagikan** di layar hasil untuk gambar rekap. Jangan pakai nama sensitif di perangkat bersama.

Uji tanpa menghubungi Render, setelah kompilasi di atas:

```sh
javac -encoding UTF-8 -cp build/web -d build/web server/Spectator.java server/RoomServer.java tests/WebTest.java
java -cp build/web id.febby.songleng.WebTest
```
