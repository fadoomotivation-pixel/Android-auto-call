// Screenshots of every callproai.in admin screen, for a redesign brief.
// Read-only: it only opens pages, never clicks a button or submits a form.
//
//   npm i playwright && npx playwright install chromium
//   node web-tour-capture.js
//
// A browser window opens on callproai.in/login. Sign in there by hand as the super admin.
// The script waits up to 5 minutes for the dashboard, then captures everything into
// ./callpro-web-tour/. Zip that folder and send it to Claude. Nothing is uploaded from here.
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

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const ctx = await chromium.launchPersistentContext('.callpro-tour-profile', {
    headless: false, viewport: { width: 1440, height: 900 }, locale: 'en-IN', timezoneId: 'Asia/Kolkata',
    args: ['--disable-blink-features=AutomationControlled'],
  });
  const page = ctx.pages()[0] || await ctx.newPage();
  await page.goto(BASE + '/login');
  console.log('Sign in in the browser window. Waiting up to 5 minutes for /dashboard ...');
  await page.waitForURL(/\/dashboard/, { timeout: 300000 });

  for (const [f, p] of SUPER) await shoot(page, p, `super-${f}-desktop`, true);
  for (const [f, p] of COMPANY) await shoot(page, p + DEMO, `company-${f}-desktop`, false);

  await page.setViewportSize({ width: 390, height: 844 });
  for (const [f, p] of COMPANY.filter(([f]) => PHONE.includes(f))) await shoot(page, p + DEMO, `company-${f}-phone`, false);
  await shoot(page, '/dashboard', 'super-all-companies-today-phone', true);

  await ctx.close();
  console.log(`Done. Zip the ${OUT} folder and send it to Claude. You can delete .callpro-tour-profile afterwards.`);
})();
