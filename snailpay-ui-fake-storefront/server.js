// Snail Shoes: a tiny demo store that checks out with Snailpay "Pay in 4".
// No dependencies. Run:  node server.js   (needs Node 18+)
//
// What it shows, in the order a real store has to do it:
//   1. The browser sends the cart; the SERVER prices it from its own catalog (never trust browser prices).
//   2. The server creates a checkout at Snailpay with the secret key and gets a checkout URL.
//   3. The shopper is redirected to Snailpay, pays there, and comes back to /return/<order>.
//   4. The server asks Snailpay what really happened. The redirect's query string is only a hint.

const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

const PORT = Number(process.env.PORT || 4300);
const SNAILPAY_API_URL = (process.env.SNAILPAY_API_URL || 'http://localhost:8080').replace(/\/+$/, '');
const SECRET_KEY = process.env.SNAILPAY_SECRET_KEY || 'sk_test_snail_shoes_demo';
const PUBLIC_URL = (process.env.PUBLIC_URL || `http://localhost:${PORT}`).replace(/\/+$/, '');
const PUBLIC_DIR = path.join(__dirname, 'public');

const PRODUCTS = [
  { id: 'runner', name: 'Trail Runner Sneakers', priceCents: 12999, emoji: '👟', blurb: 'Light, grippy, ready for mud.' },
  { id: 'pack', name: 'Day Pack 20L', priceCents: 7900, emoji: '🎒', blurb: 'Fits a laptop and a lunch.' },
  { id: 'jacket', name: 'Shell Jacket', priceCents: 24950, emoji: '🧥', blurb: 'Waterproof, packs into its pocket.' },
  { id: 'watch', name: 'GPS Watch', priceCents: 60000, emoji: '⌚', blurb: 'Over $500: a first plan goes to review.' },
  { id: 'socks', name: 'Wool Socks (2 pack)', priceCents: 1800, emoji: '🧦', blurb: 'Too small for Pay in 4 on their own.' },
];
const BY_ID = new Map(PRODUCTS.map((p) => [p.id, p]));

// Orders live in memory: fine for a demo, a restart forgets them.
const orders = new Map();

let limits = { minAmountCents: 5000, maxAmountCents: 100000 };
async function loadLimits() {
  try {
    const res = await fetch(`${SNAILPAY_API_URL}/merchant/v1/config`, { headers: auth() });
    if (res.ok) limits = await res.json();
  } catch {
    /* keep the defaults */
  }
}

function auth() {
  return { Authorization: `Bearer ${SECRET_KEY}` };
}

function send(res, status, body, type = 'application/json') {
  res.writeHead(status, { 'Content-Type': type, 'Cache-Control': 'no-store' });
  res.end(type === 'application/json' ? JSON.stringify(body) : body);
}

function readJson(req) {
  return new Promise((resolve, reject) => {
    let data = '';
    req.on('data', (chunk) => {
      data += chunk;
      if (data.length > 20_000) {
        reject(new Error('Body too large'));
        req.destroy();
      }
    });
    req.on('end', () => {
      try {
        resolve(data ? JSON.parse(data) : {});
      } catch (e) {
        reject(e);
      }
    });
  });
}

// Turns [{id, qty}] from the browser into priced items. Only ids and quantities are believed.
function priceCart(cart) {
  if (!Array.isArray(cart) || cart.length === 0 || cart.length > 20) return null;
  const items = [];
  for (const line of cart) {
    const product = BY_ID.get(line?.id);
    const qty = Number(line?.qty);
    if (!product || !Number.isInteger(qty) || qty < 1 || qty > 10) return null;
    items.push({ name: product.name, quantity: qty, unitPriceCents: product.priceCents });
  }
  const amountCents = items.reduce((sum, i) => sum + i.unitPriceCents * i.quantity, 0);
  return { items, amountCents };
}

async function createCheckout(req, res) {
  let body;
  try {
    body = await readJson(req);
  } catch {
    return send(res, 400, { error: 'Bad request' });
  }
  const priced = priceCart(body.cart);
  if (!priced) return send(res, 400, { error: 'Your cart is empty or invalid.' });
  if (priced.amountCents < limits.minAmountCents || priced.amountCents > limits.maxAmountCents) {
    return send(res, 400, {
      error: `Pay in 4 is for orders between $${limits.minAmountCents / 100} and $${limits.maxAmountCents / 100}.`,
    });
  }

  const ref = 'SS-' + crypto.randomBytes(4).toString('hex').toUpperCase();
  const returnUrl = `${PUBLIC_URL}/return/${ref}`;
  let response;
  try {
    response = await fetch(`${SNAILPAY_API_URL}/merchant/v1/checkouts`, {
      method: 'POST',
      headers: { ...auth(), 'Content-Type': 'application/json' },
      body: JSON.stringify({
        orderReference: ref,
        amountCents: priced.amountCents,
        currency: 'USD',
        description: `Snail Shoes order ${ref}`,
        items: priced.items,
        successUrl: returnUrl,
        cancelUrl: returnUrl,
      }),
    });
  } catch {
    return send(res, 502, { error: 'We could not reach Snailpay. Please try again.' });
  }
  if (!response.ok) {
    const detail = await response.text().catch(() => '');
    console.error('Snailpay refused the checkout:', response.status, detail);
    return send(res, 502, { error: 'Snailpay could not start this checkout.' });
  }
  const created = await response.json();
  orders.set(ref, {
    ref,
    checkoutId: created.checkoutId,
    amountCents: priced.amountCents,
    items: priced.items,
    status: 'AWAITING_PAYMENT',
    note: 'Waiting for payment.',
  });
  send(res, 200, { checkoutUrl: created.checkoutUrl });
}

// Never believe the redirect. Ask Snailpay, using the checkoutId WE stored for this order.
async function verifyOrder(order) {
  let response;
  try {
    response = await fetch(`${SNAILPAY_API_URL}/merchant/v1/checkouts/${order.checkoutId}`, { headers: auth() });
  } catch {
    return; // keep the old status; the page can be refreshed
  }
  if (!response.ok) return;
  const s = await response.json();
  if (s.orderReference !== order.ref || s.amountCents !== order.amountCents) return;

  if (s.status === 'COMPLETED' && s.loanStatus === 'ACCEPTED') {
    order.status = 'PAID';
    order.note = 'Paid with Snailpay Pay in 4. We are packing your order.';
  } else if (s.status === 'PENDING_REVIEW') {
    order.status = 'ON_HOLD';
    order.note = 'Snailpay is reviewing your request. We will hold your order until they answer.';
  } else if (s.status === 'DECLINED') {
    order.status = 'NOT_PAID';
    order.note = 'Snailpay could not offer a plan for this order. Nothing was charged.';
  } else if (s.status === 'EXPIRED') {
    order.status = 'NOT_PAID';
    order.note = 'The checkout expired. Nothing was charged.';
  } else if (s.loanStatus === 'APPROVED') {
    order.status = 'PROCESSING';
    order.note = 'Snailpay is confirming your first payment. Refresh in a moment.';
  } else {
    order.status = 'NOT_PAID';
    order.note = 'The payment was not completed. Nothing was charged.';
  }
}

const MIME = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css' };

function serveStatic(res, file) {
  const full = path.join(PUBLIC_DIR, file);
  if (!full.startsWith(PUBLIC_DIR + path.sep) || !fs.existsSync(full)) return send(res, 404, 'Not found', 'text/plain');
  const type = MIME[path.extname(full)] || 'application/octet-stream';
  res.writeHead(200, { 'Content-Type': type });
  fs.createReadStream(full).pipe(res);
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, PUBLIC_URL);
  try {
    if (req.method === 'GET' && url.pathname === '/api/products') {
      return send(res, 200, { products: PRODUCTS, limits });
    }
    if (req.method === 'POST' && url.pathname === '/api/checkout') {
      return await createCheckout(req, res);
    }
    if (req.method === 'GET' && url.pathname.startsWith('/api/orders/')) {
      const order = orders.get(url.pathname.split('/').pop());
      if (!order) return send(res, 404, { error: 'Order not found' });
      if (order.status === 'AWAITING_PAYMENT' || order.status === 'PROCESSING') await verifyOrder(order);
      return send(res, 200, { ref: order.ref, status: order.status, note: order.note, amountCents: order.amountCents, items: order.items });
    }
    // The shopper lands here from Snailpay. Verify on the server, then show the order page.
    if (req.method === 'GET' && url.pathname.startsWith('/return/')) {
      const order = orders.get(url.pathname.split('/').pop());
      if (order) await verifyOrder(order);
      res.writeHead(302, { Location: order ? `/order.html?ref=${order.ref}` : '/' });
      return res.end();
    }
    if (req.method === 'GET') {
      return serveStatic(res, url.pathname === '/' ? 'index.html' : url.pathname.slice(1));
    }
    send(res, 405, { error: 'Method not allowed' });
  } catch (e) {
    console.error(e);
    send(res, 500, { error: 'Something went wrong' });
  }
});

loadLimits().finally(() =>
  server.listen(PORT, () => {
    console.log(`Snail Shoes on ${PUBLIC_URL}  ->  Snailpay API ${SNAILPAY_API_URL}`);
  }),
);
