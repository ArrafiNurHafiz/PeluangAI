# agents.md — apps/web

## Peran dan scope
Rancangan frontend Next.js untuk profil, kebutuhan, peluang, keputusan dan tugas. Jangan menegakkan otorisasi atau menghitung angka bisnis sebagai sumber kebenaran di browser.

## Rujukan dan kontrak
Baca `../../PRD.md`, `../../design_system.md`, `../../docs/arsitektur/arsitektur.json` dan kontrak API di `../../docs/arsitektur/arsitektur.md`. Backend adalah sumber status dan hak akses. Login demo hanya di lingkungan tertutup.

## Aturan dan validasi
Pakai token desain; tampilkan loading, kosong dan error; hormati reduced motion. Uji browser, keyboard dan mobile sesuai PRD. Belum ada perintah proyek yang terverifikasi.

## Agent tetangga
API: `../api/agents.md`, kontrak request dan respons.

## Sinkronisasi
2026-12-14: PRD 0.2, arsitektur 0.1; folder ini baru berisi kontrak, belum ada implementasi.
