// The storefront signs face the reader even when the shop faces the other way.
function Kitchen({ partner: [name, count], color, position, flipped = false, cook }) {
  return <g transform={position}>
    <g className="kitchen" style={{ '--paint': color }}>
      <g transform={flipped ? 'scale(-1 1)' : undefined}>
        <path className="ground" d="M-15 160 157 202 236 162 57 127Z" />
        <path fill="var(--shade)" d="M164 32 218 5v160l-54 29Z" />
        <path fill="var(--print)" d="m176 89 30-15v38l-30 15Z" />
        <path stroke="var(--paperwall)" d="m191 83v34m-13-13 26-13" />
        <path fill="var(--paint)" d="m164 170 54-28v23l-54 29Z" />
        <path fill="var(--paperwall)" d="M0 0 54-26l164 31-54 27Z" />
        <path fill="var(--shade)" d="M16 0 56-18 202 7l-39 17Z" />
        <path fill="var(--paint)" d="m181 43 22-11v22l-22 11Z" />
        <path d="m186 48 12-6m-12 12 12-6" />
        <g transform="matrix(1 .195 0 1 0 0)">
          <path fill="var(--paperwall)" d="M0 0h164v162H0z" />
          <path fill="var(--print)" d="M10 39h144v78H10z" />
          <path stroke="var(--shade)" d="M17 77h47m-44 0v32m37-32v32m56-31h36" />
          <path fill="var(--paperwall)" d="M24 76v-9h9v9zm14 0v-8h12v8zm77 1v-8h11v8zm15 0v-9h10v9z" />
          <g transform="translate(85 84)">
            <path fill="var(--paint)" d="M-24 25q1-24 23-24t24 24" />
            {cook === 'scarf' && <path fill="var(--paperwall)" d="M-17 13Q-21-29-3-29q17 0 18 42l-15 8Z" />}
            <path fill="var(--clay)" d="M-12-12q0-11 12-11t11 12Q11 4 0 6q-12-2-12-18Z" />
            {cook === 'cap' && <path fill="var(--paperwall)" d="M-14-14c-1-13 16-21 25-9l2 8-31 5z" />}
            {cook === 'bun' && <g fill="var(--shade)"><circle cy="-26" r="8" /><path d="M-15-6q-6-19 14-20Q17-26 13-6L2-18Z" /></g>}
            <path d="M-7-8v1m9-1v1M-5-2q3 3 6 0" />
          </g>
          <path fill="var(--shade)" d="M21 100h37v8H21zm3-9h36v9H24zm-2-9h36v9H22z" />
          <path fill="var(--paperwall)" d="M111 107v-9q0-12 16-12t16 12v9Zm-2-10h36m-19-12v-3" />
          <path className="steam" d="M122 81c-8-6 6-7-1-14m12 13c-7-5 6-10 0-16" stroke="var(--paperwall)" />
          <path fill="var(--paint)" d="M0 112h164v50H0z" />
          <path fill="var(--paperwall)" d="M-5 107h174v8H-5zm22 15h130v33H17zM-3-2h170v37H-3z" />
          <path fill="var(--paint)" d="M164 35l54-37v24l-44 39h-14ZM0 35h164l10 26H-10Z" />
          <g strokeWidth="1.6">
            {Array.from({ length: 8 }, (_, i) => <path key={i} fill={i % 2 ? 'var(--paperwall)' : 'var(--paint)'} d={`M${i * 20.5} 35h20.5L${(i + 1) * 23 - 10} 61v2a11.5 9 0 0 1-23 0v-2Z`} />)}
          </g>
          <g transform={flipped ? 'translate(164) scale(-1 1)' : undefined} textAnchor="middle" stroke="none" fill="var(--print)">
            <text x="82" y="24">{name}</text>
            <text x="82" y="146">{count} kotak</text>
          </g>
        </g>
      </g>
    </g>
  </g>;
}

function Delivery() {
  return <g transform="translate(227 352)">
    <g className="scooter">
      <ellipse className="ground" cx="104" cy="117" rx="111" ry="12" />
      {[41, 171].map(x => <g key={x} transform={`translate(${x} 94)`}>
        <circle r="25" fill="var(--print)" stroke="var(--rim)" /><circle r="15" fill="var(--paperwall)" /><circle r="6" fill="var(--shade)" />
      </g>)}
      <path fill="var(--mint)" d="M16 69q11-17 61-15l15 24h32q19-22 10-47l-6-12h19l19 46-26 30H89L73 84H12Z" />
      <path fill="var(--mint)" d="M141 85q4-20 26-20t32 18l-58 2ZM6 79q4-20 32-20h24q13 0 20 20Z" />
      <path fill="var(--shade)" d="M23 68h26m-29 5h26M154 19l22 74" />
      <path fill="var(--print)" stroke="var(--rim)" d="M35 46h49q10 1 7 11H34Z" />
      <path fill="var(--mint)" d="M131 14q8-9 22-7v20l-20-2Z" />
      <path fill="var(--paperwall)" d="M153 7q14 10 0 20Z" />
      <path stroke="var(--rim)" d="M144 17h-24m14 0-6-18" />
      <ellipse fill="var(--paperwall)" cx="124" cy="-3" rx="7" ry="5" />
      <path fill="var(--gold)" d="M9 2h61v44H9zm-3-6h67V7H6Z" />
      <path fill="var(--paperwall)" d="M27 13h25v24H27Z" />
      <path fill="var(--print)" stroke="none" d="M31 22v10h5Zm3-3 6 13h5l-6-13Zm7-2 6 13h4l-6-13Z" />
    </g>
  </g>;
}

export default function Kitchens({ partners }) {
  return <figure className="kitchens">
    <svg viewBox="0 0 660 490" aria-hidden="true" fill="none" stroke="var(--print)" strokeWidth="2.6" strokeLinejoin="round" strokeLinecap="round">
      <defs>
        <g id="planter">
          <path fill="var(--mint)" d="M0 0q-31-8-26-39Q-6-35 0 0Q-13-52 9-57Q16-34 0 0q5-32 28-30Q24-8 0 0" />
          <path fill="var(--clay)" d="M-15-4h31l-5 25H-9Zm-3 0h36v7h-36Z" />
        </g>
      </defs>
      <g className="delivery-routes" stroke="var(--accent)" strokeWidth="3.5" strokeDasharray="6 11">
        <path d="M105 362q-11 65 109 75M327 246v89M544 362q6 70-106 75" />
      </g>
      <use href="#planter" transform="translate(181 145) scale(1.22)" />
      <use href="#planter" transform="translate(489 140)" />
      <Kitchen partner={partners[1]} color="var(--gold)" position="translate(236 38)" cook="cap" />
      <Kitchen partner={partners[0]} color="var(--mint)" position="translate(30 166)" cook="scarf" />
      <Kitchen partner={partners[2]} color="var(--clay)" position="translate(630 166)" cook="bun" flipped />
      <use href="#planter" transform="translate(33 330) scale(.94)" />
      <use href="#planter" transform="translate(624 330) scale(.84)" />
      <Delivery />
    </svg>
    <figcaption>300 nasi kotak dari tiga dapur<span className="sr-only">. {partners.map(([name, count]) => `${name} ${count} kotak`).join(', ')}.</span></figcaption>
  </figure>;
}
