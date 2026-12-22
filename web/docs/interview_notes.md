# Ringkasan kebutuhan — PeluangAI

Tanggal: 2026-12-14 | Status: Dasar disetujui; rincian terbuka

Sumber: `PeluangAI-Dokumentasi -1-.md`, spesifikasi produk dan teknis 1.0. Ringkasan ini bukan hasil wawancara pengguna.

## Tujuan dan pengguna

Hipotesis: usaha mikro kehilangan peluang ketika permintaan melebihi kapasitasnya. Produk membantu pemesan dan penyedia membentuk kolaborasi yang dapat diperiksa; dampaknya masih perlu divalidasi melalui wawancara dan pengukuran.

Pemesan menerbitkan kebutuhan dan menentukan boleh tidaknya pembagian. Penyedia mengelola sumber daya dan kapasitas, menyatakan minat, lalu memutuskan bagiannya sendiri. Satu akun dapat memiliki kedua peran pada transaksi berbeda, tetapi tidak pada transaksi yang sama.

## Alur dan prioritas

1. Penyedia mengisi profil, tarif, wilayah dan slot. Pemesan menyusun serta menerbitkan kebutuhan setelah memeriksa data.
2. Penyedia menemukan peluang relevan dan menyatakan minat. Sistem menghitung alokasi dari kandidat yang bersedia dan slot yang tersedia.
3. Semua pihak yang wajib menyetujui versi yang sama; penolakan atau perubahan membuat persetujuan lama gugur.
4. Pemesan mengonfirmasi; sistem memvalidasi ulang kapasitas dan membuat pesanan, reservasi serta tugas secara atomik. Penyedia menyerahkan hasil; pemesan menerima atau meminta perbaikan.
5. Gangguan setelah konfirmasi dicatat dan diselesaikan manual, tanpa reservasi ulang otomatis.

P0: alur produk, peluang, usulan, persetujuan independen, pesanan dan tugas persisten. P1: skenario jasa dan sewa sesudah P0 stabil. P2: peluang eksternal atau kerja sama berulang, setelah validasi akses dan kebutuhan.

## Rancangan teknis dan batas

Next.js, FastAPI, PostgreSQL, Gemini dan Google ADK adalah rancangan, belum implementasi. Perhitungan dan otorisasi harus ditegakkan server; agen hanya bekerja dengan alat dan data yang diizinkan. Sumber awal hanya permintaan internal dengan izin pemesan. Pembayaran, pencarian kontak eksternal, pesan massal dan integrasi marketplace ditunda.

## Keputusan pengguna

Dasar PRD disetujui. Akses jaringan privat memakai autentikasi sungguhan; aset bersama dan hak aksesnya dikelola administrator. Untuk P0, ongkir termasuk tarif. Profil, peluang, pembagian, keputusan, penyimpanan, pesanan dan agen AI harus berfungsi nyata.

## Keputusan terbuka untuk tinjauan

1. Bagaimana mengidentifikasi aset fisik yang sama jika didaftarkan lebih dari sekali?
2. Bagaimana autentikasi publik dan retensi data nyata akan diatur sebelum peluncuran publik?
3. Siapa sasaran uji awal dan apa batas waktu atau operasionalnya?

Desain visual, referensi merek, detail integrasi autentikasi dan batas operasional belum ditetapkan. Kebutuhan serta asumsi terperinci berada di `../PRD.md`.

## Riwayat

- 2026-12-14: Catat keputusan autentikasi jaringan privat, administrator aset bersama, dan ongkir P0.
- 2026-12-14: Catat persetujuan dasar dan pembatasan login demo.
