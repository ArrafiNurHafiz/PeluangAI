const strokes = {
  akun: 'M16 8a4 4 0 1 1-8 0 4 4 0 1 1 8 0ZM4.5 21v-1a6 5 0 0 1 6-5h3a6 5 0 0 1 6 5v1',
  aset: 'm12 2 9 5v10l-9 5-9-5V7Zm-9 5 9 5 9-5m-9 5v10M7.5 4.5l9 5',
  profil: 'M4 11v9h16v-9M2 9l2-6h16l2 6a3.33 3.33 0 0 1-6.67 0 3.33 3.33 0 0 1-6.66 0A3.33 3.33 0 0 1 2 9ZM9 20v-5h6v5',
  kebutuhan: 'M6 3h8l5 5v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Zm7 0v6h6M8 13h7m-7 4h4',
  peluang: 'M21.5 12a9.5 9.5 0 1 1-19 0 9.5 9.5 0 1 1 19 0Zm-5.6-3.9-2.1 5.7-5.7 2.1 2.1-5.7Z',
  kolaborasi: 'M3 10h4v4H3Zm14-7h4v4h-4Zm0 14h4v4h-4ZM7 12h2c4 0 1-7 5-7h3M9 12c4 0 1 7 5 7h3',
  pesanan: 'M4 7h16l1 12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2ZM8 9V6a4 4 0 0 1 8 0v3m-7 5 2 2 4-4',
  plus: 'M5 12h14M12 5v14', exit: 'M10 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h5m6-14 5 5-5 5m-7-5h12',
  lock: 'M6.5 10h11a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-11a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2ZM8 10V7a4 4 0 0 1 8 0v3m-4 4v3',
  eye: 'M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Zm13 0a3 3 0 1 1-6 0 3 3 0 1 1 6 0Z',
  eyeOff: 'M3 3l18 18M6 6.5A15 15 0 0 0 2 12s3.5 7 10 7a11 11 0 0 0 5-1.3M10 5.2c7-1 12 6.8 12 6.8s-.9 1.9-2.5 3.4M10 10a3 3 0 0 0 4 4',
  arrow: 'M4 12h16m-7-7 7 7-7 7', chevron: 'm9 6 6 6-6 6', close: 'm6 6 12 12M6 18 18 6',
  reload: 'M20 4v6h-6M4 20v-6h6M4 9a8.3 8.3 0 0 1 16 1M4 14a8.3 8.3 0 0 0 16 1',
  clock: 'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0ZM12 7v5l3 2', check: 'm4 12 5 5L20 6',
  edit: 'm4 16-1 5 5-1L21 7l-4-4Zm10-10 4 4', calendar: 'M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Zm2-2v4m10-4v4M3 11h18m-14 4h1m4 0h1',
  location: 'M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 0 1 16 0Zm-5 0a3 3 0 1 1-6 0 3 3 0 1 1 6 0Z',
  spark: 'm10 4 2.5 7L19 13l-6.5 2.5L10 22l-2.5-6.5L1 13l6.5-2ZM19 2v6m-3-3h6',
  info: 'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0Zm-9 0v4m0-8v.2', users: 'M12 8a4 4 0 1 1-8 0 4 4 0 1 1 8 0ZM2 20a6 5 0 0 1 12 0m3-15a3.5 3.5 0 0 1 0 7m0 3c3 0 5 2 5 5',
  home: 'M3 10 12 3l9 7v10H15v-6H9v6H3Z', panel: 'M3 4h18v16H3ZM9 4v16',
};

export function SymbolIcon({ name }) {
  return <svg className="icon" aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round"><path d={strokes[name]} /></svg>;
}

const illustrations = {
  peluang: <><circle cx="90" cy="51" r="38" /><circle cx="90" cy="51" r="28" strokeDasharray="1 5" /><path d="M90 8v13m0 60v13M47 51h13m60 0h13" /><path className="wash" d="m107 34-10 24-24 10 10-24Z" /><path d="m83 44 14 14" /></>,
  kolaborasi: <><path d="M65 51h14c21 0 5-26 27-26h7M79 51c21 0 5 26 27 26h7" /><rect x="33" y="35" width="32" height="32" rx="8" className="wash" /><rect x="113" y="12" width="30" height="26" rx="7" /><rect x="113" y="64" width="30" height="26" rx="7" /><path d="m122 25 4 4 8-8m-12 56 4 4 8-8M43 47h12m-12 8h7" /></>,
  pesanan: <><path className="wash" d="M57 40h66l4 47H53Z" /><path d="M75 47V31a15 15 0 0 1 30 0v16m-29 15 10 10 18-19M54 84l10-10m62 10-10-10" /></>,
  profil: <><path d="M57 48v37h66V48M49 37l9-20h64l9 20a10.25 11 0 0 1-20.5 0 10.25 11 0 0 1-20.5 0 10.25 11 0 0 1-20.5 0A10.25 11 0 0 1 49 37Zm20 0 5-20m16 20V17m21 20-5-20" /><path className="wash" d="M70 85V60h16v25m9-25h16v13H95Z" /></>,
  aset: <><path className="wash" d="m90 14 36 19v38L90 90 54 71V33Z" /><path d="m54 33 36 19 36-19M90 52v38M73 24l36 19v14M65 60l12 6" /></>,
  kebutuhan: <><path d="M51 72 66 9l50 12-15 63Z" /><path className="wash" d="M69 25h61v65H69Z" /><path d="M83 41h32m-32 12h32m-32 12h19m-19 12h14" /></>,
};

export function EmptyState({ name, title, description, children }) {
  return <div className="empty-state">
    <svg className="empty-art" viewBox="0 0 180 102" aria-hidden="true" stroke="currentColor" fill="none" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
      <path opacity=".35" d="M28 26v9m-4.5-4.5h9M151 49h12m-6-6v12M32 76h5m-2.5-2.5v5M141 9h5m-2.5-2.5v5" />
      {illustrations[name]}
    </svg>
    <h2>{title}</h2>
    {description && <p>{description}</p>}
    {children}
  </div>;
}
