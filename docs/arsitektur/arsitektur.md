# Arsitektur PeluangAI

Versi: 0.8.1 | 2026-12-15 | Status: implementasi P0, verifikasi eksternal belum lengkap

Sumber struktur: `arsitektur.json`; kebutuhan: `../../PRD.md` versi 0.3. Diagram membedakan integrasi AI eksternal yang belum diverifikasi.

## Batas dan alur

Browser menggunakan web Next.js dan API FastAPI. PostgreSQL menyimpan sesi, aset, slot, kebutuhan, usulan, pesanan dan tugas. Konfirmasi dan reservasi dijalankan server dalam transaksi. Agen Gemini/ADK menggunakan kandidat dari server; koneksi Gemini nyata belum diuji.

Akses jaringan privat memerlukan autentikasi sungguhan dan sesi terpisah. [Gerbang Nginx](../../apps/api/README.md) melayani HTTPS pada IP privat, membatasi login dan memisahkan rute web/API pada origin yang sama. Kedua layanan hulu hanya mendengarkan pada loopback. `/api/v1/ready` memeriksa konfigurasi, tabel dan admin, bukan Gemini. Akses publik belum disetujui.

Mode lokal `./peluang start` menggunakan gerbang yang sama tanpa TLS, khusus `127.0.0.1:3100`. Mode privat tetap wajib HTTPS. Instalasi terkelola memakai volume permanen, migrasi dengan checksum dan role PostgreSQL terpisah dari pemilik skema. Administrator membuat anggota dari `/admin/users`; perubahan sandi di `/auth/password` mencabut semua sesi pemilik. Kunci Gemini opsional dibaca server per putaran, tidak disertakan dalam build web.

## Integritas

Hanya kandidat yang berminat dan memenuhi syarat; urutkan tarif dan ID. Perubahan usulan menggugurkan persetujuan. Konfirmasi pemesan mengunci permintaan, aset dan slot dalam urutan stabil, memvalidasi ulang dan membuat pesanan, reservasi dan tugas dalam satu transaksi; kegagalan rollback. Database menerapkan keunikan dan batas kapasitas. Slot memakai interval awal inklusif, akhir eksklusif dan dimiliki aset bersama. Administrator memberikan akses aset.

## Kontrak alat agen

`POST /api/v1/agent/turn` menggunakan alat pencarian kandidat yang dibatasi hak pemesan. Model hanya menerima daftar kolom yang belum lengkap dan agregat kandidat; server menyusun keluaran dari data aktual. Hanya manusia mengambil keputusan. Batas delapan panggilan, dua pencarian alternatif dan satu retry sementara; kegagalan AI tidak menghasilkan kandidat palsu.

Dari [Asisten AI](../../apps/web/README.md#asisten-ai) atau kartu kebutuhan, server memilih satu penyedia sesuai [urutan kunci](../../apps/api/README.md#langkah-terakhir-asisten-ai-opsional). Untuk Tencent TokenHub, server menjalankan pencarian lebih dulu dan mengirim jumlah kandidat serta nama kolom kosong melalui HTTPS ke wilayah yang dipilih (Guangzhou atau Singapura). Model mengurutkan pertanyaan; kandidat, tarif, dan keputusan tetap berasal dari aplikasi.

Jika Tencent dan Gemini tidak aktif, 9Router lokal dapat melayani permintaan. Model melalui `127.0.0.1:20128/v1/chat/completions` harus meminta satu pencarian tanpa argumen, lalu memberikan JSON tervalidasi. Tidak ada penerusan kunci antarpenyedia, pergantian penyedia saat gagal, atau akses model ke tindakan tulis.

## API

Pengecualian untuk [demo lokal](../../apps/api/README.md#demo-lokal-tanpa-kata-sandi) hanya berlaku pada origin dan basis data review yang telah disiapkan khusus. Peran demo dipetakan ke dua akun sintetis nonadmin. Kuki, kedaluwarsa, pemeriksaan izin dan pencabutan sesi sama dengan login biasa.

Awalan `/api/v1`. Profil dan slot: `/profiles`, `/slots`; kebutuhan dan minat: `/requests`, `/requests/{id}/publish`, `/requests/{id}/interests/{slot_id}`, `/opportunities`; usulan: `/requests/{id}/proposals`, `/proposals/{id}/decision`, `/proposals/{id}/confirm`; pelaksanaan: `/orders`, `/tasks/{id}/transition`, `/tasks/{id}/incidents`, `/incidents/{id}/approve` dan `/incidents/{id}/resolve`. Kontrak lengkap tersedia pada OpenAPI aplikasi. Identitas berasal dari sesi; pengulangan konfirmasi yang sah dengan kunci sama mengembalikan pesanan yang sama.

## Keputusan dan pekerjaan terbuka

- Next.js, FastAPI dan PostgreSQL digunakan pada implementasi. Integrasi Gemini/ADK belum diuji terhadap layanan eksternal.
- Administrator mengelola akses aset bersama; identifikasi aset fisik duplikat tetap memerlukan pemeriksaan manusia. Ongkir termasuk tarif P0.
- P1 jasa dan sewa mengikuti PRD; penyelesaian gangguan pascakonfirmasi manual.
- CI menjalankan pemeriksaan web dan API, termasuk integrasi memakai database PostgreSQL khusus.

## Riwayat

- 0.8.1 — 2026-12-15: Pilihan wilayah Tencent untuk HY4 dan Step 5 (FR-010).

- 0.8 — 2026-12-15: Halaman Asisten AI dan integrasi Tencent TokenHub (FR-010).

- 0.7 — 2026-12-15: Dokumentasikan batas sesi demo terisolasi (NFR-001, NFR-007).

- 0.6 — 2026-12-15: Jalur 9Router lokal sebagai alternatif Gemini langsung.

- 0.5 — 2026-12-15: Instalasi lokal dan privat dengan data persisten serta pengelolaan akun.

- 0.4 — 2026-12-15: Gerbang privat, pemeriksaan kesiapan dan pengujian browser lintas sesi.

- 0.3 — 2026-12-14: Catat implementasi alur P0 dan batas verifikasi eksternal.
- 0.2 — 2026-12-14: Catat fondasi autentikasi dan katalog aset serta keputusan jaringan privat.
- 0.1 — 2026-12-14: Rancangan awal berdasarkan PRD 0.2.
