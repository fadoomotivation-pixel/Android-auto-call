// Screenshots of every callproai.in admin screen, for a redesign brief.
// Read-only: it only opens pages, never clicks a button or submits a form.
//
//   npm i playwright && npx playwright install chromium
//   node web-tour-capture.js
//
// The script opens ITS OWN browser window (title bar says "Chrome for Testing") on
// callproai.in/login, with a yellow bar on top. Sign in IN THAT WINDOW as the super admin
// (email + password is fine). Signing in in your normal Chrome does nothing for the script.
// It starts signed out every run, so an old telecaller session cannot be picked up. If a
// telecaller or company-admin account signs in, it says so on the bar and signs it out.
// It waits up to 15 minutes, then captures everything into ./callpro-web-tour/.
// Zip that folder and send it to Claude. Nothing is uploaded from here.
//
// Company admin screens use the DEMO company ("Sunrise Infra (Demo data)"), so they show
// only sample data. Super admin pages show real tenants: their tables and lists are
// blurred, and emails and phone numbers are replaced, before each screenshot.
// Claude checks every image again before anything is published.
const { chromium } = require('playwright');
const fs = require('fs');

const BASE = 'https://callproai.in';
const DEMO = '?company=de000000-0000-4000-8000-000000000001';
const OUT = 'callpro-web-tour';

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

async function shoot(page, url, file, mask) {
  try {
    await page.goto(BASE + url, { waitUntil: 'networkidle', timeout: 90000 });
  } catch { /* slow page: capture what loaded */ }
  await page.waitForTimeout(2000);
  if (mask) await page.evaluate(MASK);
  await page.screenshot({ path: `${OUT}/${file}.png`, fullPage: true });
  console.log('ok', file);
}

// A bar on top of the page in the script's own window, so it is never mistaken for
// your normal Chrome. It is drawn only while waiting for sign-in, never on a screenshot.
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

// Waits up to 15 minutes for a super admin sign-in in this window. A telecaller lands on
// /app; a company admin cannot open /dashboard/platform. Both are signed out again.
async function waitForSuperAdmin(ctx, page) {
  await ctx.clearCookies();
  await page.goto(BASE + '/login').catch(() => {});
  await page.evaluate(() => { try { localStorage.clear(); sessionStorage.clear(); } catch {} }).catch(() => {});
  await page.reload().catch(() => {});
  await page.bringToFront();
  const ask = 'Sign in HERE, in this window, as the super admin. The script is waiting.';
  console.log('A "Chrome for Testing" window is open on callproai.in/login.');
  console.log('Sign in THERE as the super admin (email + password is fine). Waiting up to 15 minutes ...');
  const end = Date.now() + 15 * 60 * 1000;
  while (Date.now() < end) {
    await page.waitForTimeout(3000);
    const url = page.url();
    if (/\/app(\/|$|\?)/.test(new URL(url).pathname + '/')) {
      await signOut(ctx, page, 'That was a telecaller account. Signed it out. Sign in as the SUPER ADMIN.');
      continue;
    }
    if (/\/dashboard/.test(url)) {
      await page.goto(BASE + '/dashboard/platform', { waitUntil: 'networkidle', timeout: 90000 }).catch(() => {});
      if (/\/dashboard\/platform/.test(page.url())) return true;
      await signOut(ctx, page, 'That account is not the super admin. Signed it out. Sign in as the SUPER ADMIN.');
      continue;
    }
    await page.evaluate(BAR, ask, false).catch(() => {});
  }
  return false;
}

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const ctx = await chromium.launchPersistentContext('.callpro-tour-profile', {
    headless: false, viewport: { width: 1440, height: 900 }, locale: 'en-IN', timezoneId: 'Asia/Kolkata',
    args: ['--disable-blink-features=AutomationControlled'],
  });
  const page = ctx.pages()[0] || await ctx.newPage();
  if (!(await waitForSuperAdmin(ctx, page))) {
    console.log('No super admin sign-in within 15 minutes. Nothing captured. Run it again.');
    await ctx.close();
    process.exit(1);
  }
  console.log('Super admin signed in. Capturing now; do not touch the window.');

  for (const [f, p] of SUPER) await shoot(page, p, `super-${f}-desktop`, true);
  for (const [f, p] of COMPANY) await shoot(page, p + DEMO, `company-${f}-desktop`, false);

  await page.setViewportSize({ width: 390, height: 844 });
  for (const [f, p] of COMPANY.filter(([f]) => PHONE.includes(f))) await shoot(page, p + DEMO, `company-${f}-phone`, false);
  await shoot(page, '/dashboard', 'super-all-companies-today-phone', true);

  await ctx.close();
  console.log(`Done. Zip the ${OUT} folder and send it to Claude. You can delete .callpro-tour-profile afterwards.`);
})();
