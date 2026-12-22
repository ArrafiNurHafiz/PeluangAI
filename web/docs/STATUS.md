# Status — PeluangAI

Versi dokumentasi: 1.3 | 2026-12-22 | Mode: B, P0 akun privat

[Indeks dokumentasi](README.md) · [Persyaratan 0.7](../PRD.md) · [Matriks uji](test_matrix.md)

## Kondisi saat ini

Ringkasan ini menjelaskan implementasi dalam salinan proyek lengkap, bukan pernyataan bahwa aplikasi sedang berjalan atau siap dibuka ke publik. Untuk keputusan saat ini gunakan bagian ini, bukan riwayat pengembangan.

- Dasar PRD disetujui. Akses jaringan privat memerlukan autentikasi sungguhan; administrator mengelola aset bersama.
- API dan web mencakup akses aset, profil, slot, kebutuhan, minat, usulan, keputusan, konfirmasi, tugas dan insiden; pengujian integrasi memakai PostgreSQL terisolasi.
- Gerbang HTTPS, pembatasan login, pemeriksaan kesiapan dan pemulihan dijelaskan di [panduan operator](../apps/api/README.md). Sebelum digunakan pada jaringan tujuan, periksa sertifikat, firewall, backup dan akses dari perangkat peserta.
- [Asisten AI](../apps/api/README.md#asisten-ai) memakai `cbai/deepseek-v4.1-flash` lewat 9Router secara bawaan. Obrolan dan perbandingan tawaran memerlukan 9Router. Analisis biasa juga mendukung pemilihan TokenHub atau Gemini secara eksplisit. Tidak ada peralihan otomatis.
- Tawaran harga memerlukan migrasi [005](../db/005_price_offers.sql). Versi baru membutuhkan persetujuan ulang; perhitungan dari awal kembali memakai tarif profil.
- Identifikasi aset fisik yang didaftarkan ulang dan pengalihan pekerjaan setelah konfirmasi tetap memerlukan penanganan manual. P1 jasa dan sewa belum dinyatakan siap.

## Bahan kompetisi

[Bahan proposal teknis](bahan-proposal.html) mengikuti panduan Tech League 2026, halaman 16. [Draf Word](bahan-proposal.docx) memakai [sampul resmi](https://ipb.link/cover-proposal-tech-league). Lampiran memakai bukti layar uji sintetis, bukan bukti inferensi. Sebelum pengumpulan, isi identitas dan kontribusi tim, verifikasi panggilan alat oleh model, serta periksa ketersediaan kode dan aplikasi bagi juri. Target dampak belum menjadi hasil pengukuran.

## Sebelum dipakai di jaringan tujuan

- Pastikan cadangan bisa dipulihkan ke database terpisah, sesi tidak ikut, dan jumlah tugas serta kuota cocok. Uji sertifikat dan akses dari perangkat peserta, bukan hanya dari server.
- Periksa alur memakai akun berbeda, termasuk penolakan, versi kedaluwarsa, penawaran, konfirmasi ulang dan pelepasan kuota. Uji AI dengan konfigurasi tujuan secara terpisah dari `GET /api/v1/ready`.
- Tetapkan penanggung jawab retensi dan pemulihan akses. Autentikasi publik, pengenalan aset fisik ganda dan dampak terhadap waktu koordinasi masih memerlukan keputusan atau pengukuran.
- [Matriks uji](test_matrix.md) membedakan tes yang tersedia dari hasil eksekusi. Inventaris dokumentasi tidak membuktikan keberhasilan CI, koneksi model, pemulihan cadangan atau kesiapan produksi.

## Riwayat

- 1.3 — 2026-12-22: Versi Word dapat disunting langsung; catatan persiapan terpisah di HTML.

- 1.2 — 2026-12-22: Bahan penyusunan proposal, lampiran aplikasi dan ketentuan pengumpulan.

- 1.1 — 2026-12-18: [Arsitektur empat fitur utama](arsitektur/fitur-utama.html) melengkapi diagram infrastruktur privat.
- 1.0 — 2026-12-18: Dokumentasi pengguna, kontrak HTTP, kamus data, operasi, arsitektur dan keterlacakan uji untuk PRD 0.7.

- 2026-12-18: Harga khusus per alokasi, perbandingan biaya dan persetujuan ulang di Pembagian (FR-016). Instalasi lama memerlukan migrasi 005.

- 2026-12-16: Tanya asisten untuk percakapan khusus PeluangAI tanpa draf. Periksa kebutuhan tetap memakai data milik pemesan.

- 2026-12-16: Mode lomba dihentikan. Akses akun individu, PostgreSQL persisten dan inferensi lewat 9Router menggantikan sesi bersama, penawaran sintetis dan analisis lokal.

- 2026-12-15: Pengunjung dapat membandingkan kapasitas satu hingga tiga dapur dan membaca [panduan pemesan, pemilik usaha, dan kesepakatan](http://127.0.0.1:3100/#pertanyaan).

- 2026-12-15: [Hitung anggaran](http://127.0.0.1:3100/#anggaran) membawa pilihan produk dan batas belanja ke draf tanpa menerbitkan pesanan.

- 2026-12-15: Pengunjung bisa membaca [tentang PeluangAI](http://127.0.0.1:3100/#tentang), mengikuti contoh pesanan Rani dan membuka pertanyaan umum tanpa login.

- 2026-12-15: Beranda mencontohkan 300 nasi kotak dari tiga dapur. Arahkan kursor atau fokus keyboard ke “bareng” untuk membaca penjelasan di bawah judul.

- 2026-12-15: [Beranda dua peran](../apps/web/README.md#mulai-dari-beranda) mengarahkan pemesan ke draf yang bisa ditinjau dan pemilik usaha ke peluang. Akses Asisten AI tersedia dari navigasi atas dan bilah bawah ponsel.

- 2026-12-15: Pilihan wilayah Guangzhou untuk Tencent HY4 tanpa mengubah tujuan kunci instalasi lama.

- 2026-12-15: [Asisten AI](../apps/web/README.md#asisten-ai) memakai Tencent TokenHub jika dikonfigurasi. Akses langsung dari navigasi dan pintasan ponsel, selain dari kartu kebutuhan.

- 2026-12-15: Skenario uji mencakup pembagian dua dapur, peluang, draf dan pesanan pada beberapa tahap.

- 2026-12-15: Halaman masuk dan ruang kerja memakai [tata letak aplikasi](../design_system.md#layout-aksesibilitas-dan-gerak) terpisah dari beranda.

- 2026-12-15: Skenario lomba semula memakai dua akun nonadmin terpisah dari instalasi permanen.

- 2026-12-15: Tambah jalur sementara 9Router dan prioritas Gemini langsung ketika dikonfigurasi.

- 2026-12-15: Instalasi persisten terpisah dari data review, pengelolaan akun di web, sandi awal acak dan aktivasi Gemini dari `.env` tanpa restart.

- 2026-12-15: Tambah uji browser lintas akun, akses aset per pengguna, status konfirmasi dari server dan panduan pengoperasian privat.

- 2026-12-14: Menambah alur P0 dan pengujian database terisolasi; AI eksternal dan deployment masih memerlukan verifikasi.
- 2026-12-14: Mulai implementasi autentikasi dan katalog aset; catat batas implementasi.
- 2026-12-14: Menyusun draf persyaratan dari dokumen sumber.
- 2026-12-14: Mencatat persetujuan dasar dan membuat rancangan desain dan arsitektur.
