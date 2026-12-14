// Inspect the exact Git objects being prepared. Never echo matched values.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import assert from 'node:assert/strict';

const git = (...args) => execFileSync('git', args, { maxBuffer: 16 * 1024 * 1024 });
const jar = 'gradle/wrapper/gradle-wrapper.jar';
const wrapperHash = 'cb0da6751c2b753a16ac168bb354870ebb1e162e9083f116729cec9c781156b8';
const files = new Set([
  'README.md', 'README.ko.md', 'CONTRIBUTING.md', 'SECURITY.md', 'LICENSE',
  '.gitattributes', '.gitignore', '.githooks/pre-commit', '.githooks/pre-push',
  'gradlew', 'gradlew.bat', 'build.gradle', 'settings.gradle', 'gradle.properties',
  'gradle/wrapper/gradle-wrapper.properties', jar, 'scripts/check-public.mjs',
  'src/main/resources/META-INF/mods.toml', 'src/main/resources/pack.mcmeta',
  'src/main/resources/joinrequests.mixins.json',
  'src/main/resources/assets/joinrequests/lang/en_us.json',
  'src/main/resources/assets/joinrequests/lang/ko_kr.json'
]);

const validPath = p => files.has(p) ||
  /^src\/(?:main|test)\/java\/dev\/joinrequests\/(?:mixin\/)?[A-Z][A-Za-z0-9]*\.java$/.test(p);
const hosts = new Set(['www.apache.org', 'github.com', 'gradle.org', 'services.gradle.org',
  'maven.minecraftforge.net', 'docs.gradle.org', 'docs.minecraftforge.net']);
function inspect(text) {
  const tests = [
    ['local path', /(?:[A-Za-z]:[\\\/]|\/(?:Users|home|mnt)\/)[^ \n]+/i],
    ['address', /\b(?:\d{1,3}\.){3}\d{1,3}\b|(?:[a-f\d]{1,4}:){3,}[a-f\d:]+/i],
    ['account identifier', /\b[a-f\d]{8}(?:-[a-f\d]{4}){3}-[a-f\d]{12}\b|\b\d{17,20}\b/i],
    ['email', /[\w.+-]+@(?!(?:users\.noreply\.github\.com|forge-join-requests\.invalid)\b)[\w.-]+\.[a-z]{2,}/i],
    ['key or credential', /-----BEGIN [A-Z ]*PRIVATE KEY-----|\b(?:gh[pousr]_|github_pat_)[\w-]{16,}|(?:password|api[_-]?key|secret|token)\s*[:=]\s*["']?[\w\/+.-]{6,}/i],
    ['server configuration', /(?:^|\n)\s*(?:server-ip|server-port|rcon\.password|query\.port|level-seed)\s*=/i],
    ['phone', /\b01[016789]-\d{3,4}-\d{4}\b/],
    ['binary data', /\x00|\uFFFD/],
  ];
  const normalized = text.replaceAll('\\:', ':');
  const findings = tests.filter(([, re]) => re.test(normalized.replace(/https?:\/\//g, ''))).map(([s]) => s);
  for (const match of normalized.matchAll(/(?:https?|ssh|ftp):\/\/([^\s/"'<>]+)/gi))
    if (!hosts.has(match[1])) findings.push('unexpected URL host');
  return findings;
}

if (process.argv.includes('--self-test')) {
  for (const sample of [
    ['192', '0', '2', '1'].join('.'), ['someone','example.test'].join('@'),
    'C' + ':\\' + 'local\\example', 'token' + '=' + 'x'.repeat(16),
    ['12345678', 'abcd', '1234', 'abcd', 'a'.repeat(12)].join('-'),
    'https:' + '//example.test/demo', 'server-port' + '=12345', 'a' + '\0' + 'b'
  ]) assert.ok(inspect(sample).length, 'missed test marker');
  for (const path of ['server.properties', 'world/data.json', 'logs/latest.log', '.env', 'config/test.jar'])
    assert.ok(!validPath(path));
  assert.deepEqual(inspect('Minecraft 1.20.1 with Forge 47.4.28'), []);
  console.log('Privacy checks passed synthetic fixtures');
} else {
  const seen = new Set();
  let count = 0;
  function verify(result, label) {
    if (result.length) {
      console.error(label + ': ' + result.join(', '));
      process.exitCode = 1;
    }
  }
  function tree(output) {
    for (const entry of output.toString().split('\0').filter(Boolean)) {
      const [meta, path] = entry.split('\t');
      const fields = meta.split(' ');
      const oid = fields[1] === 'blob' ? fields[2] : fields[1];
      if (!validPath(path) || !/^100(?:644|755)$/.test(fields[0]) || entry.split('\t').length !== 2)
        throw new Error('Unapproved path or mode. Review file names locally.');
      if (seen.has(path + oid)) continue;
      seen.add(path + oid);
      const data = git('cat-file', 'blob', oid);
      if (path === jar) assert.equal(createHash('sha256').update(data).digest('hex'), wrapperHash);
      else verify(inspect(data.toString('utf8')), path);
    }
  }
  tree(git('ls-files', '--stage', '-z'));
  if (process.argv.includes('--history')) {
    for (const oid of git('rev-list', '--all').toString().trim().split(/\s+/).filter(Boolean)) {
      count++;
      tree(git('ls-tree', '-r', '-z', oid));
      verify(inspect(git('show', '-s', '--format=%an <%ae>%n%cn <%ce>%n%B', oid).toString()), 'commit metadata');
    }
  }
  if (!seen.size) throw new Error('Nothing checked');
  console.log('Inspected ' + seen.size + ' file versions, ' + count + ' commits');
}
