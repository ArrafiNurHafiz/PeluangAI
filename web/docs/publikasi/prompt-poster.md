# Prompt poster karya PeluangAI

Versi 1.0 · 2026-12-19 · [Indeks dokumentasi](../README.md)

**Tujuan:** poster Instagram untuk pemilihan Juara Favorit di akun resmi @gdgoc.ipb pada 11–19 Januari 2027. Gunakan empat fitur utama sebagai pengganti diagram arsitektur teknis. Ceritakan bagaimana satu pesanan dapat dikerjakan beberapa UMKM.

## Sebelum menggunakan prompt

Ganti teks dalam tanda kurung siku dengan identitas tim yang benar. Lampirkan:

- [Logo aplikasi](../../apps/web/app/icon.svg) dan [referensi visual PeluangAI](sampul.svg).
- Tangkapan layar asli beranda, Pembagian dan Asisten AI. Gunakan data ilustrasi dan pastikan informasi pribadi tidak terlihat.
- Logo universitas jika tersedia dan diizinkan, nama universitas, nama tim, ketua dan anggota.
- QR Code asli untuk `[URL PREVIEW PUBLIK]`. Pilih video demonstrasi, repositori publik atau situs aktif yang dapat diakses tanpa login. Karena aplikasi memakai akun privat, video demonstrasi publik lebih praktis daripada tautan ke halaman masuk.

## Prompt utama

Salin blok berikut ke alat desain. Semua tulisan yang tampil di poster harus berbahasa Indonesia.

```text
Create ONE professional software innovation poster for an Indonesian technology competition, designed for public voting on Instagram.

PROJECT: PeluangAI
TAGLINE: “Pesanan besar, digarap bareng.”

DELIVERABLE
- Portrait 4:5, exactly 1080 × 1350 pixels.
- One full-bleed poster, not a mockup of a poster on a wall.
- Export as a sharp PNG or JPG no larger than 5 MB.
- Use accurate Bahasa Indonesia for all visible copy. Do not print these instructions, layout percentages or section names.
- Make the main idea understandable in three seconds on a phone: several small businesses can share one large order.

ART DIRECTION
Combine modern startup editorial design with warm Indonesian UMKM illustrations. Use a clear typographic hierarchy, a structured asymmetric layout and generous space. Make the product feel approachable, trustworthy and collaborative.

Use the supplied PeluangAI logo and cover artwork as visual references. Preserve the original logo proportions. Use deep forest green #102F26, emerald #096047, mint #8AE5B7, warm ivory #FBFAF4 and soft green #E1F1E7. Use apricot #FFB35B and terracotta #F08A63 sparingly for emphasis. Use Aeonik or a similar geometric sans serif for headlines, and Inter for the body. Use no more than two typefaces.

Keep important content at least 50 px from all edges. Use high contrast and readable type. If space is tight, reduce decoration before reducing text size. Keep text editable where possible.

1. HEADER AND BRAND — approximately 10%
Place the supplied PeluangAI symbol and wordmark prominently at the upper left. The title must read exactly “PeluangAI”. On the right, place:
“[NAMA TIM]”
“[NAMA UNIVERSITAS]”
Use the university logo only if provided. Do not invent logos or identities.

2. MAIN MESSAGE — approximately 25%
Set the headline in large bold type across two lines:
“Pesanan besar,
digarap bareng.”

Emphasize “bareng.” in mint on dark green with a short hand-drawn apricot underline. Add this short description:
“Platform berbasis AI yang membantu UMKM berkolaborasi memenuhi pesanan besar sesuai kapasitas, jadwal, dan anggaran.”

3. PRODUCT AND STORY — approximately 30%
Place a laptop showing the supplied original PeluangAI Pembagian screenshot at the center. Slightly overlap one corner with a phone showing the original mobile Asisten AI screenshot. Keep important controls and numbers visible. Preserve screenshot proportions and content. Do not fabricate an interface. If the screenshots are unavailable, reserve clean device screens for manual placement.

Use expressive flat-vector illustrations of three Indonesian catering kitchens, business owners and stacked meal boxes. Match the ink outlines, striped awnings and warm colors in the supplied cover artwork. Connect the kitchens with subtle curved dotted lines to a single shared order. Keep the product screenshots dominant.

Use this caption and these exact quantities:
“Contoh: 1 Pesanan • 3 UMKM • 300 Nasi Kotak”
“UMKM A — 100 kotak”
“UMKM B — 120 kotak”
“UMKM C — 80 kotak”

The quantities are illustrative and add up to 300. Do not present them as real sales or performance metrics. If a supplied screenshot shows a different order, do not alter its numbers; keep the illustration visually separate from that screenshot.

4. FOUR MAIN FEATURES — approximately 25%
Use a clean two-column, two-row layout, consistent line icons and subtle dividers. Give the third feature slightly stronger visual emphasis because collaborative order allocation is the key innovation. Use the following headings and descriptions exactly:

01 — Asisten AI
“Membantu menyusun kebutuhan dan menganalisis penawaran.”
Icon: conversation with a small sparkle.

02 — Pencocokan Peluang
“Menemukan pesanan yang sesuai dengan kemampuan UMKM.”
Icon: matching businesses or a target.

03 — Pembagian Pesanan
“Membagi pesanan besar sesuai kapasitas setiap UMKM.”
Icon: one order branching into three parts.

04 — Negosiasi & Pesanan
“Menawar harga, menyepakati pembagian, dan memantau pesanan.”
Icon: handshake or checklist.

5. TEAM AND CALL TO ACTION — reserve at least 220 px in height
Use a dark forest green footer. Adjust the other sections proportionally to fit the QR code and team identity without clipping. On the left, display:
“Bersama, lebih banyak peluang.”
“Tim: [NAMA TIM]”
“Ketua: [NAMA KETUA TIM]”
“Anggota: [NAMA ANGGOTA TIM]”
“[NAMA UNIVERSITAS]”

On the right, place the supplied functional QR Code for [URL PREVIEW PUBLIK] in a white square at least 170 × 170 px. Preserve its proportions and a clear white margin of at least four QR modules on every side. Do not stylize, redraw, distort or cover it. If no real QR asset is provided, leave the square blank for manual placement. Do not generate a fake QR code. Place this label beside or above the square:
“Scan untuk lihat demo!”

FINAL REVIEW
Keep the emphasis on the collaboration between UMKM. AI assists with questions and comparisons; the server calculates allocations and costs, and people approve the plan. Do not imply the AI places orders autonomously. Do not add payment features, invented statistics, testimonials, technical architecture diagrams, watermarks or generator branding. Check spelling, names, quantities, text contrast and mobile readability before export.
```

## Negative prompt

Gunakan blok terpisah ini bila alat desain mendukung *negative prompt*.

```text
Generic AI poster, cyberpunk, futuristic neon, excessive gradients, glowing circuit boards, humanoid robots, random holograms, excessive 3D objects, cluttered academic poster, tiny typography, unreadable Indonesian text, spelling mistakes, fake QR codes, distorted laptop screens, fabricated interfaces, invented statistics, unnecessary charts, inconsistent icons, stock photo collage, generic corporate template, watermarks, excessive shadows, oversaturated colors, poor alignment, crowded feature cards, low resolution, clipped text, poster-on-wall mockup.
```

## Pemeriksaan sebelum dikirim

- [ ] Judul PeluangAI, identitas tim, empat fitur utama, antarmuka asli dan QR Code terlihat jelas.
- [ ] Tidak ada teks `[NAMA ...]`, `[URL ...]` atau bidang kosong yang tertinggal. Ejaan nama sudah benar.
- [ ] Contoh pembagian benar: 100 + 120 + 80 = 300 kotak.
- [ ] Teks mudah dibaca di layar ponsel, gambar tidak terpotong, dan tidak ada data pribadi yang tidak diperlukan.
- [ ] QR Code **pada berkas hasil ekspor** berhasil dipindai. Buka tujuannya di jendela privat tanpa login dan pastikan tautan aktif minimal hingga **19 Januari 2027**.
- [ ] Potret 4:5, **1080 × 1350 piksel**, JPG (.jpg) atau PNG (.png), maksimal **5 MB**.
- [ ] Nama berkas: `SoftDev_Nama Tim_Nama Ketua Tim_Poster.png` atau `SoftDev_Nama Tim_Nama Ketua Tim_Poster.jpg`. Ganti nama tim dan nama ketua dengan data sebenarnya.

## Riwayat

- 1.0 — 2026-12-19: Prompt utama, negative prompt, aset pendukung dan pemeriksaan sesuai ketentuan poster karya.
