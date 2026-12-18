import { Fragment, useRef, useState } from 'react';
import { useGSAP } from '@gsap/react';
import { gsap } from 'gsap';
import Script from 'next/script';
import { SymbolIcon } from './symbol';
import Kitchens from './kitchens';
import OrderPlanner from './order-planner';

const paths = {
  brand: 'M2 18V8l5 11H4a2 2 0 0 1-2-1ZM6 5h4l7 14h-4L6 5Zm8-2h3l6 12h-4L14 3Z',
  menu: 'M4 6h16M4 12h16M4 18h16', close: 'm6 6 12 12M6 18 18 6',
  dark: 'M20.5 14A9 9 0 0 1 10 3.5 9 9 0 1 0 20.5 14Z', system: 'M3 4h18v13H3zM12 17v3m-4 0h8',
  light: 'M16 12a4 4 0 1 1-8 0 4 4 0 1 1 8 0ZM12 2v2m0 16v2M2 12h2m16 0h2M5 5l1 1m12 12 1 1M5 19l1-1M18 6l1-1',
  food: 'M5 3v7m4-7v7M2 3v6q0 4 7 1M5 11v10m13 0V3q-6 4-4 12h4',
  print: 'M6 8V3h12v5m0 9h3V8H3v9h3M8 12h8v9H8zM17 11h1',
  bag: 'M4 7h16l1 14H3ZM8 10V6a4 4 0 0 1 8 0v4',
  shirt: 'M8 3a4 4 0 0 0 8 0l6 3-2 6-3-1v10H7V11l-3 1-2-6Z',
  cake: 'M3 21h18v-9H3ZM5 12V7h14v5M3 16q3 3 6 0 3 3 6 0 3 3 6 0M12 7V3',
  leaf: 'M4 18C0 8 10 4 21 3c0 12-5 20-17 15ZM2 22 15 9',
  pause: 'M9 5v14m6-14v14', play: 'm6 4 13 8-13 8Z',
};

export function Icon({ name }) {
  return <svg className="icon" viewBox="0 0 24 24" aria-hidden="true" fill={name === 'brand' ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d={paths[name]} /></svg>;
}

const sectors = [
  ['food', 'Katering'], ['shirt', 'Konveksi'], ['print', 'Percetakan'], ['cake', 'Toko roti'],
  ['bag', 'Suvenir'], ['leaf', 'Hasil tani'],
];

function Strip() {
  const [paused, setPaused] = useState(false);
  return <div className="strip"><div className="column">
    <div className="ticker"><div className="ticker-track" style={{ animationPlayState: paused ? 'paused' : undefined }}>
      {[0, 1].map(copy => <div key={copy} aria-hidden={copy === 1}>{sectors.map(([icon, name]) => <span key={name}><Icon name={icon} />{name}</span>)}</div>)}
    </div></div>
    <button onClick={() => setPaused(!paused)} aria-label={paused ? 'Gerakkan kategori' : 'Jeda kategori'}><Icon name={paused ? 'play' : 'pause'} /></button>
  </div></div>;
}

function OrderWord() {
  const word = useRef(null);
  useGSAP(() => {
    const media = gsap.matchMedia();
    media.add('(prefers-reduced-motion: no-preference)', () => {
      const el = word.current;
      const typing = gsap.timeline();
      for (const example of ['katering', 'suvenir', 'besar']) {
        for (let i = 1; i <= example.length; i++) {
          typing.call(() => { el.textContent = example.slice(0, i); }, null, '+=0.08');
        }
        if (example !== 'besar') {
          for (let i = example.length - 1; i >= 0; i--) {
            typing.call(() => { el.textContent = example.slice(0, i); }, null, i === example.length - 1 ? '+=0.85' : '+=0.045');
          }
        }
      }
      return () => { el.textContent = 'besar'; };
    });
    return () => media.revert();
  }, []);
  return <span className="order-word"><span ref={word} aria-hidden="true">besar</span><span className="sr-only">besar</span></span>;
}

const partners = [['Dapur Sari', 120], ['Dapur Melati', 100], ['Dapur Wangi', 80]];

// Only suggest explicit details locally. Keep the original for review, never infer dates or consent.
function suggestDraft(description) {
  const draft = { description };
  const quantity = description.match(/\b(\d{1,3}(?:\.\d{3})+|\d+)\s*(nasi kotak|snack box|kotak|porsi|potong|buah|pcs|paket|lembar|tas|kaus|kaos|kemeja|bungkus|box)\b/i);
  const region = description.match(/\b(?:di|ke|wilayah)\s+([\p{L} -]+?)(?=\s+(?:untuk|dengan|pada|tanggal|hari|senin|selasa|rabu|kamis|jumat|sabtu|minggu|anggaran|budget|besok|harga|maksimal|rp)\b|[,.;\d]|$)/iu);
  const price = description.match(/(?:\b(?:anggaran|budget|maksimal|maks)\s*:?\s*(?:rp\.?\s*)?|\brp\.?\s*)(\d+(?:\.\d{3})*(?:,\d+)?)\s*(juta|jt|ribu|rb)?\b(?![.,]\d)/i);
  const product = description.match(/\b(nasi kotak|snack rapat|snack box|katering|kemeja|kaos|kaus|tas|roti|suvenir)\b/i);
  if (product) draft.category = product[0];
  if (region && region[1].length <= 120) draft.region = region[1].trim();
  if (quantity) {
    const count = Number(quantity[1].replaceAll('.', ''));
    if (count > 0 && count <= 100000) draft.quantity = count;
    const noun = quantity[2].toLowerCase();
    if (/kotak|box/.test(noun)) draft.unit = 'kotak';
    else if (noun !== product?.[0].toLowerCase()) draft.unit = noun;
  }
  if (price && !/^\s*(?:per\b|\/)/i.test(description.slice(price.index + price[0].length))) {
    const multiplier = !price[2] ? 1 : /^j/i.test(price[2]) ? 1e6 : 1e3;
    const total = Number(price[1].replaceAll('.', '').replace(',', '.')) * multiplier;
    if (Number.isInteger(total) && total <= 1e11) draft.budget_idr = total;
  }
  return draft;
}

function Start({ navigate }) {
  const [business, setBusiness] = useState(false);
  const [text, setText] = useState('');
  function submit(event) {
    event.preventDefault();
    navigate('kebutuhan', text.trim() ? suggestDraft(text.trim()) : null);
    setText('');
  }
  return <div className="start-order">
    <div className="role-switch" role="group" aria-label="Tujuan saya">
      <button aria-pressed={!business} onClick={() => setBusiness(false)}><SymbolIcon name="pesanan" />Saya mau pesan</button>
      <button aria-pressed={business} onClick={() => setBusiness(true)}><SymbolIcon name="profil" />Saya punya usaha</button>
    </div>
    {business ? <div className="offer-start">
      <h2>Masih bisa menerima pesanan?</h2>
      <p>Temukan permintaan yang cocok dengan produk, wilayah, dan jadwal usahamu.</p>
      <div className="actions"><button className="button primary" onClick={() => navigate('peluang')}>Lihat peluang<SymbolIcon name="arrow" /></button>
        <button className="text-button" onClick={() => navigate('profil')}>Atur profil usaha</button></div>
    </div> : <form className="quick-request" onSubmit={submit}>
      <label htmlFor="brief">Apa yang kamu butuhkan?</label>
      <textarea id="brief" rows="2" value={text} maxLength={500} onChange={e => setText(e.target.value)} placeholder="300 nasi kotak untuk acara kampus di Bandung, anggaran Rp6.900.000" />
      <div><a className="text-button" href="#anggaran">Hitung anggaran</a>
        <button className="button primary">Susun draf<SymbolIcon name="arrow" /></button></div>
    </form>}
  </div>;
}

function Hero({ navigate }) {
  return <section className="hero column">
    <div className="hero-copy">
      <h1>
        <span>Pesanan <OrderWord />,</span>{' '}
        <span>digarap <a href="#cara-kerja" aria-describedby="split-explanation">bareng</a>.</span>
      </h1>
      <div className="hero-intro">
        <p>PeluangAI mempertemukan pemesan dengan usaha lokal. Tulis kebutuhanmu satu kali, lalu tinjau pembagian kerja dan biaya dari usaha yang berminat.</p>
        <p id="split-explanation">Setiap dapur mengambil bagian sesuai kemampuannya. Pesanan baru berjalan setelah semua pihak setuju.</p>
      </div>
      <Start navigate={navigate} />
    </div>
    <Kitchens partners={partners} />
  </section>;
}

// Lay out packs once. Changing the kitchen count only toggles each group.
const packs = partners.map(([, boxes], i) => {
  const offset = partners.slice(0, i).reduce((sum, [, n]) => sum + n / 10, 0);
  return Array.from({ length: boxes / 10 }, (_, j) => {
    const slot = offset + j;
    return <g key={j} transform={`translate(${slot % 10 * 50} ${Math.floor(slot / 10) * 49})`}>
      <path className="empty-pack" d="m4 20 19-8 22 8v10l-20 8-21-8Z" fill="none" strokeDasharray="4 4" />
      <use href="#lunch-pack" style={{ '--delay': `${j * 24}ms` }} />
    </g>;
  });
});

function KitchenCapacity() {
  const [count, setCount] = useState(2);
  const covered = partners.reduce((sum, [, boxes], index) => index < count ? sum + boxes : sum, 0);
  const missing = 300 - covered;
  return <div className="capacity">
    <h3 id="capacity-title">Berapa dapur yang ikut?</h3>
    <div className="kitchen-count" role="group" aria-labelledby="capacity-title">
      {partners.map(([name], i) => <button key={name} aria-pressed={count === i + 1} onClick={() => setCount(i + 1)}>{i + 1} dapur</button>)}
    </div>
    <svg className="lunch-boxes" viewBox="0 0 500 142" aria-hidden="true" stroke="var(--print)" strokeWidth="1.8" strokeLinejoin="round" strokeLinecap="round">
      <defs>
        <g id="lunch-pack">
          <path fill="var(--shade)" d="M4 15 23 9 45 15 44 30 25 38 5 30Z" />
          <path fill="var(--paperwall)" d="m5 17 20 7v14L5 30Z" />
          <path fill="currentColor" d="m3 13 20-8 23 8v6l-21 8-22-8Z" />
          <path fill="none" d="m3 13 22 8 21-8M25 21v6" />
          <path fill="var(--paperwall)" d="m11 10 22 8v16l5-2V16L16 8Z" />
          <path fill="var(--mint)" d="M24 13Q12 13 16 5q8 0 8 8 1-11 10-9-1 9-10 9Z" />
        </g>
      </defs>
      {partners.map(([name], i) => <g key={name} className="parcel-group" data-included={i < count}>{packs[i]}</g>)}
    </svg>
    <span className="parcel-key">Satu bungkusan mewakili 10 kotak.</span>
    <div role="status" aria-atomic="true">
      <strong>{covered} dari 300 kotak</strong>
      <p>{count === 1 ? 'Dapur Sari sanggup membuat 120 kotak.' : count === 2
        ? 'Dapur Sari membuat 120 kotak dan Dapur Melati 100 kotak.'
        : 'Dapur Wangi melengkapi pesanan dengan 80 kotak terakhir.'}{' '}
        {missing ? `Rani masih perlu mencari penyedia untuk ${missing} kotak lagi.` : 'Rani bisa meninjau biaya dan meminta persetujuan ketiga dapur.'}</p>
    </div>
  </div>;
}

function About() {
  return <section className="about column" id="tentang" aria-labelledby="about-heading">
    <h2 id="about-heading">Rani butuh 300 nasi&nbsp;kotak. Satu dapur hanya sanggup membuat 120.</h2>
    <KitchenCapacity />
    <div className="roles">
      <h3><SymbolIcon name="pesanan" />Kalau kamu pemesan</h3>
      <p>Izinkan beberapa dapur mengerjakan satu pesanan. Kamu cukup menentukan menu dan jadwal sekali, lalu memeriksa bagian tiap dapur dan total biaya sebelum setuju.</p>
      <h3><SymbolIcon name="profil" />Kalau kamu punya usaha</h3>
      <p>Tak perlu sanggup membuat 300 kotak sendiri. Cantumkan tarif dan jumlah yang bisa kamu kerjakan pada jam tersebut. Buka Peluang untuk melihat permintaan yang sesuai.</p>
      <a className="text-button" href="#pertanyaan">Pelajari syarat kerja sama<SymbolIcon name="arrow" /></a>
    </div>
  </section>;
}

const phases = [
  {
    title: 'Pemesan menulis kebutuhannya',
    detail: 'Tentukan produk, jumlah, wilayah, anggaran, dan jadwal. Pilih apakah pesanan boleh dibagi, lalu periksa dan terbitkan permintaan.',
    heading: 'Makan siang acara kampus',
    story: 'Rani butuh 300 nasi kotak di Bandung. Agar menunya seragam, ia meminta ayam bakar, tumis buncis, dan sambal terpisah dari setiap dapur.',
    rows: [['Menu', 'Nasi ayam bakar'], ['Jumlah', '300 kotak'], ['Anggaran', 'Rp6.900.000']],
    target: 'kebutuhan', action: 'Buat permintaan',
  },
  {
    title: 'Usaha yang cocok menyatakan minat',
    detail: 'Pemilik usaha melihat permintaan yang sesuai dengan produk, wilayah, dan jadwalnya. Menyatakan minat belum berarti menerima pesanan.',
    heading: 'Tiga dapur untuk 300 kotak',
    story: 'PeluangAI mencocokkan menu, wilayah, satuan, dan waktu pengerjaan. Dari dapur yang berminat, sistem mengutamakan tarif terendah dan membagi jumlah sesuai kapasitas yang tersedia.',
    rows: partners.map(([name, count]) => [name, `${count} kotak`]),
    target: 'peluang', action: 'Cari peluang',
  },
  {
    title: 'Semua pihak menyetujui pembagian',
    detail: 'Pemesan dan tiap usaha memeriksa bagian, biaya, dan waktu pengerjaan. Pemesan baru bisa mengonfirmasi setelah semuanya setuju.',
    heading: 'Biaya masih di bawah anggaran',
    story: 'Rani menyiapkan Rp6.900.000. Tarif ketiga dapur Rp22.000 per kotak. Setelah semua pihak setuju, Rani mengonfirmasi pesanan dan setiap dapur menerima tugasnya.',
    rows: [['Jumlah', '300 kotak'], ['Total biaya', 'Rp6.600.000'], ['Sisa anggaran', 'Rp300.000']],
    target: 'kolaborasi', action: 'Tinjau pembagian',
  },
  {
    title: 'Pemesan memeriksa hasilnya',
    detail: 'Setiap usaha menyerahkan bagiannya. Pemesan bisa menerima hasil atau meminta perbaikan. Pesanan selesai setelah semua bagian diterima.',
    heading: 'Tinggal 80 kotak lagi',
    story: 'Rani sudah menerima 120 kotak dari Dapur Sari dan 100 dari Dapur Melati. Setelah 80 kotak dari Dapur Wangi tiba, ia bisa memeriksa dan menerima bagian terakhir di menu Pesanan.',
    rows: [['Sudah diterima', '220 kotak'], ['Belum diterima', '80 kotak'], ['Status', 'Masih berjalan']],
    target: 'pesanan', action: 'Lihat pesanan',
  },
];

function Workflow({ navigate }) {
  const [step, setStep] = useState(0);
  function chooseStep(index, button) {
    setStep(index);
    // On narrow screens the old example collapses above the selected step.
    if (window.matchMedia('(width < 802px)').matches) {
      requestAnimationFrame(() => button.scrollIntoView({ block: 'start' }));
    }
  }
  return <section className="workflow" id="cara-kerja" aria-labelledby="workflow-title"><div className="column">
    <h2 id="workflow-title">Cara kerja PeluangAI</h2>
    <p>Ikuti pesanan Rani dari permintaan pertama sampai makan siang diterima. Pilih langkah untuk melihat rinciannya.</p>
    <div className="phases">
      {phases.map(({ title, detail, heading, story, rows, target, action }, i) => <Fragment key={target}>
        <button aria-pressed={step === i} onClick={event => chooseStep(i, event.currentTarget)}>
          <span className="phase-number">{i + 1}</span>
          <span><strong>{title}</strong><span>{detail}</span></span>
        </button>
        {step === i && <div className="receipt" role="status">
          <h3>{heading}</h3>
          <p>{story}</p>
          {i === 1 && <div className="share-bar" aria-hidden="true">{partners.map(([name, count]) => <span key={name} style={{flex:count}} />)}</div>}
          <dl>{rows.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>
          <button className="text-button" onClick={() => navigate(target)}>{action}<SymbolIcon name="arrow" /></button>
        </div>}
      </Fragment>)}
    </div>
  </div></section>;
}

const questions = {
  Pemesan: [
    ['Apa yang perlu saya siapkan sebelum memesan?', 'Tulis produk, spesifikasi, jumlah, satuan, wilayah, dan anggaran maksimal. Tentukan batas pemesanan, waktu pengerjaan dalam WIB, serta izin pembagian. Jika belum lengkap, simpan dulu sebagai draf.'],
    ['Haruskah pesanan dibagi ke beberapa usaha?', 'Tidak. Pilih “Tidak boleh dibagi” jika satu usaha harus menangani seluruh pesanan. Jika kamu mengizinkan pembagian, setiap usaha tetap harus memenuhi spesifikasi dan jadwal yang sama.'],
    ['Bagaimana kalau belum ada usaha yang cocok?', 'Tunggu usaha lain menyatakan minat atau periksa kembali spesifikasi, wilayah, dan jadwal. PeluangAI tidak mengubah syaratmu secara otomatis.'],
    ['Bagaimana kalau bisa menawar?', 'Di menu Pembagian, pemilik dapur bisa menurunkan harga untuk bagiannya. Jika 120 kotak ayam bakar turun dari Rp27.000 menjadi Rp26.000 per kotak, Rani hemat Rp120.000. Totalnya jadi Rp6.880.000, masih di bawah anggaran Rp6.900.000. Rani bisa membandingkan biayanya dengan AI. Semua pihak tetap harus menyetujui versi baru.'],
    ['Bagaimana kalau jumlahnya kurang atau biayanya terlalu tinggi?', 'Pesanan belum bisa dikonfirmasi. Lihat jumlah yang kurang atau selisih biaya di menu Pembagian. Jika ada penyedia baru yang berminat, hitung ulang dan minta semua pihak menyetujui rencana baru.'],
  ],
  'Pemilik usaha': [
    ['Dari mana asal peluang yang ditampilkan?', 'Peluang berasal dari permintaan anggota jaringan PeluangAI, bukan dari situs lain. Untuk masuk, gunakan akun yang diberikan pengelola jaringanmu.'],
    ['Kenapa permintaan di kota saya belum muncul?', 'Periksa juga produk, spesifikasi, satuan, dan jadwal di Profil usaha. Jika pengerjaan berlangsung pukul 08.00–11.00 WIB, jadwal yang baru dimulai pukul 09.00 tidak mencakup seluruh waktu yang diminta.'],
    ['Berapa banyak yang bisa saya ambil?', 'Isi kapasitas yang masih tersedia untuk jadwal itu. Kalau hanya sanggup membuat 80 dari 300 kotak, kamu tetap bisa ikut jika pemesan mengizinkan pembagian. Periksa jumlah yang ditawarkan sebelum menyetujui.'],
    ['Bisakah saya menarik minat?', 'Bisa. Sebelum pesanan dikonfirmasi, buka Peluang lalu pilih “Tarik minat”. Rencana pembagian yang aktif akan ditutup. Menyatakan minat saja belum membuat pesanan.'],
  ],
  Kesepakatan: [
    ['Berapa lama waktu untuk menyetujui pembagian?', 'Rencana berlaku paling lama 30 menit atau sampai batas pemesanan, mana yang lebih dulu. Jika rencana berubah, semua pihak perlu menyetujui versi terbaru sebelum pemesan bisa mengonfirmasi.'],
    ['Apakah pembayaran dilakukan di PeluangAI?', 'Tidak. PeluangAI menghitung biaya dan mencatat kesepakatan. Pemesan dan penyedia mengatur pembayaran di luar aplikasi.'],
    ['Bagaimana jika hasilnya tidak sesuai?', 'Buka Pesanan, pilih bagian yang sudah diserahkan, lalu pilih “Minta perbaikan”. Penyedia bisa menyerahkan ulang hasilnya. Bagian dari usaha lain yang sudah kamu terima tetap tercatat.'],
    ['Bagaimana jika usaha terkendala setelah konfirmasi?', 'Pilih “Catat insiden” pada tugas yang terdampak. Catat kendala, jumlah yang sudah selesai, dan usulan penyelesaian. Tugas ditunda sampai kedua pihak setuju dan pemesan menutup insiden. Pekerjaan tidak dialihkan otomatis.'],
  ],
};

function Questions() {
  const [topic, setTopic] = useState('Pemesan');
  return <section id="pertanyaan" className="questions column" aria-labelledby="questions-title">
    <div>
      <h2 id="questions-title">Pertanyaan umum</h2>
      <div className="topics" role="group" aria-label="Topik pertanyaan">
        {Object.keys(questions).map(name => <button key={name} aria-pressed={name === topic} aria-controls="answers" onClick={() => setTopic(name)}>
          {name}<SymbolIcon name="arrow" />
        </button>)}
      </div>
    </div>
    <div id="answers" role="region" aria-label={`Pertanyaan: ${topic}`}>
      {questions[topic].map(([question, answer]) => <details key={question}>
        <summary>{question}<SymbolIcon name="chevron" /></summary>
        <p>{answer}</p>
      </details>)}
    </div>
  </section>;
}

export function Landing({ visible, navigate }) {
  return <>
    <Script type="module" strategy="lazyOnload" src="/visual/homeGlobe.js" />
    {visible && <Hero navigate={navigate} />}
    <Strip />
    <About />
    <Workflow navigate={navigate} />
    {visible && <OrderPlanner navigate={navigate} />}
    <section className="ai-help column">
      <div className="local-map" data-card-art="" aria-hidden="true">
        <div data-home-globe="card" data-globe-lon="112" data-globe-no-alerts="" data-globe-places="-6.2,106.8,Jakarta,01,left;-5.14,119.41,Makassar,02" className="absolute inset-0" />
      </div>
      <div>
        <h2>Apa yang bisa dibantu AI?</h2>
        <p>Butuh 300 nasi kotak, tapi dapur langgananmu hanya sanggup membuat 180? Buka <strong>Tanya asisten</strong> untuk membahas cara membagi pesanan. Kamu bisa bertanya lagi tanpa mengulang ceritamu.</p>
        <p>Kalau sudah punya draf, pilih <strong>Periksa kebutuhan</strong>. Kamu bisa melihat rincian yang kurang atau mengecek kapasitas usaha yang berminat. Keputusan tetap di tanganmu dan penyedia.</p>
        <button className="button secondary" onClick={() => navigate('ai')}><SymbolIcon name="spark" />Buka Asisten AI</button>
      </div>
    </section>
    <Questions />
    <section className="network column" data-theme="dark">
      <div data-home-globe="" data-globe-no-alerts="" data-globe-lon="112" data-globe-places="-6.2,106.8,Jakarta,01,left;-7.25,112.75,Surabaya,02;-5.14,119.41,Makassar,03;3.59,98.67,Medan,04,left" className="absolute inset-0 touch-pan-y" role="img" aria-label="Ilustrasi jaringan usaha antarkota. Gunakan panah kiri dan kanan untuk memutar globe." tabIndex={0} />
      <div data-globe-column=""><div data-globe-copy="">
        <h2>Ada ruang untuk pesanan baru?</h2>
        <p>Lengkapi profil dan jadwal usahamu. Lihat permintaan yang sesuai, lalu pilih yang bisa kamu bantu.</p>
        <div className="actions"><button className="button primary" onClick={() => navigate('peluang')}>Cari peluang<SymbolIcon name="arrow" /></button><button className="text-button" onClick={() => navigate('profil')}>Atur profil usaha</button></div>
      </div></div>
    </section>
  </>;
}
