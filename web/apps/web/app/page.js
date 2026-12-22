'use client';

import { useEffect, useRef, useState } from 'react';
import { useGSAP } from '@gsap/react';
import { gsap } from 'gsap';
import { AccountProvider, AccountStatus, AccountPage, AssetsPage, useAccount } from './session';
import { AssistantPage, ProfilesPage, RequestsPage, OpportunitiesPage, AccessPage, PlansPage, OrdersPage } from './product';
import { Landing, Icon } from './landing';
import { SymbolIcon } from './symbol';

gsap.registerPlugin(useGSAP);

const labels = {
  beranda: 'Beranda', ai: 'Asisten AI', akun: 'Akun saya', aset: 'Aset bersama', profil: 'Profil usaha',
  kebutuhan: 'Permintaan', peluang: 'Peluang', kolaborasi: 'Pembagian', pesanan: 'Pesanan',
};
const tasks = ['kebutuhan', 'peluang', 'ai', 'kolaborasi', 'pesanan'];

function Wordmark({ navigate }) {
  return <button className="brand" onClick={() => navigate('beranda')} aria-label="PeluangAI, ke beranda">
    <Icon name="brand" /><span>Peluang<b>AI</b></span>
  </button>;
}

function Theme() {
  const [theme, setTheme] = useState('system');
  useEffect(() => {
    try {
      const stored = localStorage.getItem('peluang-theme');
      if (stored === 'light' || stored === 'dark') setTheme(stored);
    } catch (error) {
      if (error.name !== 'SecurityError') throw error;
    }
  }, []);
  useEffect(() => {
    const system = window.matchMedia('(prefers-color-scheme: light)');
    function apply() {
      document.documentElement.dataset.theme = theme === 'system' ? (system.matches ? 'light' : 'dark') : theme;
      document.dispatchEvent(new Event('themechange'));
    }
    apply();
    system.addEventListener('change', apply);
    return () => system.removeEventListener('change', apply);
  }, [theme]);
  function chooseTheme(id) {
    setTheme(id);
    try {
      localStorage.setItem('peluang-theme', id);
    } catch (error) {
      if (!['SecurityError', 'QuotaExceededError'].includes(error.name)) throw error;
    }
  }
  return <div className="theme-options" role="group" aria-label="Tema tampilan">
    {[['light', 'Terang'], ['system', 'Sistem'], ['dark', 'Gelap']].map(([id, label]) =>
      <button key={id} aria-label={label} title={label} aria-pressed={id === theme} onClick={() => chooseTheme(id)}><Icon name={id} /></button>)}
  </div>;
}

function Menu({ active, navigate }) {
  const dialog = useRef(null);
  const home = active === 'beranda';
  function go(id) {
    dialog.current.close();
    navigate(id);
  }
  return <>
    <button className="menu-toggle" aria-label="Menu" aria-haspopup="dialog" onClick={() => dialog.current.showModal()}><Icon name="menu" /></button>
    <dialog ref={dialog} aria-label="Semua menu" onClick={event => { if (event.target === dialog.current) dialog.current.close(); }}>
      <div className="menu-sheet">
        <div><Wordmark navigate={go} /><button className="menu-toggle" onClick={() => dialog.current.close()} aria-label="Tutup menu"><Icon name="close" /></button></div>
        <nav aria-label="Menu lengkap">
          {[...tasks, 'profil', 'aset', 'akun'].map(id => <button key={id} aria-current={active === id ? 'page' : undefined} onClick={() => go(id)}>
            <SymbolIcon name={id === 'ai' ? 'spark' : id} />{labels[id]}
          </button>)}
          {home && <>
            <a href="#tentang" onClick={() => dialog.current.close()}><SymbolIcon name="info" />Tentang PeluangAI</a>
            <a href="#cara-kerja" onClick={() => dialog.current.close()}><SymbolIcon name="users" />Cara kerja</a>
          </>}
        </nav>
      </div>
    </dialog>
  </>;
}

function Header({ navigate }) {
  const { user } = useAccount();
  return <header className="mast"><div className="column topbar">
    <Wordmark navigate={navigate} />
    <nav aria-label="Navigasi utama">
      <a href="#tentang">Tentang PeluangAI</a>
      <a href="#cara-kerja">Cara kerja</a>
      <button onClick={() => navigate('peluang')}>Cari peluang</button>
      <button onClick={() => navigate('pesanan')}>Pesanan saya</button>
      <button className="nav-ai" onClick={() => navigate('ai')}><SymbolIcon name="spark" />Asisten AI</button>
    </nav>
    <div className="access">
      <AccountStatus onAccount={() => navigate(user ? 'akun' : 'masuk')} />
      <Menu active="beranda" navigate={navigate} />
    </div>
  </div></header>;
}

function Footer({ navigate }) {
  return <footer className="column">
    <Wordmark navigate={navigate} />
    <nav aria-label="Tautan bawah">{['kebutuhan','peluang','profil','aset','kolaborasi','pesanan','akun'].map(id =>
      <button key={id} onClick={() => navigate(id)}>{labels[id]}</button>)}</nav>
    <Theme />
  </footer>;
}

function SignIn({ active, navigate }) {
  const provider = ['peluang', 'profil', 'aset'].includes(active);
  return <div className="entry">
    <div className="entry-art" data-theme="dark">
      <Wordmark navigate={navigate} />
      <div className="entry-message">
        <p>{provider ? 'Ambil bagian sesuai kemampuanmu.' : 'Satu pesanan bisa menghidupi banyak usaha.'}</p>
        <div>{provider ? 'Cari pesanan yang sesuai dengan produk, wilayah, dan waktumu.' : 'Tentukan kebutuhanmu, lalu sepakati pembagiannya bersama usaha lokal.'}</div>
      </div>
    </div>
    <div className="entry-side">
      <div className="entry-tools">
        <button type="button" className="text-button" onClick={() => navigate('beranda')}><SymbolIcon name="arrow" /> Beranda</button>
        <Theme />
      </div>
      <AccountPage destination={active === 'akun' ? undefined : labels[active]} />
    </div>
  </div>;
}

function Desk({ active, navigate, children }) {
  const { user } = useAccount();
  return <div className="desk">
    <div className="mast"><div className="desk-bar column">
      <Wordmark navigate={navigate} />
      <nav className="task-nav" aria-label="Navigasi utama">
        {tasks.map(id => <button key={id} aria-label={labels[id]} aria-current={id === active ? 'page' : undefined} onClick={() => navigate(id)}>
          <SymbolIcon name={id === 'ai' ? 'spark' : id} /><span>{labels[id]}</span>
        </button>)}
      </nav>
      <Theme />
      <button className="desk-account" aria-label={`Masuk sebagai ${user.username}`} title={user.username} onClick={() => navigate('akun')}>
        <span className="identity-mark">{user.username[0].toUpperCase()}</span>
      </button>
      <Menu active={active} navigate={navigate} />
    </div></div>
    <div className="desk-page" tabIndex="-1">{children}</div>
  </div>;
}

export default function Home() {
  return <AccountProvider><Workspace /></AccountProvider>;
}

function Workspace() {
  const { user, status } = useAccount();
  const [route, setRoute] = useState('beranda');
  const [section, requestId] = route.split('/');
  const [prefill, setPrefill] = useState(null);
  const [assetsVersion, setAssetsVersion] = useState(0);
  const main = useRef(null);
  const home = route === 'beranda';
  const signedIn = user && status === 'ready';
  const active = section === 'masuk' && signedIn ? (user.is_admin ? 'aset' : 'kebutuhan') : section;

  useEffect(() => {
    function restore() {
      const id = location.hash.slice(1);
      if (id === 'konten') return;
      setPrefill(null);
      const detail = /^(ai|kebutuhan|peluang|kolaborasi|pesanan)\/[1-9]\d*$/.test(id);
      setRoute(detail || id === 'masuk' || Object.hasOwn(labels, id) ? id : 'beranda');
    }
    restore();
    window.addEventListener('hashchange', restore);
    return () => window.removeEventListener('hashchange', restore);
  }, []);
  useEffect(() => {
    if (active !== 'beranda') {
      window.scrollTo(0, 0);
      main.current.focus({ preventScroll: true });
    }
  }, [active, requestId, user?.username]);
  useGSAP(() => {
    if (home) return;
    const media = gsap.matchMedia();
    media.add('(prefers-reduced-motion: no-preference)', () => {
      gsap.from('.desk-page, .entry-side', { y: 12, opacity: 0.68, duration: 0.32, ease: 'power2.out' });
    });
    return () => media.revert();
  }, { scope: main, dependencies: [active, Boolean(signedIn)], revertOnUpdate: true });

  function navigate(id, draft = null) {
    const url = id === 'beranda' ? '/' : `/#${id}`;
    if (location.pathname + location.hash !== url) window.history.pushState(null, '', url);
    setPrefill(draft);
    setRoute(id);
    window.scrollTo(0, 0);
    main.current.focus({ preventScroll: true });
  }

  return <>
    <a className="skip" href="#konten" onClick={event => {
      event.preventDefault();
      (main.current.querySelector('.desk-page') || main.current).focus();
    }}>Lewati ke konten</a>
    {home && <Header navigate={navigate} />}
    <main id="konten" tabIndex="-1" ref={main} className={home ? undefined : 'workspace'}>
      <div hidden={!home}><Landing visible={home} navigate={navigate} /></div>
      {!home && !signedIn && <SignIn active={active} navigate={navigate} />}
      {!home && signedIn && <Desk active={active} navigate={navigate} key={user.username}>
        {active === 'ai' && <AssistantPage key={requestId} requestId={requestId} />}
        {active === 'akun' && <AccountPage />}
        {active === 'aset' && <><AssetsPage onAssetCreated={() => setAssetsVersion(version => version + 1)} /><AccessPage assetsVersion={assetsVersion} /></>}
        {active === 'profil' && <ProfilesPage />}
        {active === 'kebutuhan' && <RequestsPage key={requestId} requestId={requestId} prefill={prefill} onPrefillUsed={() => setPrefill(null)} />}
        {active === 'peluang' && <OpportunitiesPage key={requestId} requestId={requestId} />}
        {active === 'kolaborasi' && <PlansPage key={requestId} requestId={requestId} />}
        {active === 'pesanan' && <OrdersPage key={requestId} requestId={requestId} />}
      </Desk>}
    </main>
    {home && <Footer navigate={navigate} />}
  </>;
}
