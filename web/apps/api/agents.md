# agents.md — apps/api

## Peran dan scope
Rancangan FastAPI: sesi, izin, domain, agen dan transaksi. Hanya login boleh demo di lingkungan tertutup; jangan gunakan untuk autentikasi publik.

## Rujukan dan kontrak
Baca `../../PRD.md`, `../../docs/arsitektur/arsitektur.json` dan `../../docs/arsitektur/arsitektur.md`. Server memvalidasi identitas sesi, kepemilikan, angka, versi dan kapasitas; agen tidak membuat keputusan manusia.

## Aturan dan validasi
Kunci dan validasi saat konfirmasi; pesanan, reservasi dan tugas atomik serta idempotent. Jangan catat kontak pribadi atau kirim ke model. Uji API, transaksi bersamaan, rollback dan batas akses; perintah belum tersedia.

## Agent tetangga
Web: `../web/agents.md`, kontrak API. Database: `../../db/agents.md`, skema dan transaksi.

## Sinkronisasi
2026-12-14: PRD 0.2, arsitektur 0.1; folder ini baru berisi kontrak, belum ada implementasi.
