// node docs/publikasi/terbitkan.mjs — terbitkan HTML mandiri dan PDF dari sumber yang sama.
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { homedir, tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const docs = fileURLToPath(new URL('../', import.meta.url));
const web = join(docs, '../apps/web');
const { chromium } = createRequire(join(web, 'package.json'))('@playwright/test');
const source = join(docs, 'PeluangAI.archify.json');
const cli = process.env.ARCHIFY_CLI || join(homedir(), '.agents/skills/archify/bin/archify.mjs');
const staging = mkdtempSync(join(tmpdir(), 'peluang-'));
const draft = join(staging, 'PeluangAI.html');
const asset = (file, mime) => `data:${mime};base64,${readFileSync(file).toString('base64')}`;
const logo = asset(join(web, 'app/icon.svg'), 'image/svg+xml');
const image = asset(new URL('nasi-kotak.svg', import.meta.url), 'image/svg+xml');
const fonts = ['inter', 'inter-bold'].map((name, i) => {
  const url = asset(join(web, `public/visual/${name}.woff2`), 'font/woff2');
  return `@font-face{font-family:Inter;font-weight:${i ? 700 : 400};src:url(${url})}`;
});
const css = fonts.join('\n') + readFileSync(new URL('cerita.css', import.meta.url), 'utf8');

// Ekspor hanya isi hasil finalize. Kontrol editor, skrip, dan kredit promosi bukan isi cerita.
function reader({ logo, image, css, scope }) {
  const make = (tag, text) => {
    const el = document.createElement(tag);
    if (text) el.textContent = text;
    return el;
  };
  const heading = document.querySelector('h1');
  const summary = document.querySelector('#answer .verdict');
  const title = `PeluangAI — ${heading.textContent}`;
  document.documentElement.lang = 'id';
  for (const name of document.documentElement.getAttributeNames()) if (name !== 'lang') document.documentElement.removeAttribute(name);
  const icon = make('link');
  icon.rel = 'icon';
  icon.href = logo;
  document.head.replaceChildren(document.querySelector('[charset]'), document.querySelector('[name=viewport]'), make('title', title), icon, make('style', css));
  for (const [key, value] of Object.entries({description:summary.textContent,'og:title':title,'og:description':summary.textContent,'og:type':'article','og:locale':'id_ID'})) {
    const el = make('meta');
    el.setAttribute(key.startsWith('og:') ? 'property' : 'name', key);
    el.content = value;
    document.head.append(el);
  }
  const mast = make('header');
  const mark = make('img');
  mark.src = logo;
  mark.alt = '';
  mast.append(mark, make('b', 'PeluangAI'), make('span', scope));
  const main = make('main');
  const intro = make('div');
  intro.append(heading, summary);
  const lunch = make('img');
  lunch.alt = 'Nasi kotak berisi ayam bakar, sambal, dan lalapan.';
  lunch.src = image;
  intro.append(lunch);
  const groups = [['cerita'], ['hitungan', 'sepakat'], ['kendala', 'keputusan'], ['asisten', 'ide', 'diskusi']];
  if (document.querySelectorAll('.board > section:not(#answer)').length !== groups.flat().length) throw Error('Periksa susunan cerita');
  for (const ids of groups) {
    const chapter = make('article');
    if (ids.includes('cerita')) chapter.append(intro);
    for (const id of ids) {
      const panel = document.getElementById(id);
      const section = make('section');
      section.id = id;
      section.append(panel.querySelector('h2'), ...panel.querySelectorAll('.block > p, table, .steps, .text-list'));
      chapter.append(section);
    }
    main.append(chapter);
  }
  document.body.replaceChildren(mast, main);
  for (const el of document.querySelectorAll('[class], tr[id], li[id]')) {
    el.removeAttribute('class');
    el.removeAttribute('id');
  }
  return '<!doctype html>\n' + document.documentElement.outerHTML;
}

let browser;
try {
  const { meta, answer } = JSON.parse(readFileSync(source));
  assert.equal(meta.feedback_links, false);
  execFileSync(process.execPath, [cli, 'finalize', 'explainer', source, draft, '--no-update-notice', '--json'], { stdio: 'inherit' });
  const executablePath = process.env.CHROME_BIN || [chromium.executablePath(), '/usr/bin/google-chrome-stable'].find(existsSync);
  browser = await chromium.launch({executablePath});
  const page = await browser.newPage({offline:true, javaScriptEnabled:false});
  await page.goto(pathToFileURL(draft).href);
  const html = await page.evaluate(reader, { logo, image, css, scope:answer.scope });
  assert.doesNotMatch(html, /archify|colophon|turn anything you want|<script|file:\/\//i);
  await page.setContent(html);
  await page.emulateMedia({media:'print'});
  await page.evaluate(() => document.fonts.ready);
  const pdf = await page.pdf({printBackground:true, preferCSSPageSize:true, tagged:true, outline:true});
  const info = execFileSync('pdfinfo', ['-'], {input:pdf, encoding:'utf8', env:{...process.env, LC_ALL:'C'}});
  assert.doesNotMatch(info, /archify/i);
  assert.match(info, /^Pages:\s*4$/m, 'Periksa tata letak empat halaman');
  writeFileSync(join(docs, 'PeluangAI.html'), html);
  writeFileSync(join(docs, 'PeluangAI.pdf'), pdf);
} finally {
  await browser?.close();
  rmSync(staging, {recursive:true, force:true});
}
