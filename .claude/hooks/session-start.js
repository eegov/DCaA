// Хук SessionStart. Всё, что скрипт печатает, Claude Code и Codex (.codex/hooks.json) добавляют в контекст
// в начале сессии.
// Зачем: агент сразу видит ветку, незакоммиченные правки и активные OpenSpec-изменения
// и не работает по устаревшей картине. Раньше для этого была строка в правилах, которую агент пропускал.
// На node, а не на bash: node хукам нужен и так (guard.js), а bash на Windows в PATH у разных людей разный.
const { execSync } = require('node:child_process');

function run(command, cwd) {
  try {
    return execSync(command, { cwd, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trimEnd();
  } catch {
    return null;
  }
}

// Codex не задаёт CLAUDE_PROJECT_DIR, тогда корень проекта берётся из git.
const root = process.env.CLAUDE_PROJECT_DIR || run('git rev-parse --show-toplevel');
if (!root) process.exit(0);

const branch = run('git branch --show-current', root);
// Не репозиторий или нет git: печатать нечего.
if (branch === null) process.exit(0);
console.log(`Текущая ветка: ${branch}`);
if (branch === 'master' || branch === 'dev') {
  console.log('ВНИМАНИЕ: перед правками создай ветку от dev: git switch -c feature/<имя> dev');
}

console.log('Незакоммиченные изменения:');
console.log((run('git status --short', root) || '').split('\n').slice(0, 20).join('\n'));

console.log('Активные OpenSpec-изменения:');
console.log(run('openspec list', root) ?? '(openspec CLI не найден: npm i -g @fission-ai/openspec@1.16.0)');
