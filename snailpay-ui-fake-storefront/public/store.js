// Browser side of the demo store. Prices shown here are for display only:
// the server re-prices the cart from its own catalog before talking to Snailpay.
const money = (cents) => (cents / 100).toLocaleString('en-US', { style: 'currency', currency: 'USD' });
const el = (id) => document.getElementById(id);
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

let products = [];
let limits = { minAmountCents: 5000, maxAmountCents: 100000 };
let cart = loadCart();

function loadCart() {
  try {
    return JSON.parse(localStorage.getItem('cart') || '[]').filter((l) => l && typeof l.id === 'string' && Number.isInteger(l.qty));
  } catch {
    return [];
  }
}
const saveCart = () => { try { localStorage.setItem('cart', JSON.stringify(cart)); } catch { /* private mode */ } };

const total = () => cart.reduce((sum, l) => sum + (products.find((p) => p.id === l.id)?.priceCents ?? 0) * l.qty, 0);
const eligible = (cents) => cents >= limits.minAmountCents && cents <= limits.maxAmountCents;
// "from": when the total doesn't split evenly, payment 1 is a few cents higher.
const perPayment = (cents) => `4 payments from ${money(Math.floor(cents / 4))}`;

function renderProducts() {
  el('products').innerHTML = products.map((p) => `
    <div class="card product">
      <div class="pic">${esc(p.emoji)}</div>
      <h3>${esc(p.name)}</h3>
      <div class="muted">${esc(p.blurb)}</div>
      <div class="price">${money(p.priceCents)}</div>
      <div class="snail">${eligible(p.priceCents) ? `or ${perPayment(p.priceCents)} with Snailpay` : '&nbsp;'}</div>
      <button class="primary" data-add="${esc(p.id)}">Add to cart</button>
    </div>`).join('');
}

function renderCart() {
  const lines = cart.map((l) => {
    const p = products.find((x) => x.id === l.id);
    return p ? `<div class="line"><span>${esc(p.name)} × ${l.qty}</span><span>${money(p.priceCents * l.qty)}
      <button data-remove="${esc(l.id)}" aria-label="Remove ${esc(p.name)}">✕</button></span></div>` : '';
  }).join('');
  const cents = total();
  el('cart').innerHTML = lines
    ? `${lines}<div class="total"><span>Total</span><span>${money(cents)}</span></div>
       ${eligible(cents) ? `<p class="snail">${perPayment(cents)} with Snailpay, no interest</p>` : ''}`
    : '<p class="muted">Your cart is empty.</p>';
  el('pay').disabled = !lines || !eligible(cents);
  el('hint').textContent = lines && !eligible(cents)
    ? `Pay in 4 is for orders from ${money(limits.minAmountCents)} to ${money(limits.maxAmountCents)}.`
    : 'Test cards: 4242 pays, 0002 declines, 0341 times out.';
}

document.addEventListener('click', (e) => {
  const add = e.target.closest('[data-add]')?.dataset.add;
  const remove = e.target.closest('[data-remove]')?.dataset.remove;
  if (add) {
    const line = cart.find((l) => l.id === add);
    line ? (line.qty = Math.min(10, line.qty + 1)) : cart.push({ id: add, qty: 1 });
  } else if (remove) {
    cart = cart.filter((l) => l.id !== remove);
  } else {
    return;
  }
  saveCart();
  renderCart();
});

el('pay').addEventListener('click', async () => {
  const button = el('pay');
  const error = el('error');
  error.hidden = true;
  button.disabled = true;
  button.textContent = 'Taking you to Snailpay…';
  try {
    const res = await fetch('/api/checkout', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ cart }),
    });
    const body = await res.json();
    if (!res.ok) throw new Error(body.error || 'Checkout failed');
    window.location.href = body.checkoutUrl;
  } catch (e) {
    error.textContent = e.message;
    error.hidden = false;
    button.textContent = 'Checkout with Snailpay';
    renderCart();
  }
});

fetch('/api/products').then((r) => r.json()).then((data) => {
  products = data.products;
  limits = data.limits;
  // Drop anything in the saved cart that isn't in the catalog any more.
  cart = cart.filter((l) => products.some((p) => p.id === l.id));
  renderProducts();
  renderCart();
});
