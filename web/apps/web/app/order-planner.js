import { useState } from 'react';
import { SymbolIcon } from './symbol';

const products = [
  {
    category: 'Nasi kotak', unit: 'kotak', quantity: 300, price: 23000, region: 'Bandung',
    specification: 'Ayam bakar, tumis buncis, sambal terpisah',
    drawing: <>
      <path fill="var(--paperwall)" d="M9 28 6 11l31-7 22 11-3 18Z" />
      <path fill="var(--shade)" d="M5 29 39 21l21 12-1 13-33 9L6 43Z" />
      <path fill="var(--mint)" d="m5 29 34-8 21 12-34 9Z" />
      <path fill="var(--paperwall)" d="M13 31a12 12 0 0 1 24-3q-8 7-24 3Z" />
      <path fill="var(--clay)" d="M34 34q-2-10 8-8l5 2 5-3 3 4-6 3q-4 10-15 2Z" />
      <path d="M26 42v12M18 26l2-1m4-4 2 1m2 5 2-1" />
    </>,
  },
  {
    category: 'Snack rapat', unit: 'kotak', quantity: 100, price: 13000, region: 'Bandung',
    specification: 'Roti keju, risoles sayur, dan air mineral',
    drawing: <>
      <path fill="var(--paperwall)" d="m36 42 1-22 4-6V6h9v8l4 6v22q-8 6-18 0Z" />
      <path fill="var(--mint)" d="M39 5h13v6H39zm-3 19h18v12H36z" />
      <path fill="var(--gold)" d="M6 38Q4 14 23 12q14-1 17 20l-9 10Z" />
      <path d="M12 19q8-3 10 4m-3-10q9 0 11 7" />
      <path fill="var(--clay)" d="M23 42q-3-7 5-10l21-4q9-1 9 7l-2 8-27 5Z" />
      <path fill="var(--paperwall)" d="m5 35 27 6 27-5-3 13-24 6-24-6Z" />
      <path d="M32 41v14" />
    </>,
  },
  {
    category: 'Kemeja', unit: 'potong', quantity: 60, price: 120000, region: 'Solo',
    specification: 'Katun lengan panjang, warna krem',
    drawing: <>
      <path fill="var(--mint)" d="M24 6 10 12 3 44l10 3 5-19-1 25q15 4 30 0l-1-25 5 19 10-3-7-32-14-6Z" />
      <path fill="var(--paperwall)" d="m24 6-3 9 6 6 5-6 5 6 6-6-3-9Z" />
      <path d="m24 6 8 9 8-9m-8 9v40m6-31h7v7l-4 2-3-2ZM5 39l9 3m36 0 9-3" />
    </>,
  },
];

const rupiah = new Intl.NumberFormat('id-ID');
const maxBudget = 100_000_000_000;

function OrderSheet({ product, navigate }) {
  const { category, specification, unit, region } = product;
  const [quantity, setQuantity] = useState(String(product.quantity));
  const [price, setPrice] = useState(String(product.price));
  const total = Number(quantity) * Number(price);
  const valid = [quantity, price].every(value => Number.isInteger(Number(value)) && Number(value) > 0)
    && Number(quantity) <= 100000 && total <= maxBudget;

  function submit(event) {
    event.preventDefault();
    if (valid) navigate('kebutuhan', {
      category, specification, unit, region: event.currentTarget.elements.region.value.trim(),
      quantity: Number(quantity), budget_idr: total,
    });
  }

  return <form className="order-sheet" aria-label={`Anggaran ${category}`} onSubmit={submit}>
    <h3>{category}</h3>
    <p>{specification}</p>
    <label>Wilayah<input name="region" defaultValue={region} required pattern=".*\S.*" maxLength={120} /></label>
    <label>Jumlah ({unit})<input type="number" inputMode="numeric" min="1" max="100000" required value={quantity} onChange={e => setQuantity(e.target.value)} /></label>
    <label>Batas harga per {unit} (Rp)<input type="number" inputMode="numeric" min="1" required value={price} onChange={e => setPrice(e.target.value)} /></label>
    <div className="budget-total">Anggaran maksimal<output>{valid ? `Rp${rupiah.format(total)}` : '—'}</output></div>
    {total > maxBudget && <p className="budget-error" role="alert">Total melebihi Rp{rupiah.format(maxBudget)}. Kurangi jumlah atau batas harga.</p>}
    <button className="button primary" disabled={total > maxBudget}>Lanjut ke draf<SymbolIcon name="arrow" /></button>
  </form>;
}

export default function OrderPlanner({ navigate }) {
  const [selected, setSelected] = useState(products[0]);
  return <section id="anggaran" className="planner column" aria-labelledby="budget-title">
    <div>
      <h2 id="budget-title">Hitung anggaran pesananmu</h2>
      <p>Pilih produk, lalu sesuaikan jumlah dan batas harga per {selected.unit}. Hasilnya adalah batas belanjamu, bukan penawaran dari penyedia.</p>
      <div className="order-menu" role="group" aria-label="Pilih produk">
        {products.map(product => <button key={product.category} aria-pressed={selected === product} onClick={() => setSelected(product)}>
          <svg viewBox="0 0 64 60" aria-hidden="true" stroke="var(--print)" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" fill="none">{product.drawing}</svg>
          {product.category}
          {selected === product && <SymbolIcon name="check" />}
        </button>)}
      </div>
      <p className="planner-note">Di draf, kamu bisa mengubah spesifikasi produk, menentukan jadwal, dan memberi izin pembagian. Penyedia baru bisa melihat permintaan setelah kamu menerbitkannya.</p>
    </div>
    <OrderSheet key={selected.category} product={selected} navigate={navigate} />
  </section>;
}
