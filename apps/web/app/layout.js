import './style.css';
import './workspace.css';
import './accounts.css';
import './product.css';

export const metadata = {
  title: 'PeluangAI',
  description: 'Pesan produk dari beberapa usaha lokal sekaligus atau temukan pesanan yang bisa dikerjakan bersama.',
};

export default function RootLayout({ children }) {
  return <html lang="id"><body>{children}</body></html>;
}
