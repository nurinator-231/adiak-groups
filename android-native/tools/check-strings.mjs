// Fails when a screen asks for a string the AZ dictionary does not have.
//
// Every screen uses I18n.t("English source string"). A typo, or a key that was
// never copied from the web dictionary, silently falls back to English on a
// phone that runs in Azerbaijani - this script catches that before the build.
//
// Usage: node android-native/tools/check-strings.mjs
import { readFileSync, readdirSync, statSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join, relative, resolve } from "node:path";

const here = dirname(fileURLToPath(import.meta.url));
const srcRoot = join(here, "..", "app", "src", "main", "java");
const stringsFile = join(srcRoot, "az", "adiak", "teammaker", "mobile", "i18n", "Strings.kt");

function walk(dir) {
  const out = [];
  for (const name of readdirSync(dir)) {
    const full = join(dir, name);
    if (statSync(full).isDirectory()) out.push(...walk(full));
    else if (name.endsWith(".kt")) out.push(full);
  }
  return out;
}

const unescape = (text) =>
  text
    .replace(/\\"/g, '"')
    .replace(/\\\\/g, "\\")
    .replace(/\\\$/g, "$")
    .replace(/\\n/g, "\n")
    .replace(/\\t/g, "\t");

const strings = readFileSync(stringsFile, "utf8");
const known = new Set();
for (const line of strings.split(/\r?\n/)) {
  const match = /^\s*"((?:[^"\\]|\\.)*)" to "((?:[^"\\]|\\.)*)",\s*$/.exec(line);
  if (match) known.add(unescape(match[1]));
}
if (!known.size) {
  console.error("strings: could not read the AZ map from " + stringsFile);
  process.exit(1);
}

const literal = /\bt\(\s*"((?:[^"\\]|\\.)*)"/g;
const missing = [];
const dynamic = [];
let checks = 0;

for (const file of walk(srcRoot)) {
  if (file === stringsFile) continue;
  const text = readFileSync(file, "utf8");
  const lines = text.split(/\r?\n/);
  lines.forEach((line, index) => {
    for (const match of line.matchAll(literal)) {
      checks++;
      const key = unescape(match[1]);
      if (!known.has(key)) {
        missing.push(`${relative(here, file).replace(/\\/g, "/")}:${index + 1}: ${key}`);
      }
    }
    // t(someVariable) with arguments - reported, not translated, but visible in review.
    for (const match of line.matchAll(/\bt\(\s*([A-Za-z_][\w.]*)\s*,/g)) {
      if (!/^(I18n|it|this)$/.test(match[1])) {
        dynamic.push(`${relative(here, file).replace(/\\/g, "/")}:${index + 1}: t(${match[1]}, …)`);
      }
    }
  });
}

if (missing.length) {
  console.error(`strings: ${missing.length} key(s) missing from the AZ dictionary`);
  for (const line of missing) console.error("  " + line);
  console.error("Add them to assets/js/shared/i18n.js, then run node android-native/tools/gen-strings.mjs");
  process.exit(1);
}

if (dynamic.length) {
  console.log(`strings: ${dynamic.length} dynamic key(s) need a manual look`);
  for (const line of dynamic) console.log("  " + line);
}
console.log(`strings: ${checks} literal key(s) resolved against ${known.size} dictionary entries`);
