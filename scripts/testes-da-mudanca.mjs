// Roda só os testes escolhidos pelo sdd-diego (checar), separando por parte do repositório.
// Cada argumento vem no formato "<alvo>:<suite>:<arquivo>" (filtro do .sdd/config.json).
//   python  → pytest com os arquivos (raiz do repositório)
//   backend → ./mvnw -Dtest=<Suite,...> em access-api/
//   web     → vitest run com os arquivos em web/
import { spawnSync } from 'node:child_process';
import { dirname, join, relative } from 'node:path';
import { fileURLToPath } from 'node:url';

const raiz = join(dirname(fileURLToPath(import.meta.url)), '..');
const windows = process.platform === 'win32';

const porAlvo = { python: [], backend: [], web: [] };
for (const arg of process.argv.slice(2)) {
  const [alvo, suite, ...resto] = arg.split(':');
  const arquivo = resto.join(':');
  if (!(alvo in porAlvo)) {
    console.error(`alvo desconhecido: ${alvo}`);
    process.exit(2);
  }
  porAlvo[alvo].push({ suite, arquivo });
}

// No Windows, .cmd (mvnw.cmd, npx) só roda pelo shell; o Python do venv roda direto. Caminhos absolutos
// porque o cmd pode não procurar executáveis na pasta atual (NoDefaultCurrentDirectoryInExePath).
function rodar(comando, args, cwd, { shell = windows } = {}) {
  console.log(`> ${comando} ${args.join(' ')}  (em ${relative(raiz, cwd) || '.'})`);
  const r = spawnSync(comando, args, { cwd, stdio: 'inherit', shell });
  if (r.error) console.error(`não consegui rodar ${comando}: ${r.error.message}`);
  return r.status ?? 1;
}

// roda todos os alvos, mesmo depois de uma falha, para o relatório mostrar todas
let falhou = 0;
const juntar = (codigo) => {
  if (codigo !== 0) falhou = 1;
};
const unicos = (lista) => [...new Set(lista.filter(Boolean))];

// No pytest o que vale é o arquivo. A fumaça vem como "python:<caminho .py>:" (o caminho no lugar da suíte);
// suíte sem arquivo e que não é caminho (nome achado fora de um arquivo de teste) é ignorada
const arquivoPython = (t) => t.arquivo || (t.suite.endsWith('.py') ? t.suite : '');
const semArquivo = porAlvo.python.filter((t) => !arquivoPython(t)).map((t) => t.suite);
if (semArquivo.length) console.log(`suítes python sem arquivo, ignoradas: ${unicos(semArquivo).join(', ')}`);
const python = unicos(porAlvo.python.map(arquivoPython));
if (porAlvo.python.length && !python.length) {
  console.error('pediram testes python, mas nenhum veio com arquivo: nada foi testado');
  juntar(1);
}
if (python.length) {
  const exe = join(raiz, 'face-service', '.venv', ...(windows ? ['Scripts', 'python.exe'] : ['bin', 'python']));
  juntar(rodar(exe, ['-m', 'pytest', '-q', ...python], raiz, { shell: false }));
}

const backend = unicos(porAlvo.backend.map((t) => t.suite));
if (backend.length) {
  const mvnw = join(raiz, 'access-api', windows ? 'mvnw.cmd' : 'mvnw');
  juntar(rodar(mvnw, ['-q', 'test', `-Dtest=${backend.join(',')}`, '-Dsurefire.failIfNoSpecifiedTests=false'], join(raiz, 'access-api')));
}

const web = unicos(porAlvo.web.map((t) => (t.arquivo || t.suite).replace(/^web\//, '')));
if (web.length) {
  juntar(rodar('npx', ['vitest', 'run', ...web], join(raiz, 'web')));
}

process.exit(falhou);
