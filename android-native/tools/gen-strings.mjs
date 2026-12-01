// Generates the Android AZ dictionary from the web client's translation maps.
//
// The web app is the single source of truth for every translation: keys are
// English sentences, values are Azerbaijani. The dictionary is split over
// assets/js/shared/i18n.js (`const AZ = {...}`) and one
// `Object.assign(AZ, {...})` block per app module (pages/extras/pres/studio/live).
// Merging them keeps both clients saying the same thing and removes the English
// fallback the phase 1 build still had.
//
// Usage: node android-native/tools/gen-strings.mjs [--check]
//   --check  fail when Strings.kt is out of date instead of rewriting it
import { readFileSync, readdirSync, writeFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join, resolve } from "node:path";

const here = dirname(fileURLToPath(import.meta.url));
const repo = resolve(here, "..", "..");
const appDir = join(repo, "assets", "js", "app");
const sharedFile = join(repo, "assets", "js", "shared", "i18n.js");
const outFile = join(here, "..", "app", "src", "main", "java", "az", "adiak", "teammaker", "mobile", "i18n", "Strings.kt");

// Strings the native client needs that the web dictionary does not contain yet.
// Keep this list tiny and delete entries once the web map has the same key.
const nativeOnly = {
  "Your total is now {total}": "Ümumi xalınız indi {total}",
  "Saved": "Yadda saxlanıldı",
  "Wrong password": "Parol yanlışdır",
  "Password changed": "Parol dəyişdirildi",
  "Points this week": "Bu həftə qazanılan xal",
  "Points history": "Xalların tarixçəsi",
  "Name": "Ad",
  "{n} points": "{n} xal",
  "Repeat password": "Parolu təkrarla",
  "No group": "Qrupsuz",
  "Pick": "Seç",
  "Name must be 2 to 30 characters": "Ad 2-30 simvol olmalıdır",
  "Something went wrong. Please try again.": "Nəsə səhv getdi. Yenidən cəhd edin.",
  "Profile": "Profil",
  "New password": "Yeni parol",
  "Type your class group number": "Akademik qrup nömrənizi yazın",
  "No tags yet": "Hələ tag yoxdur",
  "Copy": "Kopyala",
  "Copied": "Kopyalandı",
  "Total": "Cəmi",
  "Add photo": "Şəkil əlavə et",
  "Change photo": "Şəkli dəyiş",
  "Remove photo": "Şəkli sil",
  "Photo updated": "Şəkil yeniləndi",
  "Photo removed": "Şəkil silindi",
  "Could not read the image": "Şəkli oxumaq mümkün olmadı",
};

/** Reads the object literal that starts at [open] (the index of `{`). */
function readObject(text, open, where) {
  let depth = 0;
  let quote = null;
  let escaped = false;
  for (let i = open; i < text.length; i++) {
    const ch = text[i];
    if (quote) {
      if (escaped) escaped = false;
      else if (ch === "\\") escaped = true;
      else if (ch === quote) quote = null;
      continue;
    }
    if (ch === '"' || ch === "'" || ch === "`") {
      quote = ch;
      continue;
    }
    if (ch === "{") depth++;
    else if (ch === "}") {
      depth--;
      if (depth === 0) {
        const body = text.slice(open, i + 1);
        try {
          return eval("(" + body + ")"); // dev tool: the input is our own source file
        } catch (error) {
          throw new Error(`${where}: cannot read object literal (${error.message})`);
        }
      }
    }
  }
  throw new Error(`${where}: object literal is not closed`);
}

/** Collects every AZ entry, in file order, so later modules can override earlier ones. */
function collect() {
  const merged = new Map();
  const add = (object, where) => {
    for (const [key, value] of Object.entries(object)) {
      if (typeof value === "string" && value.trim()) merged.set(key, value);
    }
    return where;
  };

  const shared = readFileSync(sharedFile, "utf8");
  const azAt = shared.search(/const\s+AZ\s*=/);
  if (azAt < 0) throw new Error("i18n.js: AZ map not found");
  add(readObject(shared, shared.indexOf("{", azAt), "i18n.js"), "i18n.js");

  const files = readdirSync(appDir).filter((name) => name.endsWith(".js")).sort();
  for (const name of files) {
    const text = readFileSync(join(appDir, name), "utf8");
    const pattern = /Object\.assign\(\s*AZ\s*,\s*\{/g;
    for (const match of text.matchAll(pattern)) {
      const open = text.indexOf("{", match.index + match[0].length - 1);
      add(readObject(text, open, name), name);
    }
  }

  for (const [key, value] of Object.entries(nativeOnly)) {
    if (!merged.has(key)) merged.set(key, value);
  }
  return merged;
}

const placeholders = (text) => [...text.matchAll(/\{([\w.-]+)\}/g)].map((m) => m[1]).sort().join(",");

const kotlinString = (text) =>
  text
    .replace(/\\/g, "\\\\")
    .replace(/"/g, '\\"')
    .replace(/\$/g, "\\$")
    .replace(/\r/g, "")
    .replace(/\n/g, "\\n")
    .replace(/\t/g, "\\t");

const merged = collect();

const problems = [];
for (const [key, value] of merged) {
  if (placeholders(key) !== placeholders(value)) {
    problems.push(`placeholder mismatch: "${key}" -> "${value}"`);
  }
}
if (problems.length) {
  console.error(`strings: ${problems.length} problem(s)`);
  for (const line of problems) console.error("  " + line);
  process.exit(1);
}

const keys = [...merged.keys()].sort((a, b) => a.localeCompare(b, "en"));
const entries = keys.map((key) => `        "${kotlinString(key)}" to "${kotlinString(merged.get(key))}",`);

const source = `package az.adiak.teammaker.mobile.i18n

/*
 * AZ / EN strings. Generated by android-native/tools/gen-strings.mjs from
 * assets/js/shared/i18n.js and the Object.assign(AZ, ...) blocks of the web app.
 * Do not edit by hand: run the generator instead.
 *
 * Keys are the English source strings the web client uses, values are the
 * Azerbaijani translations from the same files, so both clients always say the
 * same thing. ${keys.length} entries.
 */

enum class Lang(val code: String) {
    Az("az"),
    En("en"),
}

object I18n {

    @Volatile
    var lang: Lang = Lang.Az

    /** Source string for [key] in the current language, with {name} placeholders filled. */
    fun t(key: String, vararg args: Pair<String, String>): String {
        var out = if (lang == Lang.Az) Az[key] ?: key else key
        for ((name, value) in args) out = out.replace("{" + name + "}", value)
        return out
    }

    /** True when the AZ map already has this exact source string. */
    fun known(key: String): Boolean = Az.containsKey(key)

    /** Every source string the client can translate. */
    val keys: Set<String> get() = Az.keys
}

private val Az: Map<String, String> = mapOf(
${entries.join("\n")}
)
`;

const check = process.argv.includes("--check");
const current = (() => {
  try {
    return readFileSync(outFile, "utf8");
  } catch {
    return "";
  }
})();

if (current === source) {
  console.log(`strings: up to date (${keys.length} keys)`);
  process.exit(0);
}
if (check) {
  console.error(`strings: Strings.kt is stale, run node android-native/tools/gen-strings.mjs (${keys.length} keys)`);
  process.exit(1);
}
writeFileSync(outFile, source, "utf8");
console.log(`strings: wrote ${keys.length} keys to Strings.kt`);
