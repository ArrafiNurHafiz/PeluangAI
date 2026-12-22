# Kamus data dan transaksi PeluangAI

Versi: 1.0 | Tanggal: 2026-12-18 | Mode B · P0 akun privat · PostgreSQL 16

[Indeks dokumentasi](README.md) · [Arsitektur](arsitektur/arsitektur.md) · [PRD 0.7](../PRD.md) · [Panduan operator](../apps/api/README.md)

**Kapan kapasitas terpakai?** Minat, usulan, tawaran dan persetujuan belum mengurangi stok. Hanya konfirmasi yang berhasil menambah `slots.reserved` sekaligus membuat pesanan, reservasi dan tugas. Penerimaan hasil tidak mengembalikan kuota. Penyelesaian insiden dapat mengembalikan bagian yang tidak dikerjakan.

Untuk menelusuri pesanan, mulai dari `orders.request_id` untuk kebutuhan asal dan `orders.proposal_id` untuk syarat serta harga yang disepakati. Ikuti `tasks.reservation_id` ke `reservations.slot_id` untuk pemakaian kapasitas. Jangan menghitung ulang biaya historis dari profil terkini.

- [Migrasi dan izin](#migrasi-dan-izin)
- [Kamus tabel](#kamus-tabel): [akun dan aset](#akun-dan-aset), [permintaan dan minat](#permintaan-dan-minat), [versi dan harga](#versi-dan-harga), [pesanan dan pelaksanaan](#pesanan-dan-pelaksanaan)
- [Pencocokan dan alokasi](#pencocokan-dan-alokasi) · [Masa berlaku dan tawaran](#masa-berlaku-dan-tawaran)
- [Konfirmasi dan konkurensi](#konfirmasi-dan-konkurensi) · [Tugas dan insiden](#tugas-dan-insiden)
- [Batas integritas](#batas-integritas) · [Penghapusan dan retensi](#penghapusan-dan-retensi)

## Migrasi dan izin

Skema aplikasi terdiri dari **16 tabel** di `public` pada instalasi terkelola. Satu tabel tambahan di skema `installer` mencatat migrasi. Sumber definisi, menurut urutan penerapan:

| Migrasi | Dampak |
| --- | --- |
| [001_auth_assets.sql](../db/001_auth_assets.sql) | Akun, sesi dan aset. Tidak membuat akun awal. |
| [002_profiles.sql](../db/002_profiles.sql) | Akses aset, profil dan slot bersama. |
| [003_requests.sql](../db/003_requests.sql) | Permintaan dan minat. |
| [004_planning.sql](../db/004_planning.sql) | Usulan sampai persetujuan insiden, indeks unik parsial dan pemicu pembatalan versi. |
| [005_price_offers.sql](../db/005_price_offers.sql) | Menambah `profile_rate_idr`, `note` dan pemeriksaan `price_offer_below_profile` pada `proposal_allocations`. Alokasi lama tetap sah dengan kedua kolom baru `NULL`. |

**Instalasi terkelola.** [Skrip `peluang`](../peluang) memanggil [install_db.py](../apps/api/install_db.py) pada `./peluang setup`, bukan `start` atau `private`. Cadangkan dan hentikan aplikasi sebelum memperbarui. Penginstal memakai satu transaksi sebagai `postgres` pada basis data `peluang` di loopback port `55440`:

1. Ambil `pg_advisory_xact_lock(71253012)` agar sesama penginstal menunggu. Buat skema dan tabel pencatat bila belum ada.
2. Urutkan berkas `db/[0-9][0-9][0-9]_*.sql` berdasarkan nama. Jalankan dan catat yang belum terdaftar. Batalkan bila daftar kosong, berkas yang sudah tercatat hilang atau SHA-256 isi berkas berubah. Tambahkan berkas bernomor baru untuk perubahan; pemeriksaan ini bukan pemeriksaan urutan nomor tanpa celah atau struktur aktual tabel.
3. Buat role login `peluang_app` dengan verifikator SCRAM-SHA-256 bila belum ada. Berikan `USAGE` pada skema `public` dan seluruh sekuensnya, `SELECT`, `INSERT`, `UPDATE` pada semua tabel `public`, serta `DELETE` pada `sessions`, `asset_access`, `interests`. Ini pemberian hak, bukan pencabutan hak lain yang mungkin sudah ada.
4. Hanya bila `users` kosong, buat `admin` dengan hash Argon2 dari sandi awal privat. Penginstal membuat berkas sandi acak bila belum ada, menolak sandi kurang dari 12 karakter dan tidak menimpa akun lama. Bila akhirnya tidak ada admin, instalasi gagal. Kegagalan membatalkan perubahan basis data, bukan penulisan berkas sandi di sistem berkas.

**Instalasi manual.** Terapkan 001–005 sekali pada basis data kosong menurut [panduan API](../apps/api/README.md). SQL ini tidak mengisi catatan `installer.migrations` atau menyiapkan role aplikasi. Jangan menjalankan penginstal terkelola di atas tabel manual seolah migrasinya sudah tercatat. [provision_user.py](../apps/api/provision_user.py) mengunci `users` dengan `SHARE ROW EXCLUSIVE`; `--bootstrap` hanya untuk akun pertama, sedangkan penambahan biasa mensyaratkan sudah ada akun.

`GET /api/v1/ready` di [main.py](../apps/api/main.py) memeriksa origin, koneksi, keberadaan admin, 16 nama relasi dan dua kolom migrasi 005. Hasil siap tidak membuktikan semua indeks, pemicu, izin, checksum atau data konsisten.

## Kamus tabel

Kolom **wajib** kecuali bertanda `?` (boleh `NULL`). `PK` = kunci primer, `UQ` = unik, `FK → users` berarti referensi ke `users.id`, demikian pula untuk tabel lain. Setiap `id` bertipe **identitas** adalah `bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY`. Nilai setelah `=` adalah bawaan SQL. Batas angka inklusif. Semua biaya dalam rupiah bulat; Rp100 miliar = `100000000000`. `timestamptz` menyatakan titik waktu, bukan nama zona; masukan jadwal API wajib berzona dan antarmuka menampilkan WIB.

### `installer.migrations`

Khusus penginstal terkelola. Satu baris per berkas yang diterapkan, tanpa waktu eksekusi.

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `filename` | `text` | PK, nama berkas beserta ekstensi. |
| `checksum` | `text` | SHA-256 heksadesimal atas byte berkas, dihitung penginstal. |

### Akun dan aset

#### `users`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Akun peserta. |
| `username` | `varchar(64)` | UQ, pola `^[A-Za-z0-9_.-]{3,64}$`. |
| `password_hash` | `text` | Hash sandi Argon2 dari aplikasi, bukan sandi asli. |
| `is_admin` | `boolean = false` | Hak administrasi. Pemesan dan penyedia ditentukan dari transaksi, bukan kolom peran tetap. |

#### `sessions`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `token_hash` | `bytea` | PK, SHA-256 biner atas token acak cookie. |
| `user_id` | `bigint` | FK → `users`, `ON DELETE CASCADE`. Satu akun dapat memiliki beberapa sesi. |
| `expires_at` | `timestamptz` | Batas sesi; API menetapkan delapan jam sejak penerbitan. |

Indeks terpisah pada `user_id` dan `expires_at`.

#### `assets`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Sumber daya fisik bersama. |
| `name` | `varchar(120)` | Nama, tidak kosong setelah `btrim`. |
| `unit` | `varchar(40)` | Satuan kapasitas dan tarif, tidak kosong setelah `btrim`. |

UQ (`name`, `unit`) mencegah pasangan identik, bukan pendaftaran ulang satu dapur fisik dengan nama lain. Administrator mengelola identitas ini.

#### `asset_access`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `asset_id` | `bigint` | FK → `assets`. |
| `user_id` | `bigint` | FK → `users`, penerima akses. |

PK (`asset_id`, `user_id`). Akses banyak-ke-banyak; pemberian ulang tidak menggandakan baris. Admin dapat melihat semua aset, tetapi pengelolaan profil dan slot melalui API tetap memerlukan akses eksplisit.

#### `profiles`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Profil penawaran. |
| `user_id` | `bigint` | FK → `users`, pemilik profil. |
| `asset_id` | `bigint` | FK → `assets`, sumber satuan dan slot. |
| `category` | `varchar(120)?` | Kategori produk. |
| `region` | `varchar(120)?` | Wilayah layanan. |
| `specification` | `text?` | Spesifikasi penawaran; API membatasi 4.000 karakter. |
| `rate_idr` | `bigint?` | Tarif per satuan, 0–100 miliar. `NULL` berarti belum diisi, berbeda dari nol. |

Indeks terpisah pada `user_id` dan `asset_id`. Boleh ada beberapa profil untuk pasangan yang sama. Tidak ada FK pasangan ke `asset_access`. API hanya menampilkan profil sendiri yang aksesnya masih berlaku; hanya pemilik dengan akses boleh mengubah profil.

#### `slots`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Satu jendela kapasitas bersama. |
| `asset_id` | `bigint` | FK → `assets`, bukan ke profil atau pengguna. |
| `starts_at` | `timestamptz` | Awal, harus sebelum `ends_at`. |
| `ends_at` | `timestamptz` | Akhir. |
| `capacity` | `integer` | Kapasitas awal, 1–100.000. |
| `reserved` | `integer = 0` | Terpakai, 0–`capacity`. Sisa = `capacity - reserved`. |

Indeks (`asset_id`, `starts_at`, `ends_at`). [profiles.py](../apps/api/profiles.py) mengunci baris aset sebelum memeriksa benturan. Interval `[awal, akhir)` boleh bersambung. Dua slot aset yang sama bentrok bila `awal_lama < akhir_baru` dan `akhir_lama > awal_baru`. Pengubahan juga mengunci slot, mengecualikan dirinya saat mencari benturan dan menolak `reserved > 0`. Tidak ada constraint SQL yang melarang tumpang tindih antarslot.

### Permintaan dan minat

#### `requests`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Permintaan. |
| `owner_id` | `bigint` | FK → `users`, pemesan. |
| `category` | `varchar(120)?` | Kategori produk. |
| `region` | `varchar(120)?` | Wilayah tujuan. |
| `specification` | `text?` | Spesifikasi; API membatasi 4.000 karakter. |
| `unit` | `varchar(40)?` | Satuan yang harus cocok dengan aset. |
| `quantity` | `integer?` | Jumlah, 1–100.000. |
| `budget_idr` | `bigint?` | Batas belanja keseluruhan, 0–100 miliar. |
| `starts_at` | `timestamptz?` | Awal pengerjaan. |
| `ends_at` | `timestamptz?` | Akhir pengerjaan. |
| `deadline` | `timestamptz?` | Tenggat pemesanan, bukan akhir pengerjaan. |
| `splittable` | `boolean?` | Izin pembagian; `false` adalah jawaban lengkap. |
| `status` | `varchar(20) = 'draft'` | `draft`, `published`, `confirmed`. |

SQL menolak empat kolom teks kebutuhan yang kosong setelah `btrim` jika diisi, mewajibkan `deadline <= starts_at` dan `starts_at < ends_at` bila masing-masing pasangan tersedia, serta mewajibkan semua sepuluh kolom opsional terisi di luar `draft`. Indeks (`owner_id`, `id`) dan (`status`, `deadline`).

[requests_api.py](../apps/api/requests_api.py) membatasi perubahan pada pemilik. `PUT` mengganti seluruh isi kebutuhan; kolom terlewat menjadi `NULL` pada draf. Publikasi `draft` menjadi `published` dan penggantian isi `published` memerlukan data lengkap serta tenggat mendatang. Permintaan lewat tenggat tetap tersimpan sebagai `published`, tetapi tidak muncul sebagai peluang aktif. Konfirmasi mengubahnya menjadi `confirmed` dan menutup pengeditan.

#### `interests`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `request_id` | `bigint` | FK → `requests`. |
| `user_id` | `bigint` | FK → `users`, penyedia yang berminat. |
| `slot_id` | `bigint` | FK → `slots`, bukan ke profil. |

PK (`request_id`, `user_id`, `slot_id`), indeks pada `slot_id`. API mengunci permintaan, aset dan slot, memeriksa kecocokan lalu mengabaikan duplikat saat menyatakan minat. Penyedia boleh menarik minat sendiri selama status masih `published`; penarikan tidak mensyaratkan kecocokan atau tenggat yang masih berlaku. Perubahan kebutuhan tidak menghapus minat lama. Kelayakan diperiksa lagi saat menghitung usulan.

### Versi dan harga

#### `proposals`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Identitas satu versi, bukan nomor versi. |
| `request_id` | `bigint` | FK → `requests`. |
| `version` | `integer` | Nomor positif dalam satu permintaan. |
| `status` | `text` | Tersimpan: `active`, `invalid`, `confirmed`. |
| `request_snapshot` | `jsonb` | Salinan seluruh baris permintaan kecuali `status`, termasuk `id` dan `owner_id`. |
| `expires_at` | `timestamptz` | Batas waktu versi. |
| `total_idr` | `bigint` | Total bagian teralokasi, minimal 0. Bisa melebihi anggaran. |
| `shortage` | `integer` | Jumlah yang belum teralokasi, minimal 0. |
| `created_at` | `timestamptz = now()` | Waktu pencatatan versi. |

UQ (`request_id`, `version`). Indeks unik parsial `proposals_one_active` pada `request_id` hanya untuk `status = 'active'`. Tidak ada nilai SQL `expired`.

#### `proposal_allocations`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `proposal_id` | `bigint` | FK → `proposals`, versi pemilik bagian. |
| `slot_id` | `bigint` | FK → `slots`. |
| `asset_id` | `bigint` | FK → `assets`. |
| `profile_id` | `bigint` | FK → `profiles`, penawaran yang dipilih. |
| `provider_id` | `bigint` | FK → `users`, penyedia teralokasi. |
| `quantity` | `integer` | Jumlah pada bagian ini, 1–100.000. |
| `rate_idr` | `bigint` | Tarif efektif per satuan, 0–100 miliar. |
| `slot_start` | `timestamptz` | Awal slot ketika versi dibuat. |
| `slot_end` | `timestamptz` | Akhir slot ketika versi dibuat. |
| `slot_capacity` | `integer` | Kapasitas penuh saat itu, bukan sisa. |
| `profile_rate_idr` | `bigint?` | Tarif profil asal bila ada diskon. |
| `note` | `varchar(300)?` | Catatan tawaran khusus, boleh kosong saat ada diskon. |

PK (`proposal_id`, `slot_id`) mencegah satu slot dihitung dua kali dalam satu versi. Indeks pada `slot_id`, `profile_id` dan pasangan (`asset_id`, `provider_id`). SQL mensyaratkan kedua kolom tawaran `NULL` atau `rate_idr < profile_rate_idr <= 100000000000` dengan tarif profil terisi. Catatan tanpa diskon ditolak.

#### `proposal_decisions`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `proposal_id` | `bigint` | FK → `proposals`. |
| `user_id` | `bigint` | FK → `users`, pemesan atau penyedia versi ini. |
| `approved` | `boolean` | Setuju atau menolak. Belum memutuskan berarti belum ada baris. |
| `decided_at` | `timestamptz = now()` | Waktu keputusan; diperbarui dengan `clock_timestamp()` saat keputusan diganti. |

PK (`proposal_id`, `user_id`): satu keputusan terakhir per peserta per versi, meskipun penyedia mendapat beberapa slot. Bukan riwayat setiap klik.

### Pesanan dan pelaksanaan

#### `orders`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Pesanan hasil konfirmasi. |
| `request_id` | `bigint` | UQ, FK → `requests`: paling banyak satu pesanan per permintaan. |
| `proposal_id` | `bigint` | UQ, FK → `proposals`: paling banyak satu pesanan per versi. |
| `owner_id` | `bigint` | FK → `users`, pemesan. |
| `idempotency_key` | `varchar(128)` | Kunci konfirmasi dari klien; API mensyaratkan 1–128 karakter. |
| `status` | `text` | `active` atau `completed`. |
| `created_at` | `timestamptz = now()` | Waktu pencatatan pesanan. |

UQ (`owner_id`, `idempotency_key`); tidak ada tabel operasi idempotensi terpisah. Syarat pekerjaan dibaca dari `proposals.request_snapshot`.

#### `reservations`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Reservasi satu slot. |
| `order_id` | `bigint` | FK → `orders`. |
| `slot_id` | `bigint` | FK → `slots`. |
| `quantity` | `integer` | Jumlah awal, 1–100.000. |
| `released` | `integer = 0` | Pelepasan kumulatif, 0–`quantity`. |

UQ (`order_id`, `slot_id`). Jumlah yang masih dibebankan ke slot adalah `quantity - released`.

#### `tasks`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Tugas satu bagian. |
| `order_id` | `bigint` | FK → `orders`. |
| `reservation_id` | `bigint` | UQ, FK → `reservations`. |
| `provider_id` | `bigint` | FK → `users`, pelaksana. |
| `quantity` | `integer` | Jumlah tugas saat ini, 1–100.000; tetap positif walau dibatalkan. |
| `status` | `text` | `assigned`, `submitted`, `revision`, `accepted`, `cancelled`. |

Ada juga UQ (`order_id`, `reservation_id`). SQL membatasi maksimal satu tugas per reservasi, bukan mewajibkan tugas ada atau memeriksa bahwa keduanya menunjuk pesanan yang sama.

#### `incidents`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `id` | identitas | Kasus gangguan pada satu tugas. |
| `task_id` | `bigint` | FK → `tasks`. |
| `created_by` | `bigint` | FK → `users`, pelapor. |
| `description` | `text` | Masalah, tidak kosong setelah `btrim`. |
| `completed_quantity` | `integer` | Jumlah selesai, minimal 0. API membatasi hingga jumlah tugas saat ini. |
| `resolution` | `text` | Penyelesaian yang diajukan, tidak kosong setelah `btrim`. |
| `status` | `text` | `open` atau `resolved`. |
| `created_at` | `timestamptz = now()` | Waktu pelaporan. |

Indeks unik parsial `incidents_one_open_task` pada `task_id` untuk `status = 'open'`. Satu tugas dapat memiliki beberapa kasus berurutan. API membatasi masing-masing teks hingga 4.000 karakter.

#### `incident_approvals`

| Kolom | Tipe | Makna dan batas |
| --- | --- | --- |
| `incident_id` | `bigint` | FK → `incidents`. |
| `user_id` | `bigint` | FK → `users`, pihak yang menyetujui penyelesaian. |

PK (`incident_id`, `user_id`). Keberadaan baris berarti setuju; tidak ada kolom untuk penolakan atau waktu persetujuan.

## Pencocokan dan alokasi

[requests_api.py](../apps/api/requests_api.py) menentukan peluang dan siapa yang boleh berminat. [planning.py](../apps/api/planning.py) menentukan isi usulan melalui `ELIGIBLE_OFFERS`, `candidates` dan `allocate_offers`:

1. Permintaan harus `published` dan belum lewat tenggat. Penyedia bukan pemesan, berminat pada slot, memiliki akses aset dan tarif profil terisi. Kategori, wilayah, spesifikasi dan satuan harus sama setelah `lower()`; bukan pencarian berdasarkan kemiripan. Slot mencakup seluruh waktu pengerjaan dan masih menyisakan kapasitas.
2. Untuk setiap `slot_id`, pilih satu penawaran menurut `rate_idr`, lalu `provider_id`, lalu `profile_id` terkecil. Urutkan pemenang menurut `rate_idr`, lalu `slot_id`. Beberapa akun atau profil pada satu aset tidak menggandakan kuota slot.
3. Jika boleh dibagi, ambil nilai terkecil antara sisa kebutuhan dan sisa kapasitas setiap slot sampai cukup atau kandidat habis. Jika tidak, pilih slot pertama yang mampu memenuhi semuanya. Bila tidak ada yang cukup, tampilkan bagian dari **satu** slot berkapasitas tersisa terbesar; bila seri, ambil yang lebih dahulu dalam urutan tadi. Tanpa kandidat, total nol dan seluruh jumlah menjadi kekurangan.
4. Jumlahkan `quantity × rate_idr` tiap bagian. Logistik sudah termasuk tarif. Anggaran dan kekurangan menghalangi **konfirmasi**, bukan pembuatan usulan. [allocation.py](../apps/api/allocation.py) adalah kalkulator terpisah dengan opsi ongkir tetap; bukan jalur pemesanan dan tidak menentukan hasil parsial di atas.

## Masa berlaku dan tawaran

`_new_version` menandai versi tersimpan `active` sebelumnya sebagai `invalid`, lalu menulis versi `MAX(version) + 1` (mulai 1), salinan permintaan dan batas yang lebih awal antara **30 menit sejak pembuatan versi** dan `deadline`. Setiap versi mendapat `id` baru tanpa keputusan. Penghitungan ulang memilih ulang dari tarif profil, tidak membawa diskon versi lama.

**Status efektif berbeda dari kolom `status`.** `PROPOSAL_STATUS` di [planning.py](../apps/api/planning.py) digunakan saat membaca riwayat dan memvalidasi tindakan:

1. Untuk `confirmed` atau `invalid`, kembalikan nilai tersimpan.
2. Untuk `active`, bila `expires_at` atau `deadline` sudah tercapai menurut `clock_timestamp()`, tampilkan `expired` tanpa menulis ke tabel.
3. Jika permintaan tidak lagi `published`, salinan berbeda dari baris sekarang selain `status`, atau suatu bagian tidak lagi layak, tampilkan `invalid`. Setiap bagian harus masih cocok dengan slot, aset, penyedia, profil, tarif asal (`COALESCE(profile_rate_idr, rate_idr)`), interval dan kapasitas penuh yang dicatat serta punya sisa cukup. Penawaran lebih murah yang datang kemudian tidak mengganti bagian yang sudah dipilih.
4. Selain itu tetap `active`. `can_confirm` dihitung untuk pemesan, bukan kolom atau jaminan bahwa kapasitas akan tetap tersedia.

**Kapan `invalid` benar-benar ditulis?**

| Peristiwa | Versi tersimpan `active` yang ditutup |
| --- | --- |
| Versi baru, perubahan isi permintaan terbit atau penarikan minat yang berhasil | Versi permintaan itu, termasuk bila penarik minat tidak mendapat bagian. Menambah minat saja tidak menutup versi. |
| Keputusan `approved = false` | Versi yang ditolak. Tidak bisa dihidupkan dengan mengirim persetujuan lagi. |
| Pemicu `planning_slot_changed` | Versi yang menggunakan slot saat `DELETE` atau `UPDATE OF asset_id, starts_at, ends_at, capacity`. Perubahan `reserved` saja tidak memicu ini. |
| Pemicu `planning_profile_changed` | Versi yang memakai profil saat `UPDATE` atau `DELETE`. |
| Pemicu `planning_access_removed` | Versi yang memakai pasangan aset dan penyedia lama saat `UPDATE` atau `DELETE` akses. |
| Konfirmasi pesanan lain | Versi dengan bagian pada slot yang baru dipesan dan kini tidak lagi cukup. Pelepasan kuota kelak tidak memulihkannya. |

Ketiga pemicu [migrasi 004](../db/004_planning.sql) berjalan per baris setelah operasi, termasuk pembaruan kolom terkait ke nilai yang sama. Mengembalikan nilai semula tidak membuka versi. Pemicu tidak meniadakan FK yang bisa menggagalkan penghapusan.

**Tawaran harga (FR-016).** Hanya penyedia bagian pada versi aktif boleh menurunkan tarif efektif slot miliknya. Tarif sama atau lebih tinggi ditolak. `offer_price` membuat versi baru tanpa mengurutkan ulang; jumlah, syarat, kekurangan, tarif profil dan bagian lain tetap. Tarif asal disimpan sejak diskon pertama, catatan baru menggantikan catatan bagian itu (teks kosong menjadi `NULL`). Total baru = total lama dikurangi `(tarif efektif lama − tarif baru) × jumlah bagian`.

Contoh: 120 kotak dari Rp27.000 menjadi Rp26.000 mengurangi total Rp120.000. Jika turun lagi menjadi Rp25.000, penghematan kumulatif terhadap profil Rp240.000. Pemesan melihat `savings_idr` dan `over_budget_idr` hasil hitung. [agent_api.py](../apps/api/agent_api.py) membandingkan versi diskon yang masih aktif, bukan mengubah data atau memberi persetujuan.

## Konfirmasi dan konkurensi

[main.py](../apps/api/main.py) membuka koneksi Psycopg melalui dependensi `DB` berskala fungsi. Pada jalur perencanaan, transaksi selesai sebelum respons sukses dikirim; pengecualian membatalkan perubahan. Kode tidak menetapkan isolasi `SERIALIZABLE`. Integritas mengandalkan penguncian baris, pemeriksaan ulang dan constraint.

**Sebelum konfirmasi.** Pembuatan versi, tawaran dan keputusan mengunci permintaan, lalu aset dari *semua* minat menurut ID, termasuk yang belum layak. Tawaran dan keputusan juga mengunci versi serta memeriksa status efektif. Hanya pemesan dan penyedia teralokasi boleh mencatat keputusan dari akun masing-masing. Tawaran bukan keputusan.

**Urutan `confirm_proposal` di [planning.py](../apps/api/planning.py):**

1. Cari permintaan dari versi, kunci permintaan `FOR UPDATE` dan pastikan pemiliknya adalah pemanggil. Cari pesanan berdasarkan pemilik dan `Idempotency-Key`. Jika versi sama, kembalikan `order_id` lama sebelum menguji status aktif. Tolak kunci yang dipakai untuk versi lain atau permintaan yang sudah memiliki pesanan dengan kunci lain.
2. Kunci seluruh aset yang diminati menurut ID, slot teralokasi menurut ID, lalu baris usulan. Periksa status efektif. Urutan slot sebelum usulan mengikuti jalur pemicu perubahan slot.
3. Pastikan `shortage = 0`, total tidak melampaui anggaran, jumlah bagian tepat memenuhi kebutuhan, dan hanya satu bagian jika pembagian dilarang. Hitung ulang total dari alokasi dan periksa persetujuan pemesan serta setiap penyedia berbeda pada **ID versi itu**.
4. Kunci akun pemesan `FOR NO KEY UPDATE` untuk mengurutkan pemakaian kunci lintas permintaan tanpa menghalangi pemeriksaan FK biasa. Periksa ulang kunci, `expires_at` dan `deadline` memakai waktu aktual setelah menunggu.
5. Tulis `orders` berstatus `active`. Per alokasi menurut ID slot, tambah `reserved` hanya bila hasilnya tidak melewati `capacity`, lalu buat reservasi dan tugas `assigned`. Tandai versi `confirmed`, kunci menurut ID dan batalkan versi aktif lain yang kekurangan kuota pada slot terkait, lalu tandai permintaan `confirmed`.

**Skenario yang dibedakan oleh transaksi** (lihat [test_planning.py](../apps/api/test_planning.py) untuk kasus integrasi, bukan laporan hasil uji):

| Kejadian | Hasil yang diharapkan |
| --- | --- |
| Dua konfirmasi untuk versi dan kunci yang sama oleh pemilik yang sama | Keduanya mendapat ID pesanan yang sama; kuota terpakai satu kali. |
| Pemilik memakai kunci yang sama untuk dua versi berbeda | Hanya satu pesanan memakai kunci itu; konflik `409` pada versi lain. Kunci berbeda tidak bisa menggandakan pesanan satu permintaan. |
| Dua permintaan masing-masing butuh 100 dari slot dengan sisa 100 | Satu berhasil, lainnya `409`. Versi yang tersisih tetap `invalid` walaupun kapasitas kemudian dilepas. |
| Dua permintaan masing-masing 50 dari sisa 100 | Setelah yang pertama, versi kedua masih layak bila syarat lain tetap terpenuhi. Gunakan kunci tersendiri. |
| Waktu habis saat menunggu kunci akun | `409`, tanpa pesanan atau pemakaian kuota baru. Nilai tersimpan versi masih dapat `active`. |
| Penulisan tugas kedua gagal | Seluruh konfirmasi batal, termasuk pesanan, reservasi, tugas pertama dan kenaikan `reserved`. |
| Dua perubahan jadwal bersamaan pada aset yang sama | Kunci aset mengurutkan pemeriksaan benturan. Penyuntingan setelah reservasi tidak boleh mengubah slot yang masih terpakai. |
| Login bersamaan dengan penggantian sandi | Penerbitan sesi memeriksa ulang hash akun dengan `FOR SHARE`; sesi sandi lama ikut dicabut atau gagal diterbitkan. |

## Tugas dan insiden

`locked_task` di [planning.py](../apps/api/planning.py) mengunci **pesanan lalu tugas**. Ini mengurutkan pembaruan beberapa tugas pada pesanan sama. Persetujuan dan penyelesaian insiden juga mengunci kasusnya. Selama ada insiden `open`, transisi biasa pada tugas itu ditolak.

| Tindakan | Pelaku | Dari | Menjadi |
| --- | --- | --- | --- |
| `submit` | Penyedia tugas | `assigned` atau `revision` | `submitted` |
| `revise` | Pemesan | `submitted` | `revision` |
| `accept` | Pemesan | `submitted` | `accepted` |

Pemesan atau penyedia tugas dapat membuka insiden selama tugas belum `accepted` atau `cancelled`. Pelaporan tidak otomatis menyetujui penyelesaian. Masing-masing pihak harus menyetujui sendiri; persetujuan ganda pada kasus terbuka tidak menambah baris. Hanya pemesan dapat menyelesaikan kasus `open` setelah keduanya setuju.

`resolve_incident` mengunci reservasi dan aset, lalu mengurangi `slots.reserved` hanya bila cukup. Kuota yang dilepas = `tasks.quantity` **saat ini** dikurangi `incidents.completed_quantity`. Tambahkan selisih itu ke `reservations.released`, perbarui tugas dan tandai kasus `resolved` dalam transaksi yang sama. Kasus yang sudah selesai tidak bisa melepas kuota dua kali.

| Contoh dari tugas awal 100 | Status dan jumlah tugas setelah penyelesaian | Pelepasan |
| --- | --- | --- |
| Selesai 100 | `submitted`, 100; masih perlu diterima | 0 |
| Selesai 40 | `submitted`, 40; masih perlu diterima | 60 |
| Selesai 0 | `cancelled`, jumlah tugas tetap 100, bukan nol | 100 |

`reservations.quantity` selalu menyimpan jumlah semula. Jika ada insiden berikutnya setelah tugas menyusut menjadi 40, perhitungan dimulai dari 40. Untuk tugas batal, gunakan status dan sisa reservasi, bukan `tasks.quantity` sebagai jumlah yang selesai.

**Pesanan menjadi `completed` hanya bila semua tugas `accepted` dan tidak ada reservasi dengan `released > 0`.** Menerima 40 dari 100 setelah pelepasan 60 tetap menyisakan pesanan `active`. Tidak ada pengalihan, reservasi pengganti, penyesuaian harga versi lama atau penutupan otomatis atas kekurangan tersebut.

## Batas integritas

- PostgreSQL membatasi nilai satu baris, keunikan dan keberadaan pihak yang dirujuk. FK terpisah tidak membuktikan bahwa aset, slot, profil dan penyedia cocok, pemesan berbeda dari penyedia, pemilik pesanan sesuai permintaan, atau penyetuju berhak. API menegakkan hubungan ini serta urutan perpindahan status.
- Tidak ada pemeriksaan skema isi `jsonb`, larangan umum menyunting versi lama lewat SQL, atau pemicu yang menjumlah ulang biaya dan kuota. Jangan menyunting `reserved`, `released`, keputusan atau status secara terpisah untuk memperbaiki data.
- Pembatasan baca diterapkan di API, bukan kebijakan keamanan per baris PostgreSQL. Pemesan dapat meninjau semua bagian dan keputusan versinya; penyedia hanya bagian dan keputusan sendiri, tanpa total dan anggaran pada tampilan usulan. Daftar peluang yang cocok memuat anggaran permintaan. Pesanan difilter sebelum agregasi tugas; rincian insiden hanya untuk kedua pihak tugas itu.

Contoh pemeriksaan baca-saja setelah pemulihan: cari slot yang nilai `reserved`-nya berbeda dari jumlah reservasi bersih. **Jangan** mengecualikan pesanan `completed`. Hasil kosong berarti kedua hitungan cocok, bukan bukti seluruh aturan bisnis terpenuhi.

```sql
SELECT s.id, s.reserved, COALESCE(SUM(r.quantity - r.released), 0) AS terhitung
FROM slots AS s
LEFT JOIN reservations AS r ON r.slot_id = s.id
GROUP BY s.id, s.reserved
HAVING s.reserved <> COALESCE(SUM(r.quantity - r.released), 0);
```

## Penghapusan dan retensi

- Keluar menghapus sesi saat ini. Mengganti sandi menghapus semua sesi akun itu. Sesi kedaluwarsa ditolak saat dibaca, bukan otomatis dihapus. Pembersihan sesi lama menjadi tanggung jawab operator.
- Pencabutan akses menghapus pasangan `asset_access`, bukan profil, slot, minat, reservasi atau tugas. Pemberian akses lagi tidak mengaktifkan kembali versi yang sudah ditutup. Penarikan minat menghapus satu baris `interests`, bukan riwayat alokasi dan keputusan.
- Satu-satunya `ON DELETE CASCADE` adalah dari `users` ke `sessions`. FK lain memakai bawaan `NO ACTION`; baris induk yang masih dirujuk dapat menghalangi penghapusan. Tidak tersedia operasi API untuk menghapus akun, riwayat usulan, pesanan atau insiden.
- Versi lama, keputusan terakhir per versi, catatan tawaran dan insiden tetap tersimpan. Tidak ada tabel peristiwa umum, tabel percakapan AI atau kebijakan penghapusan otomatis riwayat transaksi dalam migrasi ini. Jangan memasukkan data pribadi yang tidak diperlukan ke teks bebas.
- `./peluang backup` mengecualikan **isi** `public.sessions`, bukan hash sandi akun atau data transaksi. Lindungi arsip dan uji pemulihan pada basis data terpisah sesuai [panduan operator](../apps/api/README.md). Masa simpan data nyata dan cadangan perlu ditetapkan operator sebelum peluncuran publik; batas waktu sesi dan versi bukan kebijakan retensi.

## Riwayat perubahan

- 1.0 — 2026-12-18: Kamus skema 001–005 dan pencatatan migrasi, aturan alokasi, tawaran, konfirmasi, insiden serta retensi untuk mode B.
