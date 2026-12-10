// Screenshots of every callproai.in admin screen and the owner sign-up steps, for a redesign brief.
// Read-only: it only opens pages, never clicks a button or submits a form.
//
// SERVER MODE (no one has to sign in). Run it ON the Call Pro AI server, where the service key is:
//
//   SERVICE_ROLE_KEY=... node web-tour-capture.js --server
//
// It asks the server's own auth for a one-time super-admin session (no email is sent), puts it in a
// headless browser, captures everything, and signs that session out at the end. The key and the
// session are never printed or written to disk.
//
// WINDOW MODE (fallback): `node web-tour-capture.js` opens its own "Chrome for Testing" window on
// callproai.in/login with a yellow bar. Sign in IN THAT WINDOW as the super admin. A telecaller or
// company-admin sign-in is signed out again. It waits up to 15 minutes.
//
// Output: ./callpro-web-tour/*.png plus manifest.json (file -> the page it really showed).
// Zip that folder and send it to Claude. Nothing is uploaded from here.
//
// Company admin screens use the DEMO company ("Sunrise Infra (Demo data)"), so they show only sample
// data. Super admin pages show real tenants: their tables and lists are blurred, and emails and phone
// numbers are replaced, before each screenshot. Claude checks every image again before anything is
// published.
const { chromium } = require('playwright');
const fs = require('fs');

const BASE = process.env.TOUR_BASE || 'https://callproai.in'; // TOUR_BASE only for a local test
const DEMO = '?company=de000000-0000-4000-8000-000000000001';
const OUT = 'callpro-web-tour';
const SERVER = process.argv.includes('--server');
// The admin site keeps the login cookie name it had before the move (admin/lib/supabase/url.ts).
const AUTH_COOKIE = 'sb-vxkuvrotingainnyzcyb-auth-token';

const SIGNED_OUT = [['login', '/login'], ['signup', '/signup'], ['telecaller-web-login', '/app']];
const ONBOARD = [ // the owner's guided steps after Google sign-up (OwnerFrame steps 1-3), then setup help
  ['1-company', '/signup/company'], ['2-first-lead', '/signup/company/first-lead'],
  ['3-team', '/signup/company/team'], ['4-setup-help', '/signup/contact'], ['5-app-demo', '/dashboard/app-demo'],
];
const COMPANY = [ // [file name, path] — opened in demo-company scope
  ['today', '/dashboard'], ['action-center', '/dashboard/actions'], ['daily-pulse', '/dashboard/pulse'],
  ['leads', '/dashboard/workspace/leads'], ['pipeline', '/dashboard/workspace/leads/pipeline'],
  ['buyer-projects', '/dashboard/workspace/leads/projects'], ['bulk-leads', '/dashboard/leads'],
  ['lead-setup', '/dashboard/lead-setup'], ['contacts', '/dashboard/contacts'],
  ['calls', '/dashboard/calls'], ['recordings', '/dashboard/recordings'], ['funnel-reports', '/dashboard/reports'],
  ['velocity', '/dashboard/velocity'], ['xray', '/dashboard/xray'], ['team', '/dashboard/salespeople'],
  ['attendance', '/dashboard/attendance'], ['team-health', '/dashboard/health'], ['integrity', '/dashboard/integrity'],
  ['ai-coach', '/dashboard/coach'], ['ai-knowledge', '/dashboard/rag'], ['ads-manager', '/dashboard/ads'],
  ['facebook-leads', '/dashboard/facebook'], ['lead-capture', '/dashboard/capture'], ['lead-routing', '/dashboard/routing'],
  ['whatsapp', '/dashboard/whatsapp'], ['automations', '/dashboard/automations'], ['content-library', '/dashboard/content'],
  ['app-download', '/dashboard/apps'], ['settings', '/dashboard/settings'],
];
const SUPER = [ // [file name, path] — real tenants, masked
  ['all-companies-today', '/dashboard'], ['companies', '/dashboard/platform'], ['platform-hq', '/dashboard/platform/hq'],
  ['create-company', '/dashboard/platform/companies/new'], ['telecallers-add', '/dashboard/platform/telecallers'],
  ['telecaller-activity', '/dashboard/platform/telecallers-activity'], ['all-contacts', '/dashboard/platform/contacts'],
  ['website-enquiries', '/dashboard/platform/enquiries'], ['lead-leaks', '/dashboard/platform/leaks'],
  ['location-demand', '/dashboard/platform/location-interest'], ['recording-storage', '/dashboard/platform/storage'],
  ['ad-cost-by-company', '/dashboard/ads/companies'], ['ad-accounts', '/dashboard/ads/accounts'],
  ['demo-account', '/dashboard/demo'], ['ui-kit', '/dashboard/platform/ui-kit'],
];
const PHONE = ['today', 'leads', 'calls', 'team', 'ai-coach', 'whatsapp', 'settings', 'action-center'];
const DESKTOP = { width: 1440, height: 900 };
const MOBILE = { width: 390, height: 844 };

const MASK = () => {
  const s = document.createElement('style');
  s.textContent = 'main tbody td, main li, main [role="row"], main [role="listitem"] { filter: blur(5px) !important; }';
  document.head.appendChild(s);
  const w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  for (let n; (n = w.nextNode());) {
    n.nodeValue = n.nodeValue
      .replace(/[\w.+-]+@[\w-]+\.[\w.]+/g, 'name@example.com')
      .replace(/(\+?91[\s-]?)?[6-9]\d{4}[\s-]?\d{5}\b/g, '+91 98XXX XXXXX');
  }
};

const manifest = {};
async function shoot(page, url, file, mask) {
  try {
    await page.goto(BASE + url, { waitUntil: 'networkidle', timeout: 90000 });
  } catch { /* slow page: capture what loaded */ }
  await page.waitForTimeout(2000);
  if (mask) await page.evaluate(MASK).catch(() => {});
  await page.screenshot({ path: `${OUT}/${file}.png`, fullPage: true });
  const landed = new URL(page.url());
  const moved = landed.pathname !== new URL(BASE + url).pathname;
  manifest[file] = { asked: url, showed: landed.pathname + landed.search, ...(moved ? { redirected: true } : {}) };
  console.log(moved ? 'ok (redirected)' : 'ok', file, moved ? `-> ${landed.pathname}` : '');
}

// ---- server mode: a one-time super-admin session from the server's own auth --------------------
async function serverSession() {
  const api = (process.env.API_URL || 'https://api.callproai.in').replace(/\/+$/, '');
  const key = process.env.SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
  const email = process.env.TOUR_EMAIL || 'ankitguitarmonk@gmail.com'; // the platform super admin
  if (!key) throw new Error('SERVICE_ROLE_KEY is not set. Pass it from the server env file (never print it).');
  const link = await fetch(`${api}/auth/v1/admin/generate_link`, {
    method: 'POST',
    headers: { apikey: key, Authorization: `Bearer ${key}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'magiclink', email }),
  });
  const lj = await link.json().catch(() => ({}));
  const hashed = lj.hashed_token || (lj.properties && lj.properties.hashed_token);
  if (!link.ok || !hashed) throw new Error(`Could not make a sign-in link (HTTP ${link.status}).`);
  for (const type of ['magiclink', 'email']) {
    const v = await fetch(`${api}/auth/v1/verify`, {
      method: 'POST',
      headers: { apikey: key, 'Content-Type': 'application/json' },
      body: JSON.stringify({ type, token_hash: hashed }),
    });
    const s = await v.json().catch(() => ({}));
    if (v.ok && s.access_token && s.refresh_token) {
      if (!s.expires_at) s.expires_at = Math.floor(Date.now() / 1000) + (s.expires_in || 3600);
      return { api, key, session: s };
    }
  }
  throw new Error('The sign-in link did not turn into a session.');
}

// @supabase/ssr 0.5 cookie: "base64-" + base64url(session JSON), split into .0, .1 … past 3180 chars.
function authCookies(session) {
  const value = 'base64-' + Buffer.from(JSON.stringify(session)).toString('base64url');
  const MAX = 3180;
  const parts = value.length <= MAX ? [[AUTH_COOKIE, value]]
    : Array.from({ length: Math.ceil(value.length / MAX) }, (_, i) => [`${AUTH_COOKIE}.${i}`, value.slice(i * MAX, (i + 1) * MAX)]);
  return parts.map(([name, v]) => ({ name, value: v, url: BASE, sameSite: 'Lax', secure: BASE.startsWith('https:') }));
}

async function signOutServer(auth) {
  await fetch(`${auth.api}/auth/v1/logout?scope=local`, {
    method: 'POST', headers: { apikey: auth.key, Authorization: `Bearer ${auth.session.access_token}` },
  }).catch(() => {});
}

// ---- window mode: a person signs in, in the script's own window -------------------------------
const BAR = (msg, bad) => {
  let b = document.getElementById('tour-bar');
  if (!b) {
    b = document.createElement('div');
    b.id = 'tour-bar';
    b.style.cssText = 'position:fixed;top:0;left:0;right:0;z-index:2147483647;padding:14px;'
      + 'font:600 18px system-ui;text-align:center;';
    document.body.appendChild(b);
  }
  b.style.background = bad ? '#ffd6d6' : '#fff3b0';
  b.style.color = '#111';
  b.textContent = msg;
};

async function signOut(ctx, page, msg) {
  console.log(msg);
  await ctx.clearCookies();
  await page.evaluate(() => { try { localStorage.clear(); sessionStorage.clear(); } catch {} }).catch(() => {});
  await page.goto(BASE + '/login').catch(() => {});
  await page.evaluate(BAR, msg, true).catch(() => {});
}

async function waitForSuperAdmin(ctx, page) {
  await ctx.clearCookies();
  await page.goto(BASE + '/login').catch(() => {});
  await page.evaluate(() => { try { localStorage.clear(); sessionStorage.clear(); } catch {} }).catch(() => {});
  await page.reload().catch(() => {});
  await page.bringToFront();
  const ask = 'Sign in HERE, in this window, as the super admin. The script is waiting.';
  console.log('A "Chrome for Testing" window is open on callproai.in/login.');
  console.log('Sign in THERE as the super admin. Waiting up to 15 minutes ...');
  const end = Date.now() + 15 * 60 * 1000;
  while (Date.now() < end) {
    await page.waitForTimeout(3000);
    const url = page.url();
    if (/\/app(\/|$|\?)/.test(new URL(url).pathname + '/')) {
      await signOut(ctx, page, 'That was a telecaller account. Signed it out. Sign in as the SUPER ADMIN.');
      continue;
    }
    if (/\/dashboard/.test(url)) {
      if (await isSuperAdmin(page)) return true;
      await signOut(ctx, page, 'That account is not the super admin. Signed it out. Sign in as the SUPER ADMIN.');
      continue;
    }
    await page.evaluate(BAR, ask, false).catch(() => {});
  }
  return false;
}

async function isSuperAdmin(page) {
  await page.goto(BASE + '/dashboard/platform', { waitUntil: 'networkidle', timeout: 90000 }).catch(() => {});
  return /\/dashboard\/platform/.test(page.url());
}

// ---- the tour ----------------------------------------------------------------------------------
async function capture(page) {
  for (const [f, p] of SUPER) await shoot(page, p, `super-${f}-desktop`, true);
  for (const [f, p] of ONBOARD) await shoot(page, p, `onboard-${f}-desktop`, false);
  for (const [f, p] of COMPANY) await shoot(page, p + DEMO, `company-${f}-desktop`, false);
  await page.setViewportSize(MOBILE);
  for (const [f, p] of ONBOARD) await shoot(page, p, `onboard-${f}-phone`, false);
  for (const [f, p] of COMPANY.filter(([f]) => PHONE.includes(f))) await shoot(page, p + DEMO, `company-${f}-phone`, false);
  await shoot(page, '/dashboard', 'super-all-companies-today-phone', true);
}

async function captureSignedOut(browser) {
  for (const [vp, viewport] of [['desktop', DESKTOP], ['phone', MOBILE]]) {
    const ctx = await browser.newContext({ viewport, locale: 'en-IN', timezoneId: 'Asia/Kolkata' });
    const page = await ctx.newPage();
    for (const [f, p] of SIGNED_OUT) await shoot(page, p, `public-${f}-${vp}`, false);
    await ctx.close();
  }
}

async function runServer() {
  const browser = await chromium.launch({ headless: true });
  await captureSignedOut(browser);
  const auth = await serverSession();
  try {
    const ctx = await browser.newContext({ viewport: DESKTOP, locale: 'en-IN', timezoneId: 'Asia/Kolkata' });
    await ctx.addCookies(authCookies(auth.session));
    const page = await ctx.newPage();
    if (!(await isSuperAdmin(page))) throw new Error(`The session did not open the super admin pages (landed on ${new URL(page.url()).pathname}).`);
    console.log('Super admin session works. Capturing now.');
    await capture(page);
    await ctx.close();
  } finally {
    await signOutServer(auth);
    await browser.close();
  }
}

async function runWindow() {
  const ctx = await chromium.launchPersistentContext('.callpro-tour-profile', {
    headless: false, viewport: DESKTOP, locale: 'en-IN', timezoneId: 'Asia/Kolkata',
    args: ['--disable-blink-features=AutomationControlled'],
  });
  const page = ctx.pages()[0] || await ctx.newPage();
  if (!(await waitForSuperAdmin(ctx, page))) {
    console.log('No super admin sign-in within 15 minutes. Nothing captured. Run it again.');
    await ctx.close();
    process.exit(1);
  }
  console.log('Super admin signed in. Capturing now; do not touch the window.');
  await capture(page);
  await ctx.close();
  const browser = await chromium.launch({ headless: true });
  await captureSignedOut(browser);
  await browser.close();
}

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  try {
    await (SERVER ? runServer() : runWindow());
  } catch (e) {
    console.log('Stopped:', e.message);
    process.exitCode = 1;
  }
  fs.writeFileSync(`${OUT}/manifest.json`, JSON.stringify(manifest, null, 2));
  const n = Object.keys(manifest).length;
  console.log(`Done: ${n} screenshots in ${OUT}/. Zip that folder and send it to Claude.`
    + (SERVER ? '' : ' You can delete .callpro-tour-profile afterwards.'));
})();
