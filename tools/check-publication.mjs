import {execFileSync} from 'node:child_process';
import {readFileSync} from 'node:fs';

// Review the actual Git index, not ignored local files. Never print matched secret values.
const files = execFileSync('git', ['ls-files', '-z'], {encoding:'utf8'}).split('\0').filter(Boolean);
const forbidden = /(^|\/)(?:\.private|\.idea|\.gradle|\.kotlin|\.vercel|node_modules|build)(?:\/|$)|(^|\/)local\.properties$|(?:\.jks|\.keystore|\.p12|\.pfx|\.pem|\.key|\.apk|\.aab|\.db(?:-wal|-shm)?)$|(^|\/)\.env(?:\.|$)/i;
const patterns = [
  ['private key', /-----BEGIN (?:RSA |EC |OPENSSH |DSA |ENCRYPTED )?PRIVATE KEY-----/],
  ['GitHub token', /\b(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{40,})\b/],
  ['Google API key', /\bAIza[0-9A-Za-z_-]{35}\b/],
  ['AWS access key', /\b(?:AKIA|ASIA)[A-Z0-9]{16}\b/],
  ['OpenAI API key', /\bsk-(?:proj-|svcacct-)[A-Za-z0-9_-]{30,}/],
  ['literal secret', /(?:password|api[_-]?key|client[_-]?secret|auth[_-]?token)\s*[:=]\s*["'][A-Za-z0-9_+\/=.-]{16,}["']/i],
  ['local user path', /(?:[A-Z]:[\\/]Users[\\/]|\/Users\/|\/home\/)[^\s"'<>]+/i]
];
let failures = 0;
for (const file of files) {
  if (forbidden.test(file)) { console.error(`Forbidden publication path: ${file}`); failures++; continue; }
  if (/\.(png|webp|jpg|jar)$/.test(file)) continue;
  const contents = execFileSync('git', ['show', `:${file}`], {encoding:'utf8',maxBuffer:10*1024*1024});
  for (const [label, pattern] of patterns) {
    if (pattern.test(contents)) { console.error(`Review ${label}: ${file}`); failures++; }
  }
}
const html = readFileSync('landing/index.html', 'utf8');
for (const match of html.matchAll(/(?:src|href)="(\/[^"#]*)"/g)) {
  if (match[1] !== '/') readFileSync(`landing${match[1]}`);
}
JSON.parse(readFileSync('vercel.json', 'utf8'));
console.log(`Reviewed ${files.length} staged files; ${failures} findings. Local landing assets exist.`);
if (failures) process.exitCode = 1;
