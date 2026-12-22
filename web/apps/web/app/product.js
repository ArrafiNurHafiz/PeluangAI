'use client';

import { useEffect, useRef, useState } from 'react';
import { message, request, useAccount } from './session';
import { EmptyState, SymbolIcon } from './symbol';

const fields = { category: 'Produk atau layanan', region: 'Wilayah', specification: 'Spesifikasi', unit: 'Satuan', quantity: 'Jumlah', budget_idr: 'Anggaran maksimal (Rp)', starts_at: 'Mulai (WIB)', ends_at: 'Selesai (WIB)', deadline: 'Batas pemesanan (WIB)', splittable: 'Izin pembagian' };
const localTime = value => value ? new Date(new Date(value).getTime() + 7 * 3600000).toISOString().slice(0, 16) : '';
const isoTime = value => value ? `${value}:00+07:00` : null;
const dateFormat = new Intl.DateTimeFormat('id-ID', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Jakarta' });
function Time({ value }) {
  return value ? <time dateTime={value}>{dateFormat.format(new Date(value))} WIB</time> : 'Belum diisi';
}
const money = value => value == null ? 'Belum diisi' : `Rp${Number(value).toLocaleString('id-ID')}`;
const statusText = value => ({ draft: 'Draf', published: 'Diterbitkan', active: 'Aktif', invalid: 'Tidak berlaku', confirmed: 'Dikonfirmasi', assigned: 'Ditugaskan', revision: 'Perlu perbaikan', submitted: 'Diserahkan', accepted: 'Diterima', cancelled: 'Dibatalkan', completed: 'Selesai', open: 'Terbuka', resolved: 'Selesai' }[value] || value);

function useData(loader, dependencies, enabled = true) {
  const { user, status, refresh } = useAccount();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const generation = useRef(0);
  async function load() {
    const current = ++generation.current;
    setLoading(true); setError('');
    try { const result = await loader(); if (current === generation.current) setData({ username: user.username, value: result }); }
    catch (err) { if (current === generation.current) { setData(null); setError(message(err, 'Data tidak dapat dimuat. Periksa koneksi dan coba lagi.')); if (err.status === 401) refresh(); } }
    finally { if (current === generation.current) setLoading(false); }
  }
  useEffect(() => {
    setData(null);
    if (enabled && user && status === 'ready') load();
    return () => { generation.current++; };
  }, [user, status, enabled, ...dependencies]);
  if (!enabled) return { user, status };
  return { user, status, data: user && status === 'ready' && data?.username === user.username ? data.value : null, loading, error, load };
}
function State({ state }) {
  if (state.status === 'loading') return <p role="status">Memeriksa sesi…</p>;
  if (state.status === 'error') return <p role="alert">Sesi tidak dapat diperiksa. Coba lagi melalui halaman akun.</p>;
  if (!state.user) return <p>Masuk melalui halaman akun untuk melanjutkan.</p>;
  return <>
    {state.loading && <p role="status">Memuat data…</p>}
    {state.error && <p className="form-error" role="alert">{state.error} <button className="text-button" onClick={state.load}>Coba lagi</button></p>}
  </>;
}
function Feedback({ error, success }) {
  if (error) return <p className="form-error" role="alert">{error}</p>;
  return success && <p className="success" role="status">{success}</p>;
}

function ProductPage({ title, description, state, action, children }) {
  return <section className="content product-page">
    <div className="section-head">
      <div>
        <h1>{title}</h1>
        <p className="lead">{description}</p>
      </div>
      {state.data && <button className="text-button refresh" disabled={state.loading} onClick={state.load}>
        <SymbolIcon name="reload" />Perbarui data
      </button>}
    </div>
    <State state={state} />
    {action && <Feedback {...action} />}
    {children}
  </section>;
}

const statusTone = {
  active: 'good', published: 'good', confirmed: 'good', accepted: 'good', completed: 'good', resolved: 'good',
  revision: 'warn', open: 'warn', invalid: 'error', cancelled: 'error', expired: 'error',
};

function Status({ value }) {
  return <span className="status-tag" data-tone={statusTone[value]}>
    Status: {value === 'expired' ? 'Kedaluwarsa' : statusText(value)}
  </span>;
}

function Fact({ label, children }) {
  return <div><dt>{label}</dt><dd>{children}</dd></div>;
}

function Schedule({ item }) {
  return <>
    <Fact label="Mulai"><Time value={item.starts_at} /></Fact>
    <Fact label="Selesai"><Time value={item.ends_at} /></Fact>
  </>;
}

function RequestDetails({ item }) {
  return <>
    <div className="product-heading">
      <div className="product-intro">
        <h2>{item.category || `Draf #${item.id}`}</h2>
        <p className="product-meta">
          <span><SymbolIcon name="location" />{item.region || 'Wilayah belum diisi'}</span>
          {item.category && <span>Kebutuhan #{item.id}</span>}
        </p>
      </div>
      <Status value={item.status} />
    </div>
    <p className="product-spec">{item.specification || 'Spesifikasi belum diisi'}</p>
    <dl className="product-facts product-thirds">
      <Fact label="Jumlah">{item.quantity ?? 'Belum diisi'} {item.unit}</Fact>
      <Fact label="Anggaran maksimal">{money(item.budget_idr)}</Fact>
      <Fact label="Pengerjaan">{item.splittable == null ? 'Belum dipilih' : item.splittable ? 'Boleh dibagi' : 'Satu penyedia'}</Fact>
      <Schedule item={item} />
      <Fact label="Batas pemesanan"><Time value={item.deadline} /></Fact>
    </dl>
  </>;
}

function useAction() {
  const [busy, setBusy] = useState(false), [error, setError] = useState(''), [success, setSuccess] = useState('');
  const { refresh } = useAccount();
  async function run(fn, text) {
    setBusy(true); setError(''); setSuccess('');
    try {
      const result = await fn();
      setSuccess(text);
      return result;
    } catch (err) {
      if (err.status === 401) await refresh();
      else setError(message(err, 'Tindakan gagal. Periksa koneksi dan coba lagi.'));
    } finally { setBusy(false); }
  }
  return { busy, error, success, run };
}

export function AccessPage({ assetsVersion }) {
  const { user } = useAccount();
  const state = useData(async () => { if (!user?.is_admin) return null; const [access, assets, users] = await Promise.all([request('/asset-access'), request('/assets'), request('/admin/users')]); return { access, assets, users }; }, [assetsVersion]), action = useAction();
  const [asset, setAsset] = useState(''), [userId, setUserId] = useState('');
  if (!state.user?.is_admin) return null;
  async function change(event, method) { event.preventDefault(); await action.run(async () => { await request(`/assets/${Number(asset)}/access/${Number(userId)}`, {}, method); await state.load(); }, method === 'PUT' ? 'Hak akses diberikan.' : 'Hak akses dicabut.'); }
  return <section className="content product-page product-access">
    <div className="product-item product-record">
      <div className="product-intro">
        <h2>Hak akses aset</h2>
        <p>Berikan akses agar anggota bisa menawarkan layanan dan mengatur jadwal untuk aset ini.</p>
      </div>
      <State state={state} />
      {state.data && !state.data.assets.length && <p className="product-note">Tambahkan aset terlebih dahulu untuk mengatur akses anggota.</p>}
      {state.data?.assets.length > 0 && <div className="product-workbench">
        <form className="account-form" onSubmit={event => change(event, 'PUT')}>
          <div className="fields">
            <label>Aset
              <select required value={asset} onChange={e => setAsset(e.target.value)}>
                <option value="">Pilih aset</option>
                {state.data.assets.map(a => <option key={a.id} value={a.id}>{a.name}</option>)}
              </select>
            </label>
            <label>Pengguna
              <select required value={userId} onChange={e => setUserId(e.target.value)}>
                <option value="">Pilih pengguna</option>
                {state.data.users.map(u => <option key={u.id} value={u.id}>{u.username}</option>)}
              </select>
            </label>
          </div>
          <Feedback {...action} />
          <div className="actions">
            <button className="button primary" disabled={action.busy}>Berikan akses</button>
            <button className="button secondary" type="button" disabled={action.busy || !asset || !userId} onClick={event => change(event, 'DELETE')}>Cabut akses</button>
          </div>
        </form>
        <div className="product-intro">
          <h3>Anggota dengan akses</h3>
          {state.data.access.length ? <ul className="asset-list product-permissions" aria-label="Hak akses aktif">
            {state.data.access.map(row => <li key={`${row.asset_id}-${row.user_id}`}>
              <strong>{state.data.assets.find(a => a.id === row.asset_id)?.name || `Aset #${row.asset_id}`}</strong>
              <span><SymbolIcon name="akun" />{state.data.users.find(u => u.id === row.user_id)?.username || `Pengguna #${row.user_id}`}</span>
            </li>)}
          </ul> : <p className="product-note">Belum ada hak akses.</p>}
        </div>
      </div>}
    </div>
  </section>;
}

const fieldHints = {
  category: 'Nasi kotak',
  region: 'Bandung',
  specification: 'Ayam bakar, tumis buncis, sambal terpisah',
  unit: 'kotak',
};

function ProfileForm({ profile, assets, onSaved }) {
  const [values, setValues] = useState({ asset_id: profile?.asset_id || '', category: profile?.category || '', region: profile?.region || '', specification: profile?.specification || '', rate_idr: profile?.rate_idr ?? '' });
  const action = useAction();
  async function submit(event) {
    event.preventDefault();
    const { asset_id, ...rest } = values;
    const payload = { category: rest.category.trim() || null, region: rest.region.trim() || null, specification: rest.specification.trim() || null, rate_idr: rest.rate_idr === '' ? null : Number(rest.rate_idr) };
    await action.run(async () => {
      await request(profile ? `/profiles/${profile.id}` : '/profiles', profile ? payload : { ...payload, asset_id: Number(asset_id) }, profile ? 'PATCH' : 'POST');
      if (!profile) setValues({ asset_id: '', category: '', region: '', specification: '', rate_idr: '' });
      await onSaved();
    }, 'Profil disimpan.');
  }
  const asset = assets.find(a => a.id === Number(values.asset_id));
  return <form className="preview-form account-form product-editor" onSubmit={submit}>
    <div className="product-intro">
      <h2>{profile ? `Ubah profil #${profile.id}` : 'Tambah profil'}</h2>
      {profile && asset && <p className="product-meta"><span><SymbolIcon name="aset" />{asset.name} ({asset.unit})</span></p>}
      {!profile && <p>Mulai dengan memilih aset. Lengkapi profil sekarang atau simpan dulu sebagai draf.</p>}
    </div>
    <div className="fields">
      {!profile && <label className="wide">Aset
        <select required value={values.asset_id} onChange={e => setValues({ ...values, asset_id: e.target.value })}>
          <option value="">Pilih aset</option>
          {assets.map(a => <option key={a.id} value={a.id}>{a.name} ({a.unit})</option>)}
        </select>
      </label>}
      {['category', 'region'].map(key =>
        <label key={key}>{fields[key]}
          <input maxLength={120} placeholder={fieldHints[key]} value={values[key]} onChange={e => setValues({ ...values, [key]: e.target.value })} />
        </label>
      )}
      <label className="wide">{fields.specification}
        <textarea rows="2" maxLength={4000} placeholder={fieldHints.specification} value={values.specification}
          onChange={e => setValues({ ...values, specification: e.target.value })} />
      </label>
      <label className="wide">Tarif per satuan (Rp)
        <input type="number" inputMode="numeric" min="0" max="100000000000" value={values.rate_idr}
          onChange={e => setValues({ ...values, rate_idr: e.target.value })} />
      </label>
      {asset && values.rate_idr !== '' && <p className="product-note wide">{money(values.rate_idr)} per {asset.unit}</p>}
    </div>
    <Feedback {...action} />
    <button className="button primary" disabled={action.busy}>{action.busy ? 'Menyimpan…' : 'Simpan profil'}</button>
  </form>;
}
function Slots({ asset }) {
  const state = useData(() => request(`/slots?asset_id=${asset.id}`), [asset]);
  const action = useAction();
  const [editing, setEditing] = useState(null), [start, setStart] = useState(''), [end, setEnd] = useState(''), [capacity, setCapacity] = useState('');
  function edit(slot) { setEditing(slot.id); setStart(localTime(slot.starts_at)); setEnd(localTime(slot.ends_at)); setCapacity(String(slot.capacity)); }
  async function submit(e) { e.preventDefault(); const payload = { starts_at: isoTime(start), ends_at: isoTime(end), capacity: Number(capacity) }; await action.run(async () => { await request(editing ? `/slots/${editing}` : '/slots', editing ? payload : { ...payload, asset_id: asset.id }, editing ? 'PATCH' : 'POST'); setEditing(null); setStart(''); setEnd(''); setCapacity(''); await state.load(); }, 'Slot disimpan.'); }
  return <section className="product-item product-record">
    <div className="product-intro">
      <h2>Slot {asset.name}</h2>
      <p>Tentukan berapa {asset.unit} yang bisa Anda kerjakan selama jam ini. Jadwal untuk aset yang sama tidak boleh bertumpuk.</p>
    </div>
    <State state={state} />
    {state.data && <>
      {state.data.length ? <ul className="asset-list product-slots">
        {state.data.map(slot => <li key={slot.id}>
          <div>
            <strong><Time value={slot.starts_at} /> – <Time value={slot.ends_at} /></strong>
            <p className="product-note">Terpesan {slot.reserved} dari {slot.capacity} {asset.unit}</p>
            <progress aria-label="Kapasitas terpesan" max={slot.capacity} value={slot.reserved} />
          </div>
          <button className="text-button" disabled={slot.reserved > 0} onClick={() => edit(slot)}>Ubah</button>
        </li>)}
      </ul> : <p className="product-note">Belum ada slot. Tambahkan jadwal pertama Anda di bawah ini.</p>}
      {state.data.some(s => s.reserved > 0) && <p className="product-note">Slot yang sudah terpesan tidak bisa diubah.</p>}
      <form className="account-form product-editor product-toolbar" onSubmit={submit}>
        <h3><SymbolIcon name="calendar" />{editing ? `Ubah slot #${editing}` : 'Tambah slot'}</h3>
        <div className="fields">
          <label>Mulai (WIB)<input type="datetime-local" required value={start} onChange={e => setStart(e.target.value)} /></label>
          <label>Selesai (WIB)<input type="datetime-local" required value={end} onChange={e => setEnd(e.target.value)} /></label>
          <label className="wide">Kapasitas ({asset.unit})<input type="number" inputMode="numeric" min="1" max="100000" required value={capacity} onChange={e => setCapacity(e.target.value)} /></label>
        </div>
        <Feedback {...action} />
        <div className="actions">
          <button className="button primary" disabled={action.busy}>Simpan slot</button>
          {editing && <button className="button secondary" type="button" onClick={() => { setEditing(null); setStart(''); setEnd(''); setCapacity(''); }}>Batal ubah</button>}
        </div>
      </form>
    </>}
  </section>;
}
export function ProfilesPage() {
  const state = useData(async () => { const [profiles, assets, access] = await Promise.all([request('/profiles'), request('/assets'), request('/asset-access')]); return { profiles, assets: assets.filter(a => access.some(x => x.asset_id === a.id)) }; }, []);
  return <ProductPage title="Profil dan slot usaha" state={state}
    description="Isi profil dan jadwal agar Anda bisa menemukan permintaan yang sesuai.">
    {state.data && <>
      {!state.data.assets.length && <EmptyState name="profil" title="Belum ada akses aset."
        description={state.user.is_admin ? 'Berikan akses ke akun Anda untuk menambahkan profil dan slot.' : 'Minta administrator memberikan akses sebelum Anda menambahkan profil dan slot.'}>
        <a className="button secondary" href="#aset">Lihat aset bersama<SymbolIcon name="arrow" /></a>
      </EmptyState>}
      {(state.data.assets.length > 0 || state.data.profiles.length > 0) && <div className="product-workbench">
        <div className="product-stack">
          <div className="product-intro">
            <h2 className="product-step"><span>1</span> Apa yang Anda tawarkan?</h2>
            <p>Produk, wilayah, spesifikasi dan satuan harus sama dengan yang dicari pemesan.</p>
          </div>
          {state.data.profiles.map(p => <ProfileForm key={p.id} profile={p} assets={state.data.assets} onSaved={state.load} />)}
          {state.data.assets.length > 0 && <ProfileForm assets={state.data.assets} onSaved={state.load} />}
        </div>
        {state.data.assets.length > 0 && <div className="product-stack">
          <div className="product-intro">
            <h2 className="product-step"><span>2</span> Kapan Anda tersedia?</h2>
            <p>Pilih slot yang mencakup seluruh waktu pengerjaan. Semua jadwal mengikuti WIB.</p>
          </div>
          {state.data.assets.map(a => <Slots key={a.id} asset={a} />)}
          <a href="#peluang" className="button primary">Lihat peluang<SymbolIcon name="arrow" /></a>
        </div>}
      </div>}
      {state.data.assets.length > 0 && <p className="product-note">Penghapusan profil dan slot belum tersedia.</p>}
    </>}
  </ProductPage>;
}

function requestValues(item) {
  return Object.fromEntries(Object.keys(fields).map(key => [key,
    key.endsWith('_at') || key === 'deadline' ? localTime(item?.[key]) : item?.[key] ?? '',
  ]));
}

function RequestForm({ editing, onEdit, prefill, onPrefillUsed, onSaved, firstField }) {
  const [draft, setDraft] = useState(() => requestValues(prefill));
  const [source, setSource] = useState(prefill);
  const consumed = useRef(false);
  const action = useAction();
  const item = editing?.item;
  const values = editing?.values ?? draft;

  useEffect(() => {
    if (item) firstField.current.focus();
    else if (source && !consumed.current) {
      consumed.current = true;
      firstField.current.focus();
      onPrefillUsed?.();
    }
  }, [item, source, firstField, onPrefillUsed]);

  async function submit(e) {
    e.preventDefault();
    const payload = Object.fromEntries(Object.entries(values).map(([key, value]) => {
      if (value === '') return [key, null];
      if (['starts_at', 'ends_at', 'deadline'].includes(key)) return [key, isoTime(value)];
      if (['quantity', 'budget_idr'].includes(key)) return [key, Number(value)];
      if (key === 'splittable') return [key, String(value) === 'true'];
      return [key, value.trim() || null];
    }));
    await action.run(async () => {
      const saved = await request(item ? `/requests/${item.id}` : '/requests', payload, item ? 'PUT' : 'POST');
      if (!item) {
        setDraft(requestValues());
        setSource(null);
      }
      await onSaved(saved);
    }, '');
  }
  function control(key) {
    return {
      value: String(values[key]), disabled: action.busy, placeholder: fieldHints[key],
      onChange: e => {
        const next = { ...values, [key]: e.target.value };
        if (editing) onEdit({ item, values: next });
        else setDraft(next);
      },
    };
  }
  const published = item?.status === 'published';
  return <form className="preview-form account-form product-draft" onSubmit={submit}>
    <div className="product-intro">
      <h2>{item ? `Ubah ${published ? 'kebutuhan' : 'draf'} #${item.id}` : 'Buat draf kebutuhan'}</h2>
      {published ? <p className="product-warning">Jika Anda mengubah rincian, rencana aktif akan ditutup. Hitung ulang dan minta persetujuan semua pihak untuk versi baru.</p>
        : !item && source ? <p>Periksa hasil pengisian di bawah ini dan lengkapi jadwalnya. Hanya isi formulir yang akan disimpan.</p>
        : <p>Belum tahu semua rinciannya? Simpan dulu. Penyedia baru bisa melihatnya setelah Anda terbitkan.</p>}
    </div>
    {!item && source?.description && <div className="product-source">
      <strong>Teks asli Anda</strong>
      <blockquote>{source.description}</blockquote>
    </div>}
    <div className="product-workbench product-groups">
      <div className="product-editor">
        <h3 className="product-step"><span>1</span> Apa yang Anda butuhkan?</h3>
        <div className="fields">
          <label>{fields.category}<input ref={firstField} maxLength={120} {...control('category')} /></label>
          <label>{fields.region}<input maxLength={120} {...control('region')} /></label>
          <label className="wide">{fields.specification}<textarea rows="2" maxLength={4000} {...control('specification')} /></label>
          <label>{fields.quantity}<input type="number" inputMode="numeric" min="1" max="100000" {...control('quantity')} /></label>
          <label>{fields.unit}<input maxLength={40} {...control('unit')} /></label>
          <label className="wide">{fields.budget_idr}<input type="number" inputMode="numeric" min="0" max="100000000000" {...control('budget_idr')} /></label>
          {values.budget_idr !== '' && <p className="product-note wide">Total anggaran: {money(values.budget_idr)}</p>}
        </div>
      </div>
      <div className="product-editor">
        <h3 className="product-step"><span>2</span> Jadwal dan pembagian</h3>
        <div className="fields">
          <label>{fields.starts_at}<input type="datetime-local" {...control('starts_at')} /></label>
          <label>{fields.ends_at}<input type="datetime-local" {...control('ends_at')} /></label>
          <label className="wide">{fields.deadline}<input type="datetime-local" aria-describedby="deadline-note" {...control('deadline')} /></label>
          <p className="product-note wide" id="deadline-note">Batas pemesanan harus di masa depan, paling lambat saat pengerjaan dimulai.</p>
          <label className="wide">{fields.splittable}
            <select aria-describedby="split-note" {...control('splittable')}>
              <option value="">Belum dipilih</option>
              <option value="true">Boleh dibagi</option>
              <option value="false">Tidak boleh dibagi</option>
            </select>
          </label>
          <p className="product-note wide" id="split-note">Izinkan pembagian jika beberapa penyedia boleh mengerjakan satu pesanan bersama.</p>
        </div>
      </div>
    </div>
    <Feedback {...action} />
    <div className="actions">
      <button className="button primary" disabled={action.busy}>{action.busy ? 'Menyimpan…' : published ? 'Simpan perubahan kebutuhan' : 'Simpan draf'}</button>
      {item && <button type="button" className="button secondary" disabled={action.busy} onClick={() => onEdit(null)}>Batal ubah</button>}
      {!published && <p className="product-note product-hint"><SymbolIcon name="spark" />Setelah menyimpan, pilih “Minta bantuan AI” untuk memeriksa draf.</p>}
    </div>
  </form>;
}

const starters = [
  'Bagaimana membagi pesanan kalau satu dapur tidak sanggup?',
  'Bagaimana menentukan anggaran per kotak?',
  'Mengapa usaha saya belum mendapat peluang?',
];

function Conversation() {
  const { refresh } = useAccount();
  const [text, setText] = useState('');
  const [turns, setTurns] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const context = useRef(null);
  const input = useRef(null);
  const log = useRef(null);

  useEffect(() => {
    const list = log.current;
    if (list.lastElementChild) list.scrollTop = list.lastElementChild.offsetTop;
  }, [turns, busy]);

  function reset() {
    context.current = null;
    setTurns([]);
    setError('');
    setText('');
    input.current.focus();
  }

  async function send(event) {
    event.preventDefault();
    const question = text.trim();
    if (!question || busy) return;
    setBusy(true);
    setError('');
    try {
      const result = await request('/agent/chat', { message: question, context: context.current });
      if (result.status === 'unavailable') {
        setError(result.answer);
        return;
      }
      if (result.status === 'ok') context.current = result.context;
      setTurns(previous => [...previous, { question, answer: result.answer }]);
      setText('');
    } catch (err) {
      if (err.status === 401) refresh();
      setError(err.status === 409 ? 'Sesi obrolan berakhir. Pilih Percakapan baru untuk memulai lagi.'
        : message(err, 'Pesan belum terkirim. Periksa koneksi dan kirim ulang.'));
    } finally {
      setBusy(false);
    }
  }

  return <section className="product-item product-record conversation" aria-label="Percakapan dengan asisten">
    <div className="product-heading">
      <h2>{turns.length || busy ? 'Percakapan Anda' : 'Apa yang ingin Anda bahas?'}</h2>
      {(turns.length > 0 || error) && <button className="text-button" disabled={busy} onClick={reset}>
        <SymbolIcon name="plus" />Percakapan baru
      </button>}
    </div>
    {!turns.length && !busy && <div className="chat-starters">
      {starters.map(question => <button key={question} onClick={() => {
        setText(question); setError(''); input.current.focus();
      }}>{question}<SymbolIcon name="arrow" /></button>)}
    </div>}
    <div className="chat-log" ref={log} role="log" aria-label="Riwayat percakapan" tabIndex={0}>
      {turns.map(({ question, answer }, index) => <div key={index}>
        <p className="chat-question"><span className="sr-only">Anda: </span>{question}</p>
        <h3><SymbolIcon name="spark" />Asisten PeluangAI</h3>
        <p>{answer}</p>
      </div>)}
      {busy && <div>
        <p className="chat-question">{text.trim()}</p>
        <p className="product-hint"><SymbolIcon name="spark" />Menyiapkan jawaban…</p>
      </div>}
    </div>
    <form className="account-form" onSubmit={send}>
      <label>Pesan Anda
        <textarea ref={input} rows={2} maxLength={1000} required readOnly={busy} value={text}
          aria-describedby="chat-privacy" placeholder="Ceritakan rencana pesanan atau kendala usaha Anda…"
          onChange={event => { setText(event.target.value); setError(''); }}
          onKeyDown={event => {
            if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
              event.preventDefault();
              event.currentTarget.form.requestSubmit();
            }
          }} />
      </label>
      <Feedback error={error} />
      <div className="product-heading">
        <p className="product-note" id="chat-privacy">Pesan diproses oleh DeepSeek lewat 9Router. Jangan kirim kontak atau data pribadi.</p>
        <button className="button primary" disabled={busy || !text.trim()}>
          {busy ? 'Mengirim…' : error ? 'Kirim ulang' : 'Kirim'}<SymbolIcon name="arrow" />
        </button>
      </div>
    </form>
  </section>;
}

export function AssistantPage({ requestId = '' }) {
  const [chat, setChat] = useState(!requestId);
  const state = useData(async () => {
    const items = await request('/requests');
    return items.filter(item => item.status === 'draft' || item.status === 'published');
  }, [], !chat);
  const [selected, setSelected] = useState(requestId);
  const items = state.data;
  const item = items?.find(row => String(row.id) === selected)
    ?? items?.find(row => row.status === 'published') ?? items?.[0];
  return <ProductPage title="Asisten AI" state={state}
    description={chat ? 'Tanyakan cara memesan, membagi pekerjaan, atau menawarkan kapasitas usaha di PeluangAI. Obrolan ini tidak membuka atau mengubah pesanan Anda.'
      : 'Pilih kebutuhan Anda untuk memeriksa draf atau mencari penyedia yang berminat.'}>
    <div className="product-choices" role="group" aria-label="Layanan asisten">
      <button aria-pressed={chat} onClick={() => setChat(true)}>Tanya asisten</button>
      <button aria-pressed={!chat} onClick={() => setChat(false)}>Periksa kebutuhan</button>
    </div>
    <div hidden={!chat}><Conversation /></div>
    {!chat && items?.length === 0 && <EmptyState name="kebutuhan" title="Belum ada kebutuhan untuk dianalisis"
      description="Asisten hanya bisa memeriksa draf atau kebutuhan yang Anda terbitkan sendiri. Jika Anda penyedia, lihat permintaan yang cocok di Peluang.">
      <div className="actions">
        <a className="button primary" href="#kebutuhan"><SymbolIcon name="plus" />Buat kebutuhan</a>
        <a className="button secondary" href="#peluang">Lihat peluang</a>
      </div>
    </EmptyState>}
    {!chat && item && <section className="product-item product-record assistant-panel">
      <div className="assistant-brief">
        <label>Pilih kebutuhan
          <select value={item.id} onChange={event => setSelected(event.target.value)}>
            {items.map(row => <option key={row.id} value={row.id}>
              #{row.id} · {row.category || 'Tanpa nama'}{row.quantity && ` · ${row.quantity} ${row.unit || ''}`}
            </option>)}
          </select>
        </label>
        <RequestDetails item={item} />
      </div>
      <div className="assistant-guide">
        <div className="product-intro">
          <SymbolIcon name="spark" />
          <h2>{item.status === 'draft' ? 'Sudah siap terbit?' : 'Siapa yang bisa membantu?'}</h2>
          <p>{item.status === 'draft'
            ? 'Asisten akan menunjukkan informasi yang perlu Anda lengkapi sebelum menerbitkan kebutuhan.'
            : 'Asisten akan memeriksa slot dari penyedia yang berminat, termasuk kapasitas dan tarifnya.'}</p>
        </div>
        {!state.loading && <RequestActions key={item.id} item={item} dedicated />}
      </div>
    </section>}
  </ProductPage>;
}

function RequestActions({ item, dedicated = false, children }) {
  const [result, setResult] = useState(null), action = useAction();
  async function ask() {
    setResult(null);
    const response = await action.run(() => request('/agent/turn', { request_id: item.id }), '');
    if (response) setResult(response);
  }
  return <>
    <div className={dedicated ? 'actions' : 'actions product-toolbar'}>
      {children}
      <button className={dedicated ? 'button primary' : 'text-button product-assist'} disabled={action.busy} onClick={ask}>
        <SymbolIcon name="spark" />
        {action.busy ? 'Meminta bantuan…' : action.error || result?.can_retry ? 'Coba lagi'
          : !dedicated ? 'Minta bantuan AI' : result ? 'Analisis ulang' : 'Analisis kebutuhan'}
      </button>
      {dedicated && <span className="product-note">DeepSeek lewat 9Router membantu mengurutkan pertanyaan. PeluangAI menghitung kapasitas dan biaya dari penawaran yang masuk.</span>}
    </div>
    <Feedback {...action} />
    {result && <div className={result.status === 'ok' ? 'assistant-result' : 'notice assistant-result'} role="status">
      <strong>{result.status === 'ok' ? 'Tanggapan AI' : 'Bantuan AI tidak tersedia'}</strong>
      <p>{result.explanation}</p>
      {result.questions?.length > 0 && <ul>{result.questions.map((q, i) => <li key={i}>{q}</li>)}</ul>}
      {result.candidates.length > 0 && <div className="product-ledger">
        <div>
          <h3>{result.candidates.length} slot yang cocok</h3>
          <ul>{result.candidates.map(c => <li key={`${c.slot_id}-${c.provider_id}-${c.profile_id}`}>
            <span>Penyedia #{c.provider_id}<small>Slot #{c.slot_id}</small></span>
            <strong>{c.capacity} {item.unit} tersedia<small>{money(c.rate_idr)} per {item.unit}</small></strong>
          </li>)}</ul>
        </div>
      </div>}
      {dedicated && (result.candidates.length || result.proposal_id
        ? <a className="text-button" href={`#kolaborasi/${item.id}`}>Tinjau pembagian<SymbolIcon name="arrow" /></a>
        : <a className="text-button" href={`#kebutuhan/${item.id}`}>Buka kebutuhan<SymbolIcon name="arrow" /></a>)}
    </div>}
  </>;
}
export function RequestsPage({ requestId, prefill, onPrefillUsed }) {
  const state = useData(() => request('/requests'), []), action = useAction();
  const [editing, setEditing] = useState(null);
  const [savedId, setSavedId] = useState(null);
  const [publishing, setPublishing] = useState(null);
  const list = useRef(null), firstField = useRef(null);
  const opened = useRef(false);
  useEffect(() => {
    if (!requestId || !state.data || opened.current) return;
    opened.current = true;
    const item = state.data.find(row => String(row.id) === requestId);
    if (item?.status === 'draft') setEditing({ item, values: requestValues(item) });
    else document.getElementById(`request-${requestId}`)?.focus();
  }, [state.data, requestId]);

  async function publish(item) {
    setPublishing(item.id);
    setSavedId(null);
    await action.run(async () => {
      await request(`/requests/${item.id}/publish`, {});
      await state.load();
    }, 'Kebutuhan diterbitkan.');
  }
  useEffect(() => {
    if (savedId) document.getElementById(`request-${savedId}`)?.focus();
  }, [savedId]);

  async function saved(item) {
    await state.load();
    setSavedId(item.id);
    setEditing(null);
  }
  return <ProductPage title="Kebutuhan Anda" state={state}
    description="Simpan draf, periksa rinciannya, lalu terbitkan untuk mencari penyedia.">
    {state.user && state.status === 'ready' && <>
      {state.data?.length > 0 && !editing && <button className="text-button product-jump" onClick={() => list.current.focus()}>
        Lihat kebutuhan tersimpan ({state.data.length})<SymbolIcon name="chevron" />
      </button>}
      <RequestForm editing={editing} onEdit={setEditing} firstField={firstField}
        prefill={prefill} onPrefillUsed={onPrefillUsed} onSaved={saved} />
      {state.data?.length > 0 && <div className="product-heading product-saved">
        <h2 ref={list} tabIndex={-1}>Kebutuhan tersimpan</h2>
        {!editing && <button className="text-button" onClick={() => firstField.current.focus()}>
          <SymbolIcon name="plus" />Draf baru
        </button>}
      </div>}
      {state.data?.map(item => <article id={`request-${item.id}`} tabIndex={-1} className="product-item product-record" key={item.id}>
        <RequestDetails item={item} />
        {savedId === item.id && <p className="success" role="status">Perubahan tersimpan.</p>}
        {publishing === item.id && <Feedback {...action} />}
        {item.missing?.length > 0 && <p className="product-warning">Lengkapi sebelum terbit: {item.missing.map(k => fields[k]).join(', ')}.</p>}
        {item.status === 'published' && <p className="product-note">Periksa minat penyedia dengan bantuan AI atau buka pembagian untuk membuat rencana.</p>}
        {item.status === 'confirmed' && <a className="text-button" href={`#pesanan/${item.id}`}>Buka pesanan dan tugas<SymbolIcon name="arrow" /></a>}
        {['draft', 'published'].includes(item.status) && <RequestActions key={JSON.stringify(item)} item={item}>
          <button className="button secondary" disabled={action.busy || Boolean(editing)} onClick={() => {
            setSavedId(null);
            setPublishing(null);
            setEditing({ item, values: requestValues(item) });
          }}>
            <SymbolIcon name="edit" />{item.status === 'published' ? 'Ubah kebutuhan' : 'Ubah draf'}
          </button>
          {item.status === 'draft'
            ? <button className="button primary" disabled={action.busy || Boolean(editing) || item.missing?.length > 0} onClick={() => publish(item)}>Terbitkan kebutuhan</button>
            : <a className="button primary" href={`#kolaborasi/${item.id}`}>Lihat pembagian<SymbolIcon name="arrow" /></a>}
        </RequestActions>}
      </article>)}
    </>}
  </ProductPage>;
}

function ProductPhoto({ category }) {
  const image = /^nasi kotak$/i.test(category) ? 'nasi' : /^snack rapat$/i.test(category) ? 'roti'
    : /\b(kemeja|kaos|seragam|pakaian|kain)\b/i.test(category) ? 'kain' : null;
  return image && <img className="product-photo" loading="lazy" alt="" width="96" height="96" src={`/visual/${image}.webp`} />;
}

function Opportunity({ item, busy, onInterest }) {
  const partial = item.available < item.quantity;
  return <article className="product-item product-record product-offer">
    <div className="product-brief">
      <div className="product-offer-title">
        <ProductPhoto category={item.category} />
        <div className="product-intro">
          <h2>{item.category}</h2>
          <p className="product-meta">
            <span><SymbolIcon name="location" />{item.region}</span>
            <span>{item.splittable ? 'Boleh dibagi' : 'Satu penyedia'}</span>
          </p>
          <p className="product-spec">{item.specification}</p>
        </div>
      </div>
      <dl className="product-facts product-terms">
        <Fact label="Jumlah pesanan">{item.quantity} {item.unit}</Fact>
        <Fact label="Anggaran maksimal">{money(item.budget_idr)}</Fact>
        <Fact label="Batas pemesanan"><Time value={item.deadline} /></Fact>
      </dl>
      <p className="product-meta">
        <span><SymbolIcon name="calendar" />Pengerjaan</span>
        <span><Time value={item.starts_at} /> – <Time value={item.ends_at} /></span>
      </p>
      <details className="product-match">
        <summary>Mengapa cocok?<SymbolIcon name="chevron" /></summary>
        <p>{item.reason}</p>
        <p className="product-note">Kebutuhan #{item.id} · Sumber: {item.source} · Profil #{item.profile_id}</p>
        <p className="product-note">Slot #{item.slot_id}: <Time value={item.slot_starts_at} /> – <Time value={item.slot_ends_at} /></p>
      </details>
    </div>
    <div className="product-availability">
      <h3><SymbolIcon name="profil" />{item.asset_name}</h3>
      <dl className="product-facts">
        <Fact label="Kapasitas tersedia">{item.available} {item.unit}</Fact>
        <Fact label={`Tarif per ${item.unit}`}>{money(item.rate_idr)}</Fact>
      </dl>
      {partial && <p className={item.splittable ? 'product-note' : 'product-warning'}>
        {item.splittable ? 'Kapasitas Anda cukup untuk sebagian pesanan. Anda bisa berbagi dengan penyedia lain.'
          : 'Kapasitas slot ini belum cukup untuk seluruh pesanan. Pemesan tidak mengizinkan pembagian.'}
      </p>}
      {item.interested && <p className="product-hint"><SymbolIcon name="check" />Minat dinyatakan</p>}
      <div className="actions">
        <button className={`button ${item.interested ? 'secondary' : 'primary'}`} disabled={busy} onClick={() => onInterest(item)}>
          {item.interested ? 'Tarik minat' : 'Nyatakan minat'}
        </button>
        {item.interested && <a className="text-button" href={`#kolaborasi/${item.id}`}>Cek pembagian<SymbolIcon name="arrow" /></a>}
      </div>
      {item.interested && <p className="product-note">Menarik minat akan menutup rencana aktif untuk kebutuhan ini.</p>}
    </div>
  </article>;
}

const filters = [
  { id: 'all', label: 'Semua' },
  { id: 'new', label: 'Belum diminati' },
  { id: 'interested', label: 'Saya minati' },
];

export function OpportunitiesPage({ requestId }) {
  const state = useData(() => request('/opportunities'), []), action = useAction();
  const [search, setSearch] = useState(''), [filter, setFilter] = useState('all');
  const items = requestId ? state.data?.items.filter(item => String(item.id) === requestId) : state.data?.items;
  const query = search.trim().toLowerCase();
  const matches = !query && filter === 'all' ? items : items?.filter(item => {
    if (filter !== 'all' && item.interested !== (filter === 'interested')) return false;
    return !query || [item.category, item.region, item.specification, item.asset_name].some(value => value.toLowerCase().includes(query));
  });
  async function interest(item) {
    await action.run(async () => {
      await request(`/requests/${item.id}/interests/${item.slot_id}`, {}, item.interested ? 'DELETE' : 'POST');
      await state.load();
    }, item.interested ? 'Minat ditarik.' : 'Minat dinyatakan.');
  }
  return <ProductPage title="Peluang" state={state} action={action}
    description="Temukan pesanan yang cocok dengan profil dan jadwal Anda. Menyatakan minat belum mengikat Anda pada pesanan.">
    {requestId && <a className="text-button" href="#peluang">Semua peluang</a>}
    {items?.length === 0 && <EmptyState name="peluang" title="Belum ada peluang yang cocok" description={state.data.empty_reason?.replace(/^Belum ada peluang cocok\.\s*/, '')}>
      <a href="#profil" className="button secondary">Periksa profil dan slot<SymbolIcon name="arrow" /></a>
    </EmptyState>}
    {items?.length > 0 && <>
      <div className="product-filters">
        <label className="product-search">
          <svg className="icon" aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round">
            <circle cx="10" cy="10" r="7" /><path d="m15 15 6 6" />
          </svg>
          <input type="search" aria-label="Cari peluang" placeholder="Produk, wilayah, atau aset"
            value={search} onChange={event => setSearch(event.target.value)} />
        </label>
        <div className="product-choices" role="group" aria-label="Saring berdasarkan minat">
          {filters.map(option => <button key={option.id} aria-pressed={filter === option.id} onClick={() => setFilter(option.id)}>
            {option.label}
          </button>)}
        </div>
      </div>
      <div className="product-heading">
        <p role="status" className="product-note">{matches.length} kecocokan dengan slot Anda</p>
        <a className="text-button" href="#profil">Atur profil dan slot<SymbolIcon name="arrow" /></a>
      </div>
      {matches.length ? matches.map(item => <Opportunity key={`${item.id}-${item.slot_id}-${item.profile_id}`}
        item={item} busy={action.busy} onInterest={interest} />)
        : <EmptyState name="peluang" title="Tidak ada hasil" description="Coba kata lain atau tampilkan semua peluang.">
          <button className="button secondary" onClick={() => { setSearch(''); setFilter('all'); }}>Tampilkan semua</button>
        </EmptyState>}
    </>}
  </ProductPage>;
}

function PlanProgress({ plan }) {
  if (!plan.is_owner) return <p className="product-note">
    {plan.decisions.some(d => d.approved)
      ? 'Anda sudah setuju. Pemesan dapat mengonfirmasi setelah semua pihak menyetujui versi ini.'
      : 'Periksa bagian Anda sebelum menyetujui. Menolak akan menutup versi ini untuk semua pihak.'}
  </p>;
  const required = new Set(plan.allocations.map(a => a.provider_id)).size + 1;
  const approved = plan.decisions.filter(d => d.approved).length;
  return <div className="product-progress">
    <div className="product-heading">
      <strong>{approved} dari {required} pihak setuju</strong>
      <span>{plan.can_confirm ? 'Siap dikonfirmasi' : 'Termasuk pemesan'}</span>
    </div>
    <progress aria-label="Persetujuan versi ini" max={required} value={approved} />
    {!plan.can_confirm && <p className="product-note">
      {plan.shortage > 0 ? 'Belum cukup kapasitas. Tunggu penyedia lain menyatakan minat, lalu hitung versi baru.'
        : plan.over_budget_idr > 0 ? 'Biaya masih terlalu tinggi. Penyedia bisa menawarkan harga baru. Pilih “Perbarui data” untuk melihat tawaran masuk.'
        : 'Pilih “Perbarui data” setelah semua pihak menyetujui versi ini. Hanya Anda yang dapat mengonfirmasi.'}
    </p>}
  </div>;
}

function PriceOffer({ plan, part, busy, onOffer }) {
  const [rate, setRate] = useState('');
  const [note, setNote] = useState('');
  const price = Number(rate);
  const valid = rate !== '' && Number.isInteger(price) && price >= 0 && price < part.rate_idr;
  return <details className="product-match price-offer">
    <summary>Tawarkan harga baru{plan.allocations.length > 1 && ` · Slot #${part.slot_id}`}<SymbolIcon name="chevron" /></summary>
    <form className="account-form" onSubmit={event => {
      event.preventDefault();
      if (valid) onOffer(plan.id, { slot_id: part.slot_id, rate_idr: price, note: note.trim() });
    }}>
      <p>Harga khusus untuk <strong>{part.quantity} {plan.unit}</strong> ini saja. Tarif profil, spesifikasi, dan jadwal tidak berubah.</p>
      <div className="fields">
        <label>Harga baru per {plan.unit} (Rp)
          <input type="number" inputMode="numeric" min="0" max={part.rate_idr - 1} required
            value={rate} onChange={event => setRate(event.target.value)} />
        </label>
        <label>Catatan untuk pemesan (opsional)
          <input maxLength={300} value={note} onChange={event => setNote(event.target.value)} />
        </label>
      </div>
      <p className="product-note" role="status">{valid
        ? `Subtotal ${money(price * part.quantity)}. Hemat ${money((part.rate_idr - price) * part.quantity)} dibanding versi ini.`
        : `Masukkan harga lebih rendah dari ${money(part.rate_idr)} per ${plan.unit}.`}</p>
      <p className="product-warning">Tawaran ini menutup versi sekarang. Anda, pemesan, dan penyedia lain harus menyetujui versi baru.</p>
      <button className="button primary" disabled={!valid || busy}>Kirim tawaran</button>
    </form>
  </details>;
}

function OfferComparison({ plan }) {
  const [result, setResult] = useState(null);
  const action = useAction();
  const balance = plan.budget_idr - plan.total_idr;
  async function compare() {
    setResult(null);
    const data = await action.run(() => request('/agent/turn', { request_id: plan.request_id, proposal_id: plan.id }), '');
    if (data) setResult(data);
  }
  return <section className="product-report product-stack" aria-label="Perbandingan tawaran">
    <div className="product-heading">
      <h3>Hemat {money(plan.savings_idr)} dari tarif profil</h3>
      <button className="text-button" onClick={compare} disabled={action.busy}>
        <SymbolIcon name="spark" />{action.busy ? 'Membandingkan…' : result?.can_retry ? 'Coba lagi' : 'Bandingkan dengan AI'}
      </button>
    </div>
    <dl className="product-facts product-thirds">
      <Fact label="Total awal">{money(plan.total_idr + plan.savings_idr)}</Fact>
      <Fact label="Total tawaran">{money(plan.total_idr)}</Fact>
      <Fact label={balance < 0 ? 'Di atas anggaran' : 'Sisa anggaran'}>{money(Math.abs(balance))}</Fact>
    </dl>
    <Feedback {...action} />
    {result && <p role="status" className={result.can_retry ? 'notice' : 'product-source'}>{result.explanation}</p>}
  </section>;
}

export function PlansPage({ requestId = '' }) {
  const state = useData(async () => { const [proposals, requests] = await Promise.all([request('/proposals'), request('/requests')]); return { proposals, requests }; }, []), action = useAction();
  const proposals = requestId ? state.data?.proposals.filter(p => String(p.request_id) === requestId) : state.data?.proposals;
  const [now, setNow] = useState(Date.now);
  const nextExpiry = proposals?.reduce((next, plan) => {
    const expiry = Date.parse(plan.expires_at);
    return plan.status === 'active' && expiry > now ? Math.min(next, expiry) : next;
  }, Infinity);
  useEffect(() => {
    if (!Number.isFinite(nextExpiry)) return;
    const timer = setTimeout(() => setNow(Date.now()), Math.max(0, nextExpiry - Date.now()) + 1);
    return () => clearTimeout(timer);
  }, [nextExpiry]);
  async function create(e) { e.preventDefault(); await action.run(async () => { await request(`/requests/${requestId}/proposals`, {}); await state.load(); }, 'Versi rencana baru dibuat.'); }
  async function offer(id, terms) {
    await action.run(async () => {
      await request(`/proposals/${id}/offers`, terms);
      await state.load();
    }, 'Tawaran terkirim. Tinjau dan setujui versi baru bersama pihak lain.');
  }
  async function decide(id, approved) { await action.run(async () => { await request(`/proposals/${id}/decision`, { approved }); await state.load(); }, approved ? 'Persetujuan Anda tercatat.' : 'Penolakan Anda tercatat; versi ditutup.'); }
  async function confirm(id) { await action.run(async () => { const keyName = `peluang-confirm-${state.user.username}-${id}`; let key = sessionStorage.getItem(keyName); if (!key) { key = crypto.randomUUID(); sessionStorage.setItem(keyName, key); } const result = await request(`/proposals/${id}/confirm`, {}, 'POST', { 'Idempotency-Key': key }); await state.load(); return result; }, 'Konfirmasi berhasil. Pesanan tersedia pada halaman Pesanan & tugas.'); }
  const published = state.data?.requests.filter(r => r.status === 'published' && Date.parse(r.deadline) > now) || [];
  const selected = published.find(r => String(r.id) === requestId);
  const latest = proposals?.[0];
  const expired = latest && (latest.status === 'expired' || (latest.status === 'active' && Date.parse(latest.expires_at) <= now));
  return <ProductPage title="Pembagian & persetujuan" state={state} action={action}
    description="Periksa jadwal, biaya, dan bagian Anda. Setiap pihak perlu menyetujui versi yang sama.">
    {state.data && <>
      {requestId && <a className="text-button" href="#kolaborasi">Semua pembagian</a>}
      {published.length > 0 && (!requestId || selected) && <form className="preview-form account-form" onSubmit={create}>
        <div className="product-intro">
          <h2>{selected && expired ? 'Rencana sudah kedaluwarsa' : 'Buat rencana'}</h2>
          <p>{selected && expired ? 'Hitung versi baru untuk memeriksa kapasitas dan tarif terbaru. Kedua pihak perlu menyetujui ulang.'
            : selected && latest?.status === 'active' ? 'Periksa rencana aktif di bawah. Hitung ulang hanya jika perlu, karena versi baru membatalkan persetujuan sebelumnya.'
            : 'Pilih kebutuhan untuk membagi pesanan di antara penyedia yang berminat. Versi baru menutup versi aktif dan perlu disetujui ulang.'}</p>
        </div>
        <div className="product-inline">
          <label>Kebutuhan diterbitkan
            <select required value={requestId} onChange={e => { location.hash = e.target.value ? `kolaborasi/${e.target.value}` : 'kolaborasi'; }}>
              <option value="">Pilih kebutuhan</option>
              {published.map(r => <option key={r.id} value={r.id}>#{r.id} · {r.category} · {r.quantity} {r.unit}</option>)}
            </select>
          </label>
          <button className="button primary" disabled={action.busy || !selected}>Hitung versi baru</button>
        </div>
        {selected && latest?.status === 'active' && !expired && latest.savings_idr > 0 &&
          <label className="reset-offer" key={latest.id}>
            <input type="checkbox" required />
            Saya ingin menghitung ulang dengan tarif profil. Harga khusus dan persetujuan versi ini tidak akan dipakai.
          </label>}
        {!proposals.length && <p className="product-note">Belum ada rencana yang dapat Anda lihat.</p>}
      </form>}
      {requestId && !selected && !proposals.length && <p className="product-note">
        Belum ada pembagian untuk kebutuhan #{requestId} yang dapat Anda lihat. Pemesan perlu menghitung rencana terlebih dahulu.
      </p>}
      {!requestId && !published.length && !proposals.length && <EmptyState name="kolaborasi"
        title="Belum ada rencana yang dapat Anda lihat."
        description="Terbitkan kebutuhan untuk membuat rencana, atau nyatakan minat pada peluang sebagai penyedia.">
        <div className="actions">
          <a className="button primary" href="#kebutuhan">Buka kebutuhan</a>
          <a className="button secondary" href="#peluang">Cari peluang</a>
        </div>
      </EmptyState>}
      {proposals.map(p => {
        const owner = p.is_owner;
        const active = p.status === 'active' && Date.parse(p.expires_at) > now;
        const agreed = active && p.decisions.some(d => d.approved && (!owner || d.user_id === p.owner_id));
        return <article className="product-item product-record" key={p.id}>
          <div className="product-heading">
            <div className="product-intro">
              <h2>{p.category} · versi {p.version}</h2>
              <p className="product-meta">
                <span>Rencana #{p.id} · Kebutuhan #{p.request_id}</span>
                <span><SymbolIcon name="clock" />Berlaku hingga <Time value={p.expires_at} /></span>
              </p>
            </div>
            <Status value={p.status === 'active' && !active ? 'expired' : p.status} />
          </div>
          <p className="product-spec">{p.specification}</p>
          <dl className="product-facts">
            <Fact label="Wilayah">{p.region}</Fact>
            <Fact label="Jumlah">{p.quantity} {p.unit}</Fact>
            <Fact label="Izin pembagian">{p.splittable ? 'Boleh dibagi' : 'Tidak boleh dibagi'}</Fact>
            <Schedule item={p} />
          </dl>
          {owner && <div className="product-budget">
            <strong>Total {money(p.total_idr)} dari anggaran {money(p.budget_idr)}</strong>
            {p.shortage > 0 ? <span className="product-warning">Kekurangan {p.shortage} {p.unit}</span>
              : <span className="product-hint"><SymbolIcon name="check" />Kapasitas cukup</span>}
            {p.over_budget_idr > 0 && <p className="form-error">Melebihi anggaran sebesar {money(p.over_budget_idr)}.</p>}
          </div>}
          {active && owner && p.savings_idr > 0 && <OfferComparison plan={p} />}
          <div className="product-ledger">
            <div>
              <h3>{owner ? 'Pembagian pekerjaan' : 'Bagian Anda'}</h3>
              {p.allocations.length ? <ul>{p.allocations.map(a =>
                <li key={a.slot_id}>
                  <span>Slot #{a.slot_id}{owner && <small>Penyedia #{a.provider_id}</small>}
                    {a.profile_rate_idr != null && <small>Hemat {money(a.profile_rate_idr - a.rate_idr)} per {p.unit}</small>}
                  </span>
                  <strong>{a.quantity} {p.unit}<small>
                    {a.profile_rate_idr != null && <><del>{money(a.profile_rate_idr)}</del>{' '}</>}
                    {money(a.rate_idr)} per {p.unit}
                  </small></strong>
                  {a.note && <q className="offer-note">{a.note}</q>}
                </li>)}</ul> : <p className="product-note">Belum ada alokasi.</p>}
            </div>
            <div>
              <h3>Keputusan{!owner && ' Anda'}</h3>
              {p.decisions.length ? <ul>{p.decisions.map(d =>
                <li key={d.user_id}>
                  <span>{!owner ? 'Anda' : d.user_id === p.owner_id ? 'Anda (pemesan)' : `Penyedia #${d.user_id}`}<small><Time value={d.decided_at} /></small></span>
                  <span className="status-tag" data-tone={d.approved ? 'good' : 'error'}>{d.approved ? 'Setuju' : 'Menolak'}</span>
                </li>)}</ul> : <p className="product-note">Belum ada keputusan.</p>}
            </div>
          </div>
          {active && <>
            {!owner && p.allocations.filter(a => a.rate_idr > 0).map(a =>
              <PriceOffer key={a.slot_id} plan={p} part={a} busy={action.busy} onOffer={offer} />)}
            <PlanProgress plan={p} />
            <div className="actions product-toolbar">
              {agreed ? <span className="product-hint"><SymbolIcon name="check" />Anda sudah setuju</span> :
                <button className="button primary" disabled={action.busy} onClick={() => decide(p.id, true)}>Setujui versi ini</button>}
              <button className="button secondary" disabled={action.busy} onClick={() => decide(p.id, false)}>Tolak versi ini</button>
              {owner && <button className={`button product-confirm ${p.can_confirm ? 'primary' : 'secondary'}`} disabled={action.busy || !p.can_confirm} onClick={() => confirm(p.id)}>Konfirmasi pesanan</button>}
            </div>
          </>}
          {!active && p.status !== 'confirmed' && <p className="product-note">Versi ini sudah ditutup. Periksa versi terbaru sebelum melanjutkan.</p>}
          {p.status === 'confirmed' && <a href={`#pesanan/${p.request_id}`} className="text-button">Buka pesanan dan tugas<SymbolIcon name="arrow" /></a>}
        </article>;
      })}
    </>}
  </ProductPage>;
}

function Incidents({ task, owner, onChanged }) {
  const state = useData(() => request(`/tasks/${task.id}/incidents`), [task]), action = useAction();
  const [description, setDescription] = useState(''), [completed, setCompleted] = useState(''), [resolution, setResolution] = useState('');
  async function create(e) { e.preventDefault(); await action.run(async () => { await request(`/tasks/${task.id}/incidents`, { description, completed_quantity: Number(completed), resolution }); setDescription(''); setCompleted(''); setResolution(''); await onChanged(); }, 'Insiden dicatat.'); }
  async function act(id, kind) { await action.run(async () => { await request(`/incidents/${id}/${kind}`, {}); await onChanged(); }, kind === 'approve' ? 'Persetujuan Anda dicatat.' : 'Insiden diselesaikan.'); }
  return <section className="product-incidents" aria-label={`Insiden tugas #${task.id}`}>
    <State state={state} />
    <Feedback {...action} />
    {state.data && <>
      {state.data.map(incident => <section className="product-incident" key={incident.id}>
        <div className="product-heading">
          <h4>Insiden #{incident.id}</h4>
          <span className="status-tag" data-tone={statusTone[incident.status]}>{statusText(incident.status)}</span>
        </div>
        <dl className="product-facts">
          <Fact label="Gangguan">{incident.description}</Fact>
          <Fact label="Penyelesaian">{incident.resolution}</Fact>
        </dl>
        <dl className="product-facts product-thirds">
          <Fact label="Jumlah selesai">{incident.completed_quantity}</Fact>
          <Fact label="Persetujuan pemesan">{incident.requester_approved ? 'Sudah' : 'Belum'}</Fact>
          <Fact label="Persetujuan penyedia">{incident.provider_approved ? 'Sudah' : 'Belum'}</Fact>
        </dl>
        {incident.status === 'open' && <>
          <p className="product-note">Kedua pihak harus menyetujui sebelum pemesan menyelesaikan insiden.</p>
          <div className="actions">
            <button className="button secondary" disabled={action.busy || (owner ? incident.requester_approved : incident.provider_approved)}
              onClick={() => act(incident.id, 'approve')}>Setujui penyelesaian</button>
            {owner && <button className="button primary" disabled={action.busy || !incident.requester_approved || !incident.provider_approved}
              onClick={() => act(incident.id, 'resolve')}>Selesaikan insiden</button>}
          </div>
        </>}
      </section>)}
      {!['accepted','cancelled'].includes(task.status) && !state.data.some(i => i.status === 'open') &&
        <form className="account-form product-report" onSubmit={create}>
          <div className="product-intro">
            <h4>Catat insiden</h4>
            <p>Isi hanya jika ada gangguan. Tugas akan ditunda sampai kedua pihak menyepakati penyelesaian dan pemesan menutup insiden.</p>
          </div>
          <div className="fields">
            <label>Gangguan<textarea rows="2" required value={description} onChange={e => setDescription(e.target.value)} /></label>
            <label>Penyelesaian yang diusulkan<textarea rows="2" required value={resolution} onChange={e => setResolution(e.target.value)} /></label>
          </div>
          <div className="product-inline">
            <label>Jumlah yang sudah selesai<input type="number" required min="0" max={task.quantity} value={completed} onChange={e => setCompleted(e.target.value)} /></label>
            <button className="button secondary" disabled={action.busy}>Catat insiden</button>
          </div>
        </form>}
    </>}
  </section>;
}

function OrderProgress({ order }) {
  const accepted = order.tasks.filter(task => task.status === 'accepted').length;
  return <div className="product-progress">
    <strong>{accepted} dari {order.tasks.length} tugas{!order.is_owner && ' Anda'} diterima</strong>
    <progress aria-label="Tugas diterima" max={order.tasks.length} value={accepted} />
  </div>;
}

function TaskGuidance({ task, owner }) {
  const instructions = {
    assigned: owner ? 'Menunggu penyedia menyerahkan hasil.' : 'Setelah pekerjaan selesai, serahkan hasilnya untuk diperiksa pemesan.',
    revision: owner ? 'Menunggu perbaikan dari penyedia.' : 'Pemesan meminta perbaikan. Serahkan kembali hasil yang sudah diperbaiki.',
    submitted: owner ? 'Periksa hasil sebelum menerima atau meminta perbaikan.' : 'Pemesan akan memeriksa hasil yang Anda serahkan.',
  };
  return instructions[task.status] && <p className="product-note">{instructions[task.status]}</p>;
}

export function OrdersPage({ requestId }) {
  const state = useData(() => request('/orders'), []), action = useAction();
  const orders = requestId ? state.data?.filter(order => String(order.request_id) === requestId) : state.data;
  async function transition(id, kind) { await action.run(async () => { await request(`/tasks/${id}/transition`, { action: kind }); await state.load(); }, 'Status tugas diperbarui.'); }
  return <ProductPage title="Pesanan & tugas" state={state} action={action}
    description="Pantau tugas yang sedang dikerjakan, periksa hasil, dan selesaikan kendala bersama.">
    {requestId && <a className="text-button" href="#pesanan">Semua pesanan</a>}
    {orders?.length === 0 && <EmptyState name="pesanan" title="Belum ada pesanan."
      description="Pesanan dan tugas muncul setelah pemesan mengonfirmasi rencana yang sudah disetujui.">
      <a className="button secondary" href="#kolaborasi">Tinjau pembagian<SymbolIcon name="arrow" /></a>
    </EmptyState>}
    {orders?.map(order => <article className="product-item product-record" key={order.id}>
      <div className="product-heading">
        <div className="product-offer-title">
          <ProductPhoto category={order.category} />
          <div className="product-intro">
            <h2>Pesanan #{order.id} · {order.category}</h2>
            <p className="product-meta">
              <span><SymbolIcon name="location" />{order.region}</span>
              <span>Kebutuhan #{order.request_id} · versi {order.version}</span>
              <span>Anda sebagai {order.is_owner ? 'pemesan' : 'penyedia'}</span>
            </p>
          </div>
        </div>
        <Status value={order.status} />
      </div>
      <OrderProgress order={order} />
      <dl className="product-facts product-thirds">
        <Fact label="Spesifikasi">{order.specification}</Fact>
        <Schedule item={order} />
      </dl>
      {order.is_owner && order.tasks.some(task => task.released > 0) && <aside className="notice">
        <p>{order.tasks.reduce((sum, task) => sum + task.released, 0)} {order.unit} belum terpenuhi dalam pesanan ini. Kuota dilepas, bukan dialihkan. Jika masih diperlukan, ajukan pesanan baru secara terpisah.</p>
        <a className="text-button" href="#kebutuhan">Buat kebutuhan terpisah</a>
      </aside>}
      {order.tasks.map(task => <section className="product-task" key={task.id}>
        <div className="product-heading">
          <div className="product-task-title">
            <h3>Tugas #{task.id}</h3>
            <span className="product-note">Slot #{task.slot_id}{order.is_owner && ` · Penyedia #${task.provider_id}`}</span>
          </div>
          <span className="status-tag" data-tone={statusTone[task.status]}>
            Jumlah {task.quantity} {order.unit} · Status: {statusText(task.status)}
          </span>
        </div>
        {task.released > 0 && <p className="product-warning">Dilepas: {task.released} dari {task.original_quantity} {order.unit}.</p>}
        {task.has_open_incident ? <p className="product-warning">Selama insiden terbuka, selesaikan gangguan terlebih dahulu.</p> : <>
          <TaskGuidance task={task} owner={order.is_owner} />
          <div className="actions">
            {!order.is_owner && ['assigned','revision'].includes(task.status) && <button className="button primary" disabled={action.busy} onClick={() => transition(task.id, 'submit')}>Serahkan tugas</button>}
            {order.is_owner && task.status === 'submitted' && <>
              <button className="button primary" disabled={action.busy} onClick={() => transition(task.id, 'accept')}>Terima hasil</button>
              <button className="button secondary" disabled={action.busy} onClick={() => transition(task.id, 'revise')}>Minta perbaikan</button>
            </>}
          </div>
        </>}
        <Incidents task={task} owner={order.is_owner} onChanged={state.load} />
      </section>)}
    </article>)}
  </ProductPage>;
}
