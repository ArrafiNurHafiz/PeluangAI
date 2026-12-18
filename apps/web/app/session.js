'use client';

import { createContext, useContext, useEffect, useState } from 'react';
import { EmptyState, SymbolIcon } from './symbol';

const AccountContext = createContext(null);

export async function request(path, body, method = body === undefined ? 'GET' : 'POST', headers = {}) {
  const response = await fetch(`/api/v1${path}`, {
    credentials: 'same-origin',
    cache: 'no-store',
    method,
    ...(method !== 'GET' && {
      headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'XMLHttpRequest', ...headers },
      body: JSON.stringify(body ?? {}),
    }),
  });
  if (!response.ok) {
    const error = new Error('Permintaan gagal');
    error.status = response.status;
    if (response.headers.get('content-type')?.includes('application/json')) {
      const { detail } = await response.json();
      if (typeof detail === 'string') error.detail = detail;
    }
    throw error;
  }
  return response.status === 204 ? null : response.json();
}

export function useAccount() {
  return useContext(AccountContext);
}

export function message(error, fallback) {
  if (error.status === 401) return 'Sesi tidak berlaku atau nama pengguna dan kata sandi salah. Silakan masuk kembali.';
  if (error.status === 403) return 'Anda tidak memiliki izin untuk tindakan ini.';
  if (error.status === 429) return 'Terlalu banyak permintaan. Coba lagi nanti.';
  if (error.detail === 'Slot overlaps another slot') return 'Waktu bertabrakan dengan slot lain pada aset ini. Pilih waktu berbeda.';
  if (error.detail === 'Asset already exists') return 'Aset dengan nama dan satuan ini sudah ada.';
  if (error.detail === 'Tenggat harus di masa depan') return 'Batas pemesanan sudah lewat. Ubah tanggal sebelum menerbitkan.';
  if (error.status === 404) return 'Data tidak ditemukan. Perbarui halaman untuk melihat data terbaru.';
  if (error.status === 409) return 'Data telah berubah atau jadwal bertabrakan. Muat ulang dan periksa kembali.';
  if (error.status === 400 || error.status === 422) return 'Periksa kembali data yang dimasukkan.';
  return fallback;
}

export function AccountProvider({ children }) {
  const [user, setUser] = useState(null);
  const [status, setStatus] = useState('loading');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  async function refresh() {
    setStatus('loading');
    setError('');
    try {
      const account = await request('/auth/me');
      setUser(account);
      setStatus('ready');
    } catch (err) {
      setUser(null);
      if (err.status === 401) setStatus('signed-out');
      else {
        setError('Sesi tidak dapat diperiksa. Periksa koneksi dan coba lagi.');
        setStatus('error');
      }
    }
  }

  useEffect(() => { refresh(); }, []);

  async function login(credentials) {
    setStatus('loading');
    setNotice('');
    setError('');
    try {
      await request('/auth/login', credentials);
      await refresh();
    } catch (err) {
      setError(message(err, 'Tidak dapat masuk. Periksa koneksi dan coba lagi.'));
      setStatus('signed-out');
    }
  }

  async function logout() {
    setStatus('loading');
    setError('');
    try {
      await request('/auth/logout', {});
      setUser(null);
      setStatus('signed-out');
    } catch (err) {
      if (err.status === 401) {
        setUser(null);
        setStatus('signed-out');
      } else {
        setError(message(err, 'Tidak dapat keluar. Periksa koneksi dan coba lagi.'));
        setStatus('ready');
      }
    }
  }

  async function changePassword(currentPassword, newPassword) {
    await request('/auth/password', { current_password: currentPassword, new_password: newPassword });
    setUser(null);
    setError('');
    setNotice('Kata sandi berhasil diubah. Semua sesi telah berakhir. Silakan masuk kembali.');
    setStatus('signed-out');
  }

  return <AccountContext.Provider value={{ user, status, error, notice, login, logout, refresh, changePassword }}>{children}</AccountContext.Provider>;
}

export function AccountStatus({ onAccount }) {
  const { user, status } = useContext(AccountContext);
  const text = status === 'loading' ? 'Akun' : status === 'error' ? 'Periksa sesi' : user ? user.username : 'Masuk';
  return <button className="account-link" onClick={onAccount} aria-label={user ? `Masuk sebagai ${user.username}` : text}>{text}</button>;
}

function AccountAction({ createMember = false }) {
  const { changePassword, refresh } = useAccount();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState('');
  const id = createMember ? 'member' : 'password';
  const title = createMember ? 'Tambah anggota' : 'Ubah kata sandi';
  const usernameRule = 'Gunakan 3–64 karakter: huruf A–Z atau a–z, angka, titik, tanda hubung, atau garis bawah.';
  const passwordRule = 'Gunakan 12–1024 karakter untuk kata sandi.';

  function field(name, label, help) {
    const fieldId = `${id}-${name}`;
    const invalid = error?.field === name;
    const username = name === 'username';
    return <div className="account-field">
      <label htmlFor={fieldId}>{label}</label>
      <input id={fieldId} name={name} required disabled={saving}
        type={username ? 'text' : 'password'} autoCapitalize="none" spellCheck={false}
        autoComplete={username ? 'off' : name === 'current' ? 'current-password' : 'new-password'}
        aria-invalid={invalid || undefined} aria-describedby={invalid || help ? `${fieldId}-note` : undefined} />
      {invalid
        ? <p id={`${fieldId}-note`} className="form-error" role="alert">{error.text}</p>
        : help && <p id={`${fieldId}-note`} className="field-hint">{help}</p>}
    </div>;
  }

  async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const { username, current, password, confirmation } = form.elements;
    setSuccess('');
    setError(null);

    function fail(text, input) {
      setError({ text, field: input?.name });
    }

    if (createMember && !/^[A-Za-z0-9._-]{3,64}$/.test(username.value)) return fail(usernameRule, username);
    if (!createMember && !current.value) return fail('Masukkan kata sandi saat ini.', current);
    if (!/^.{12,1024}$/su.test(password.value)) return fail(passwordRule, password);
    if (!createMember && password.value === current.value) return fail('Kata sandi baru harus berbeda dari kata sandi saat ini.', password);
    if (confirmation.value !== password.value) return fail('Konfirmasi kata sandi tidak cocok.', confirmation);

    setSaving(true);
    try {
      if (createMember) {
        const member = await request('/admin/users', { username: username.value, password: password.value });
        form.reset();
        setSuccess(`Akun anggota ${member.username} berhasil dibuat.`);
      } else {
        await changePassword(current.value, password.value);
      }
    } catch (err) {
      if (err.status === 401) refresh();
      else if (!createMember && err.status === 403) fail('Kata sandi saat ini salah.', current);
      else if (createMember && err.status === 409) fail('Nama pengguna sudah digunakan.', username);
      else if (err.status === 422) fail(createMember ? `${usernameRule} ${passwordRule}` : `${passwordRule} Gunakan kata sandi yang berbeda dari sebelumnya.`);
      else fail(message(err, 'Tidak dapat menyimpan. Periksa koneksi dan coba lagi.'));
    } finally {
      setSaving(false);
    }
  }

  return <details className="account-setting" onToggle={event => {
    if (!event.currentTarget.open) {
      event.currentTarget.querySelector('form').reset();
      setError(null);
      setSuccess('');
    }
  }}>
    <summary>
      <SymbolIcon name={createMember ? 'users' : 'lock'} />
      <span>
        <strong>{title}</strong>
        <span>{createMember ? 'Buat akun untuk anggota baru di jaringan Anda.' : 'Anda perlu masuk kembali di semua perangkat setelah mengganti kata sandi.'}</span>
      </span>
      <SymbolIcon name="chevron" />
    </summary>
    <form className="account-form" aria-label={title} noValidate onSubmit={submit} onInput={() => { setError(null); setSuccess(''); }}>
      {createMember ? field('username', 'Nama pengguna anggota', usernameRule) : field('current', 'Kata sandi saat ini')}
      {field('password', createMember ? 'Kata sandi anggota' : 'Kata sandi baru', passwordRule)}
      {field('confirmation', createMember ? 'Konfirmasi kata sandi anggota' : 'Konfirmasi kata sandi baru')}
      {error && !error.field && <p className="form-error" role="alert">{error.text}</p>}
      {success && <p className="success" role="status"><SymbolIcon name="check" />{success}</p>}
      <button className="button primary" disabled={saving}>{saving ? 'Menyimpan…' : createMember ? 'Buat akun anggota' : 'Simpan kata sandi'}</button>
    </form>
  </details>;
}

function AccountSettings() {
  const { user, error, logout } = useAccount();

  return <section className="content account-settings">
    <h1>Akun saya</h1>
    {error && <p className="form-error" role="alert">{error}</p>}
    <div className="account-panel">
      <div className="account-identity">
        <span className="account-avatar" aria-hidden="true">{user.username[0].toUpperCase()}</span>
        <div>
          <h2>{user.username}</h2>
          <span className="account-role">{user.is_admin ? 'Administrator' : 'Anggota'}</span>
        </div>
        <button className="button secondary" onClick={logout}><SymbolIcon name="exit" />Keluar</button>
      </div>
      <div className="account-options">
        <AccountAction />
        {user.is_admin && <AccountAction createMember />}
      </div>
    </div>
  </section>;
}

function LoginPassword() {
  const [visible, setVisible] = useState(false);
  return <div className="account-field">
    <label htmlFor="login-password">Kata sandi</label>
    <div className="login-input">
      <SymbolIcon name="lock" />
      <input id="login-password" name="password" type={visible ? 'text' : 'password'} autoComplete="current-password"
        autoCapitalize="none" spellCheck={false} placeholder="Masukkan kata sandi" required />
      <button type="button" aria-label={visible ? 'Sembunyikan kata sandi' : 'Tampilkan kata sandi'}
        aria-controls="login-password" onClick={() => setVisible(!visible)}>
        <SymbolIcon name={visible ? 'eyeOff' : 'eye'} />
      </button>
    </div>
  </div>;
}

export function AccountPage({ destination }) {
  const { user, status, error, notice, login, refresh } = useAccount();
  const [username, setUsername] = useState('');

  function submit(event) {
    event.preventDefault();
    login({ username, password: event.currentTarget.elements.password.value });
  }

  if (status === 'ready' && user) return <AccountSettings />;

  return <section className="content login-content">
    <h1 id="login-title">Masuk ke PeluangAI</h1>
    {status === 'loading' && <p role="status">Memeriksa akun…</p>}
    {status === 'signed-out' && <p className="login-hint">{destination
      ? <>Masuk untuk melanjutkan ke <strong>{destination}</strong>.</>
      : 'Temukan mitra usaha dan kelola pesanan Anda.'}</p>}
    {notice && <p className="success" role="status"><SymbolIcon name="check" />{notice}</p>}
    {error && <p id="login-error" className="form-error" role="alert"><SymbolIcon name="info" />{error}</p>}
    {status === 'error' && <button className="button secondary" onClick={refresh}><SymbolIcon name="reload" />Coba periksa sesi lagi</button>}
    {status === 'signed-out' && <>
      <form className="account-form" aria-labelledby="login-title" aria-describedby={error ? 'login-error' : undefined} onSubmit={submit}>
        <div className="account-field">
          <label htmlFor="login-username">Nama pengguna</label>
          <div className="login-input">
            <SymbolIcon name="akun" />
            <input id="login-username" name="username" autoComplete="username" autoCapitalize="none" spellCheck={false}
              placeholder="Masukkan nama pengguna" required value={username} onChange={event => setUsername(event.target.value)} />
          </div>
        </div>
        <LoginPassword />
        <button className="button primary">Masuk<SymbolIcon name="arrow" /></button>
      </form>
      <p className="login-access">Akun disediakan oleh administrator jaringan Anda.</p>
    </>}
  </section>;
}

export function AssetsPage({ onAssetCreated }) {
  const { user, refresh } = useContext(AccountContext);
  const [assets, setAssets] = useState(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [name, setName] = useState('');
  const [unit, setUnit] = useState('');

  async function load() {
    setLoading(true);
    setLoadError('');
    try {
      setAssets(await request('/assets'));
    } catch (err) {
      setAssets(null);
      setLoadError(message(err, 'Aset tidak dapat dimuat. Periksa koneksi dan coba lagi.'));
      if (err.status === 401) refresh();
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { load(); }, [user]);

  async function add(event) {
    event.preventDefault();
    setSuccess('');
    if (!name.trim() || !unit.trim()) {
      setError('Nama aset dan satuan harus diisi.');
      return;
    }
    setSaving(true);
    setError('');
    try {
      await request('/assets', { name: name.trim(), unit: unit.trim() });
      onAssetCreated();
      setName('');
      setUnit('');
      setSuccess('Aset berhasil ditambahkan.');
      await load();
    } catch (err) {
      setError(message(err, 'Aset tidak dapat ditambahkan. Periksa koneksi dan coba lagi.'));
      if (err.status === 401) refresh();
    } finally {
      setSaving(false);
    }
  }

  return <section className="content assets-content">
    <h1>Aset bersama</h1>
    <p className="lead">{user.is_admin
      ? 'Daftarkan aset seperti dapur atau tempat produksi, lalu pilih anggota yang boleh menggunakannya.'
      : 'Pilih salah satu aset ini saat membuat profil dan mengatur jadwal usaha Anda.'}</p>
    <div className="inventory-layout">
      {user.is_admin && <form className="preview-form account-form" aria-labelledby="add-asset" onSubmit={add} onInput={() => { setError(''); setSuccess(''); }}>
        <h2 id="add-asset">Tambah aset</h2>
        <label>Nama aset<input required placeholder="Dapur utama" disabled={saving} value={name} onChange={event => setName(event.target.value)} /></label>
        <div className="account-field">
          <label htmlFor="asset-unit">Satuan</label>
          <input id="asset-unit" aria-describedby="unit-help" required placeholder="kotak" disabled={saving} value={unit} onChange={event => setUnit(event.target.value)} />
          <p id="unit-help" className="field-hint">Satuan ini dipakai untuk menghitung kapasitas tiap slot.</p>
        </div>
        {error && <p className="form-error" role="alert"><SymbolIcon name="info" />{error}</p>}
        {success && <p className="success" role="status"><SymbolIcon name="check" />{success}</p>}
        <button className="button primary" disabled={saving}><SymbolIcon name="plus" />{saving ? 'Menyimpan…' : 'Tambah aset'}</button>
      </form>}
      <div className="inventory">
        {loading && <p role="status">Memuat aset…</p>}
        {loadError && <>
          <p className="form-error" role="alert">{loadError}</p>
          <button className="button secondary" onClick={load}><SymbolIcon name="reload" />Coba muat aset lagi</button>
        </>}
        {assets && (assets.length ? <>
          <table>
            <caption>Daftar aset <span>{assets.length}</span></caption>
            <thead><tr><th scope="col">Nama aset</th><th scope="col">Satuan</th></tr></thead>
            <tbody>{assets.map(asset => <tr key={asset.id}>
              <th scope="row"><span><SymbolIcon name="aset" />{asset.name}</span></th>
              <td>{asset.unit}</td>
            </tr>)}</tbody>
          </table>
          {!user.is_admin && <a className="text-button" href="#profil">Atur profil usaha<SymbolIcon name="arrow" /></a>}
        </> : <EmptyState name="aset" title={user.is_admin ? 'Belum ada aset bersama' : 'Belum ada akses aset'} description={user.is_admin
          ? 'Tambahkan aset pertama beserta satuan kapasitasnya.'
          : 'Hubungi administrator jaringan Anda untuk mendapatkan akses.'} />)}
      </div>
    </div>
  </section>;
}
