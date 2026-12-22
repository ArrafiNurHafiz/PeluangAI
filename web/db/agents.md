# agents.md — db

## Peran dan scope
Rancangan migrasi dan data demo sintetis PostgreSQL. Jangan menaruh kredensial atau data pribadi di fixture.

## Rujukan dan kontrak
Baca `../PRD.md`, `../docs/arsitektur/arsitektur.json` dan `../docs/arsitektur/arsitektur.md`. Pastikan constraint kuantitas, kapasitas, keunikan versi, keputusan, pesanan dan reservasi mendukung transaksi API.

## Aturan dan validasi
Uji migrasi dan rollback pada database uji terisolasi; hindari operasi destruktif pada data nyata. Perintah belum tersedia.

## Agent tetangga
API: `../apps/api/agents.md`, kontrak data dan transaksi.

## Sinkronisasi
2026-12-14: PRD 0.2, arsitektur 0.1; folder ini baru berisi kontrak, belum ada implementasi.
