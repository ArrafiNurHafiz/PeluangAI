# Arsitektur PeluangAI

Versi: 0.12 | 2026-12-18 | Status: implementasi P0 privat

[Indeks](../README.md) · [Peta modul](arsitektur.json) · [Diagram interaktif](arsitektur.html) · [PRD 0.7](../../PRD.md) · [Kontrak HTTP](../api.md) · [Kamus data](../data.md)

**Untuk presentasi:** buka [arsitektur empat fitur utama](fitur-utama.html). Pilih komponen lalu **Explain** untuk membaca rinciannya. Nomor 01–04 menandai fungsi di dalam FastAPI, bukan empat layanan terpisah. Diagram ini memperlihatkan jalur AI bawaan; gunakan [diagram infrastruktur](arsitektur.html) untuk melihat gerbang dan penyedia opsional.

## Peta implementasi

Ada tiga modul aplikasi. Nginx dan peluncur mengatur cara menjalankannya. Komponen “Aturan domain” dan “Asisten” pada diagram berada **di proses API**, bukan layanan yang harus dinyalakan terpisah. Router model, bila digunakan, berjalan di luar proses itu.

| Titik masuk | Tanggung jawab | Saat menelusuri masalah |
|---|---|---|
| [Web](../../apps/web/README.md) dan [konfigurasi Next.js](../../apps/web/next.config.js) | Navigasi dan formulir, komunikasi dengan `/api/v1`, tampilan WIB. | Bedakan isian lokal yang belum disimpan dari respons API. Di pengembangan, Next.js meneruskan rute API; di build tanpa `BACKEND_ORIGIN`, gerbang menangani rute tersebut. |
| [Peluncur](../../peluang), [proses privat](../../apps/api/private.sh), [Nginx](../../apps/api/private.conf.template) | Memisahkan pengaturan server, gateway, web dan database. | Periksa alamat gerbang, port hulu, batas login dan sertifikat sebelum memeriksa handler. |
| [server.py](../../apps/api/server.py) dan [main.py](../../apps/api/main.py) | `server:app` memasang seluruh router ke aplikasi yang mendefinisikan kesiapan, sesi, akun dan aset. | Memulai `main:app` saja tidak memasang router lain. Validasi sesi dan asal permintaan terjadi di server. |
| [profiles.py](../../apps/api/profiles.py) | Hak akses aset, profil per pengguna, waktu dan kapasitas per aset. | Periksa akses aktif, bukan hanya keberadaan profil. |
| [requests_api.py](../../apps/api/requests_api.py) | Draf, publikasi, pencocokan peluang dan minat. | Periksa `MATCH` untuk visibilitas di sisi penyedia. |
| [planning.py](../../apps/api/planning.py) | Seleksi kandidat, alokasi, versi, persetujuan, konfirmasi dan pelaksanaan. | Periksa `ELIGIBLE_OFFERS`, `PROPOSAL_STATUS` dan `_confirmation_problem` untuk membedakan kandidat yang gugur dari konfirmasi yang belum siap. |
| [agent_api.py](../../apps/api/agent_api.py) | Obrolan tanpa transaksi, klarifikasi kebutuhan, perbandingan harga. | Bedakan `refused`, `unavailable` dan konflik versi. |
| [Migrasi](../../db/), [installer](../../apps/api/install_db.py) dan [pembuatan akun manual](../../apps/api/provision_user.py) | Skema aplikasi, riwayat migrasi instalasi terkelola dan bootstrap akun. | Periksa versi skema dan role yang dipakai, bukan hanya apakah PostgreSQL menyala. |

## Batas dan alur

Browser menggunakan web Next.js dan API FastAPI. PostgreSQL menyimpan sesi, aset, slot, kebutuhan, usulan, pesanan dan tugas. Konfirmasi dan reservasi dijalankan server dalam transaksi. Asisten menggunakan hasil pencarian dari server.

Akses jaringan privat memerlukan autentikasi sungguhan dan sesi terpisah. [Gerbang Nginx](../../apps/api/README.md) melayani HTTPS pada IP privat, membatasi login dan memisahkan rute web/API pada origin yang sama. Kedua layanan hulu hanya mendengarkan pada loopback. `/api/v1/ready` memeriksa konfigurasi, tabel dan admin, bukan koneksi model. Akses publik belum disetujui.

Mode lokal `./peluang start` menggunakan gerbang yang sama tanpa TLS, khusus `127.0.0.1:3100`. Mode privat tetap wajib HTTPS. Instalasi terkelola memakai volume permanen, migrasi dengan checksum dan role PostgreSQL terpisah dari pemilik skema. Administrator membuat anggota dari `/admin/users`; perubahan sandi di `/auth/password` mencabut semua sesi pemilik. Konfigurasi AI dibaca server per putaran, tidak disertakan dalam build web.

## Integritas

### Dari peluang ke versi yang dapat disetujui

1. **Kecocokan.** Permintaan harus terbit, tenggat belum lewat dan pemiliknya bukan penyedia yang sedang mencari. Akses aset masih berlaku, tarif ada, dan slot mencakup seluruh pekerjaan dengan kuota tersisa. Kategori, wilayah, spesifikasi dan satuan dibandingkan setelah `lower()`, bukan memakai pencarian semantik. Beberapa slot pendek tidak digabung untuk menutupi rentang waktu. Interval mengikuti `[mulai, selesai)`.
2. **Minat.** Daftar peluang dapat memuat beberapa profil untuk aset yang sama. Minat mengikat pengguna, permintaan dan slot, bukan satu profil. Dari penawaran yang cocok dan berminat, `candidates` memilih satu per slot berdasarkan tarif, ID penyedia, lalu ID profil. Kapasitas bersama tidak digandakan karena dua akun ikut menawarkan slot yang sama.
3. **Alokasi.** `allocate_offers` menerima hasil tersebut menurut tarif lalu ID slot. Jika boleh dibagi, ambil sebanyak yang diperlukan dari tiap slot sebelum beralih ke slot berikutnya. Jika tidak, pilih slot termurah yang cukup. Bila tidak ada yang cukup, tampilkan bagian dari satu slot berkapasitas terbesar beserta kekurangannya. Tanpa kandidat, seluruh jumlah masih kurang.
4. **Versi.** Perhitungan menyimpan salinan syarat, alokasi, total dan kekurangan. Masa berlaku berakhir pada waktu yang lebih awal antara 30 menit sejak pembuatan dan tenggat. Minat baru yang lebih murah tidak mengganti alokasi yang sudah ditinjau. Menghitung versi baru memakai tarif profil lagi. Tawaran khusus sebaliknya mempertahankan alokasi dan hanya mengubah harga bagian terkait. Keduanya membutuhkan keputusan baru.
5. **Konfirmasi.** `can_confirm` adalah hasil evaluasi saat dibaca, bukan jaminan reservasi. Server mengunci permintaan, aset terkait, slot teralokasi dan usulan, memeriksa kembali syarat, keputusan, jumlah, biaya dan waktu, serta mengurutkan penggunaan kunci pengulangan per pemesan. Transaksi menulis pesanan, kuota, reservasi, tugas dan status terkait sekaligus. Kegagalan membatalkan penulisan. Lihat [jaminan dan batas di database](../data.md).

[allocation.py](../../apps/api/allocation.py) adalah kalkulator **terpisah**, bukan fungsi yang dipanggil oleh transaksi. Kalkulator mendukung ongkir tetap untuk maksimum 16 kandidat pada jalur ongkir, dan melewati kandidat yang tidak cukup jika pembagian dilarang. Jangan menyimpulkan perilaku antarmuka dari tes kalkulator saja. P0 menggunakan tarif termasuk ongkir dan logika `planning.py`.

### Visibilitas dan penanganan kegagalan

- Keanggotaan dan hak admin berasal dari sesi. Admin dapat mengelola akun dan akses aset, tetapi hak itu bukan izin untuk memutuskan usulan peserta lain. Akun yang sama boleh berganti peran pada permintaan berbeda.
- Peluang yang cocok memuat spesifikasi dan batas anggaran. Pada tampilan usulan, pemesan melihat seluruh alokasi dan keputusan; penyedia hanya mendapat alokasi serta keputusan sendiri, tanpa total atau anggaran usulan. Pada pesanan, tugas disaring berdasarkan peserta sebelum digabungkan.
- Perubahan profil atau slot yang dipakai dan pencabutan akses dapat menggugurkan versi melalui pemicu SQL. Penolakan, penarikan minat dan perubahan syarat juga dapat menutup versi. Melepas kuota di kemudian hari tidak menghidupkan persetujuan lama.
- Setelah konfirmasi, perbaikan hasil adalah transisi tugas, bukan penghitungan ulang usulan. Insiden terbuka mengunci transisi tugas terkait. Penyelesaian butuh kedua persetujuan dan tindakan pemesan. Pesanan hanya selesai ketika semua tugas diterima **dan** tidak ada kuota dilepas. [Contoh penanganan oleh pengguna](../penggunaan.md#bila-ada-gangguan-setelah-konfirmasi).

## Kontrak alat agen

Secara bawaan API menghubungi `cbai/deepseek-v4.1-flash` via `http://127.0.0.1:20128/v1/chat/completions`. Loopback adalah alamat router, bukan jaminan bahwa inferensi berlangsung di perangkat. [Konfigurasi operator](../../apps/api/README.md#asisten-ai) menentukan penyedia. Model tidak memiliki tindakan penerbitan, keputusan, konfirmasi, reservasi, atau penyelesaian insiden.

| Jalur | Data yang diteruskan ke model | Batas hasil |
|---|---|---|
| `POST /api/v1/agent/chat` | Teks pertanyaan dan maksimal empat pasang tanya jawab sebelumnya. Pemeriksaan kedua juga menerima calon jawaban. | Hanya 9Router. Tanpa pembacaan data transaksi. Penyaringan lokal mendahului model; jawaban yang lolos pemeriksaan topik dan isi baru ditambahkan ke konteks. |
| `POST /api/v1/agent/turn` biasa | Nama kolom kosong dan jumlah kandidat yang cocok. Tidak mengirim spesifikasi bebas atau identitas kandidat. | Pemesan saja. Server mencari kandidat yang berminat untuk permintaan terbit, mengurutkan pertanyaan valid sesuai prioritas model, melengkapi yang terlewat, dan menyusun penjelasan dengan angka dari server. |
| `POST /api/v1/agent/turn` dengan tawaran aktif | Total semula, total baru, anggaran, kekurangan dan `can_confirm`, tanpa catatan penawaran. | Hanya 9Router. Model memilih fokus: harga, anggaran, kapasitas atau persetujuan. Server memakai versi tersimpan dan memeriksa lagi statusnya setelah inferensi. Versi yang diminta tidak aktif menghasilkan 409. |

**Konteks percakapan.** Server menandatangani riwayat dengan HMAC yang mengikatnya ke sesi dan kunci acak proses. Tanda tangan melindungi integritas, bukan kerahasiaan. Jangan mencatat nilai `context` atau mengirim data pribadi. Riwayat tidak ditulis ke PostgreSQL oleh aplikasi. Restart API, pergantian sesi atau proses lain dengan kunci berbeda dapat menghasilkan 409; mulai percakapan baru. Respons `refused` dan `unavailable` tidak menghasilkan konteks pengganti.

**Batas pemanggilan.** Pada analisis biasa melalui 9Router atau TokenHub, pencarian dilakukan lokal sebelum panggilan model. Gemini melalui ADK memakai alat `search_candidates` dan maksimum dua panggilan model per eksekusi agen. Anggaran pencarian per putaran adalah delapan panggilan termasuk maksimum dua alternatif. Alternatif hanya mengubah urutan ke kapasitas terbesar, bukan melonggarkan syarat. Log alat memakai ID operasi, nama alat, durasi dan kode hasil.

**Gangguan.** Batas waktu asinkron 45 detik. Pada analisis, satu percobaan ulang untuk gangguan sementara berbagi batas waktu dan anggaran alat; kueri sinkron untuk kebutuhan terbit diberi batas per pernyataan 2 detik saat analisis. Obrolan tidak memakai mekanisme pengulangan analisis. Kunci kosong, penyedia yang tidak mendukung mode, atau keluaran model yang tidak valid dapat menghasilkan `unavailable`. Tidak ada pengalihan otomatis, kandidat simulasi, atau keputusan AI pengganti pengguna.

## API

Lihat [referensi operasi `/api/v1`](../api.md) untuk hak akses, struktur pesan, kode hasil dan contoh. Saat menjalankan API pengembangan dengan `server:app`, skema FastAPI tersedia langsung di `http://127.0.0.1:8000/openapi.json`. Gerbang instalasi hanya mengarahkan `/api/v1/` ke API. Jangan mengandalkan `/docs` atau `/openapi.json` pada alamat gerbang untuk membaca skema.

## Keputusan dan pekerjaan terbuka

- Next.js, FastAPI dan PostgreSQL digunakan pada implementasi. Integrasi Gemini/ADK belum diuji terhadap layanan eksternal.
- Administrator mengelola akses aset bersama; identifikasi aset fisik duplikat tetap memerlukan pemeriksaan manusia. Ongkir termasuk tarif P0.
- P1 jasa dan sewa mengikuti PRD; penyelesaian gangguan pascakonfirmasi manual.
- CI menjalankan pemeriksaan web dan API, termasuk integrasi memakai database PostgreSQL khusus.

## Riwayat

- 0.12 (dokumentasi 1.1) — 2026-12-18: Tampilan logis empat fitur utama untuk presentasi.
- 0.12 (dokumentasi 1.0) — 2026-12-18: Peta kode, pemilihan slot, batas akses, konteks dan kegagalan asisten. Struktur modul tetap.

- 0.12 — 2026-12-18: Harga khusus dan perbandingan versi aktif (FR-016).
- 0.11 — 2026-12-16: Percakapan terbatas topik dan sesi melalui 9Router (FR-015).
- 0.10 — 2026-12-16: Sesi individu saja dan DeepSeek melalui 9Router untuk klarifikasi (FR-010, FR-013, FR-014).

- 0.9 — 2026-12-16: Mode lomba dan analisis lokal (FR-013, FR-014).

- 0.8.1 — 2026-12-15: Pilihan wilayah Tencent untuk HY4 dan Step 5 (FR-010).

- 0.8 — 2026-12-15: Halaman Asisten AI dan integrasi Tencent TokenHub (FR-010).

- 0.7 — 2026-12-15: Dokumentasikan batas sesi demo terisolasi (NFR-001, NFR-007).

- 0.6 — 2026-12-15: Jalur 9Router lokal sebagai alternatif Gemini langsung.

- 0.5 — 2026-12-15: Instalasi lokal dan privat dengan data persisten serta pengelolaan akun.

- 0.4 — 2026-12-15: Gerbang privat, pemeriksaan kesiapan dan pengujian browser lintas sesi.

- 0.3 — 2026-12-14: Catat implementasi alur P0 dan batas verifikasi eksternal.
- 0.2 — 2026-12-14: Catat fondasi autentikasi dan katalog aset serta keputusan jaringan privat.
- 0.1 — 2026-12-14: Rancangan awal berdasarkan PRD 0.2.
