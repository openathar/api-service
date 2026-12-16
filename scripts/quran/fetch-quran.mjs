#!/usr/bin/env node
/**
 * Builds the Qur'an resources served by GET /v1/quran from their licence-clean sources, verbatim.
 * Never edit the generated files by hand — rerun this script.
 *
 *   Arabic      Tanzil Quran Text (Uthmani), https://tanzil.net/download/
 *               Licence https://tanzil.net/docs/text_license (CC BY 3.0, verbatim only:
 *               "CHANGING IT IS NOT ALLOWED"; name "Tanzil Project", link tanzil.net,
 *               keep the copyright block). Stored as the download itself, byte for byte.
 *   Metadata    Tanzil Quran Metadata v1.0, https://tanzil.net/docs/quran_metadata (CC BY 3.0).
 *               Converted to TSV (suras, juz, pages, sajdas); its copyright header is kept.
 *   Editions    QuranEnc.com english_saheeh, german_bubenheim, arabic_moyassar — the editions the
 *               website already uses (web/scripts/fetch-quran.mjs). QuranEnc terms: no modification
 *               incl. footnotes, name the publisher and QuranEnc.com, show the version, keep current.
 *
 * Output (src/main/resources/quran/):
 *   tanzil-uthmani.txt          the Tanzil download, unchanged ("sura|aya|text" + copyright block)
 *   metadata.tsv                sura / juz / page / sajda rows
 *   editions.tsv                one row per edition: key, language, type, title, credit, version,
 *                               lastUpdate, url, fetchedAt
 *   editions/<key>.tsv          sura, aya, text, footnotes — text and footnotes exactly as the
 *                               QuranEnc API returns them; only \ TAB LF CR are escaped (\\ \t \n \r)
 *
 * Usage: node scripts/quran/fetch-quran.mjs   (network: tanzil.net + quranenc.com, ~350 requests)
 * The offline check of the bundled data is QuranServiceTest.
 */
import { mkdir, writeFile } from "node:fs/promises";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const OUT = join(dirname(fileURLToPath(import.meta.url)), "..", "..", "src", "main", "resources", "quran");

const TANZIL_URL =
  "https://tanzil.net/pub/download/index.php?marks=true&sajdah=true&rub=false&alef=false&quranType=uthmani&outType=txt-2&agree=true";
const METADATA_URL = "https://tanzil.net/res/text/metadata/quran-data.xml";

/** Same editions and credits as the website (web/scripts/fetch-quran.mjs). */
const EDITIONS = [
  { key: "english_saheeh", language: "en", type: "translation", credit: "Saheeh International · Noor International Center" },
  { key: "german_bubenheim", language: "de", type: "translation", credit: "Frank Bubenheim & Nadim Elias" },
  { key: "arabic_moyassar", language: "ar", type: "tafsir", credit: "التفسير الميسر · مجمع الملك فهد" },
];

async function get(url, as = "json", attempts = 4) {
  let last;
  for (let i = 1; i <= attempts; i++) {
    try {
      const res = await fetch(url, { headers: { "user-agent": "openathar-api-quran-fetch" } });
      if (res.ok) return as === "json" ? res.json() : res.text();
      last = new Error(`HTTP ${res.status} ${url}`);
    } catch (err) {
      last = err;
    }
    await new Promise((r) => setTimeout(r, 1000 * i));
  }
  throw last;
}

const esc = (s) => s.replace(/\\/g, "\\\\").replace(/\t/g, "\\t").replace(/\n/g, "\\n").replace(/\r/g, "\\r");

function attrs(tag) {
  return Object.fromEntries([...tag.matchAll(/(\w+)="([^"]*)"/g)].map((m) => [m[1], m[2]]));
}

async function tanzilText() {
  const raw = await get(TANZIL_URL, "text");
  const counts = new Map();
  let verses = 0;
  for (const line of raw.split("\n")) {
    const m = /^(\d+)\|(\d+)\|/.exec(line);
    if (!m) continue;
    verses++;
    counts.set(Number(m[1]), Math.max(counts.get(Number(m[1])) ?? 0, Number(m[2])));
  }
  if (verses !== 6236) throw new Error(`Tanzil: expected 6236 verses, got ${verses}`);
  if (!raw.includes("Tanzil Project") || !raw.includes("CHANGING IT IS NOT ALLOWED")) {
    throw new Error("Tanzil: copyright block missing");
  }
  return { raw, counts, version: /Tanzil Quran Text \(([^)]+)\)/.exec(raw)?.[1] ?? "?" };
}

async function metadata(counts) {
  const xml = await get(METADATA_URL, "text");
  const root = attrs(/<quran [^>]*>/.exec(xml)[0]);
  const rows = [
    "# Tanzil Quran Metadata (ver 1.0)",
    `# Copyright ${root.copyright}`,
    "# License: Creative Commons Attribution 3.0 — https://tanzil.net/docs/quran_metadata",
    `# Source: ${METADATA_URL} — converted by scripts/quran/fetch-quran.mjs, do not edit.`,
    "# sura\tindex\tayas\tstart\tname\ttname\tename\ttype\torder\trukus",
    "# juz|page\tindex\tsura\taya",
    "# sajda\tindex\tsura\taya\ttype",
  ];
  const suras = [...xml.matchAll(/<sura [^>]*\/>/g)].map((m) => attrs(m[0]));
  if (suras.length !== 114) throw new Error(`metadata: expected 114 suras, got ${suras.length}`);
  for (const s of suras) {
    if (Number(s.ayas) !== counts.get(Number(s.index))) throw new Error(`metadata: sura ${s.index} verse count differs from the text`);
    rows.push(["sura", s.index, s.ayas, s.start, s.name, s.tname, s.ename, s.type, s.order, s.rukus].join("\t"));
  }
  for (const [tag, expected] of [["juz", 30], ["page", 604]]) {
    const list = [...xml.matchAll(new RegExp(`<${tag} [^>]*/>`, "g"))].map((m) => attrs(m[0]));
    if (list.length !== expected) throw new Error(`metadata: expected ${expected} ${tag} rows, got ${list.length}`);
    for (const x of list) rows.push([tag, x.index, x.sura, x.aya].join("\t"));
  }
  const sajdas = [...xml.matchAll(/<sajda [^>]*\/>/g)].map((m) => attrs(m[0]));
  if (sajdas.length !== 15) throw new Error(`metadata: expected 15 sajdas, got ${sajdas.length}`);
  for (const x of sajdas) rows.push(["sajda", x.index, x.sura, x.aya, x.type].join("\t"));
  return rows.join("\n") + "\n";
}

/** Finds the overview entry {key, title, version: "V1.0.1", date: "dd/mm/yyyy"} in the page's embedded qe-data JSON. */
function findEntry(node, key) {
  if (node && typeof node === "object") {
    if (node.key === key && typeof node.version === "string" && typeof node.date === "string") return node;
    for (const v of Object.values(node)) {
      const hit = findEntry(v, key);
      if (hit) return hit;
    }
  }
  return undefined;
}

/** Version and title per edition; arabic_moyassar is missing from the list, so read the overview page (as the website does). */
async function editionMeta() {
  const list = (await get("https://quranenc.com/api/v1/translations/list")).translations;
  const byKey = new Map(list.map((t) => [t.key, t]));
  let home;
  const out = [];
  for (const e of EDITIONS) {
    const hit = byKey.get(e.key);
    if (hit) {
      out.push({ ...e, title: hit.title, version: hit.version, lastUpdate: new Date(hit.last_update * 1000).toISOString().slice(0, 10) });
      continue;
    }
    if (!home) {
      const html = await get("https://quranenc.com/en/home", "text");
      const json = /<script type="application\/json" id="qe-data">([\s\S]*?)<\/script>/.exec(html);
      if (!json) throw new Error("QuranEnc: overview page has no qe-data block");
      home = JSON.parse(json[1]);
    }
    const entry = findEntry(home, e.key);
    const v = entry && /^V([\d.]+)$/.exec(entry.version);
    const d = entry && /^(\d\d)\/(\d\d)\/(\d{4})$/.exec(entry.date);
    if (!v || !d) throw new Error(`QuranEnc: no version for ${e.key}`);
    out.push({ ...e, title: entry.title, version: v[1], lastUpdate: `${d[3]}-${d[2]}-${d[1]}` });
  }
  return out;
}

async function main() {
  await mkdir(join(OUT, "editions"), { recursive: true });
  const fetchedAt = new Date().toISOString().slice(0, 10);

  const text = await tanzilText();
  await writeFile(join(OUT, "tanzil-uthmani.txt"), text.raw);
  console.log(`✓ Tanzil text (${text.version})`);

  await writeFile(join(OUT, "metadata.tsv"), await metadata(text.counts));
  console.log("✓ Tanzil metadata");

  const metas = await editionMeta();
  const index = ["# key\tlanguage\ttype\ttitle\tcredit\tversion\tlastUpdate\turl\tfetchedAt — generated by scripts/quran/fetch-quran.mjs, do not edit"];
  for (const m of metas) {
    const rows = [];
    for (let s = 1; s <= 114; s++) {
      const json = await get(`https://quranenc.com/api/v1/translation/sura/${m.key}/${s}`);
      if (json.result.length !== text.counts.get(s)) throw new Error(`${m.key} sura ${s}: ${json.result.length} verses, expected ${text.counts.get(s)}`);
      for (const r of json.result) rows.push([s, Number(r.aya), esc(r.translation), esc(r.footnotes ?? "")].join("\t"));
    }
    await writeFile(join(OUT, "editions", `${m.key}.tsv`), rows.join("\n") + "\n");
    index.push([m.key, m.language, m.type, m.title, m.credit, m.version, m.lastUpdate, `https://quranenc.com/en/browse/${m.key}`, fetchedAt].join("\t"));
    console.log(`✓ ${m.key} v${m.version}`);
  }
  await writeFile(join(OUT, "editions.tsv"), index.join("\n") + "\n");
}

await main();
