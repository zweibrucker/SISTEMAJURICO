// Acesso a API REST do backend Java.

// Mesmos nomes definidos em SecurityConfig.java
const CSRF_COOKIE = 'ESCRITORIO_XSRF';
const CSRF_HEADER = 'X-ESCRITORIO-XSRF';

/** Valor bruto do cookie (sem decodificar: o servidor compara exatamente o mesmo texto). */
function lerCookie(nome) {
  const m = document.cookie.match(new RegExp('(?:^|; )' + nome + '=([^;]*)'));
  return m ? m[1] : null;
}

/** Token anti-CSRF exigido pelo Spring Security em POST/PUT/DELETE. */
async function tokenCsrf(renovar = false) {
  const token = renovar ? null : lerCookie(CSRF_COOKIE);
  if (token) return token;
  return (await (await fetch('/api/auth/csrf')).json()).token;
}

async function request(method, url, body, opcoes = {}) {
  const resp = await enviar(method, url, body, opcoes, false);
  // 403 pode ser token CSRF desatualizado (ex.: apos login/logout): tenta uma vez com token novo
  if (resp.status === 403 && method !== 'GET') {
    return tratar(await enviar(method, url, body, opcoes, true), url);
  }
  return tratar(resp, url);
}

async function enviar(method, url, body, { form = false }, renovarToken) {
  const headers = {};
  if (method !== 'GET') headers[CSRF_HEADER] = await tokenCsrf(renovarToken);

  let payload;
  if (body instanceof FormData) {
    payload = body; // upload de arquivo: o navegador define o Content-Type (multipart) sozinho
  } else if (body && form) {
    headers['Content-Type'] = 'application/x-www-form-urlencoded';
    payload = new URLSearchParams(body);
  } else if (body) {
    headers['Content-Type'] = 'application/json';
    payload = JSON.stringify(body);
  }

  return fetch(url, { method, headers, body: payload });
}

async function tratar(resp, url) {
  // Sessao expirada ou sem login: volta para a tela de login
  if (resp.status === 401 && !url.startsWith('/api/auth/')) {
    location.href = '/login.html';
    return new Promise(() => {});
  }
  if (!resp.ok) {
    let msg = null;
    try { msg = (await resp.json()).erro; } catch { /* sem corpo JSON */ }
    if (!msg && resp.status === 403) msg = 'Acesso negado. Recarregue a página (Ctrl+F5) e tente novamente.';
    throw new Error(msg || `Erro ${resp.status}`);
  }
  const texto = await resp.text();
  return texto ? JSON.parse(texto) : null;
}

/** Nome do arquivo no cabecalho Content-Disposition (prefere o filename* em UTF-8). */
function nomeDoArquivo(resp, padrao) {
  const cd = resp.headers.get('Content-Disposition') ?? '';
  const utf8 = cd.match(/filename\*=UTF-8''([^;]+)/i);
  if (utf8) return decodeURIComponent(utf8[1]);
  const simples = cd.match(/filename="?([^";]+)"?/i);
  return simples ? simples[1] : padrao;
}

/**
 * POST que devolve um arquivo (ex.: documento gerado): baixa no navegador.
 * Retorna os cabecalhos da resposta (ex.: X-Salvo-No-Cliente).
 */
async function baixarArquivo(url, body) {
  const { blob, nome, headers } = await receberArquivo(url, body);
  const link = document.createElement('a');
  link.href = URL.createObjectURL(blob);
  link.download = nome;
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(link.href), 10000);
  return headers;
}

/** POST que devolve um arquivo, sem baixar: { blob, nome, headers } (ex.: abrir o documento gerado para PDF). */
async function receberArquivo(url, body) {
  let resp = await enviar('POST', url, body, {}, false);
  if (resp.status === 403) resp = await enviar('POST', url, body, {}, true);
  if (!resp.ok) await tratar(resp, url); // lanca o erro com a mensagem do servidor
  return { blob: await resp.blob(), nome: nomeDoArquivo(resp, 'documento.docx'), headers: resp.headers };
}

export const MAX_MB = 25; // mesmo limite do servidor

/** Envia um arquivo com campos extras (ex.: descricao). Recusa antes de enviar se passar do limite. */
async function enviarArquivo(url, arquivo, campos = {}) {
  if (!arquivo) throw new Error('Selecione o arquivo.');
  if (arquivo.size > MAX_MB * 1024 * 1024) throw new Error(`O arquivo passa de ${MAX_MB} MB.`);
  const dados = new FormData();
  dados.append('arquivo', arquivo);
  Object.entries(campos).forEach(([k, v]) => { if (v != null && v !== '') dados.append(k, v); });
  return request('POST', url, dados);
}

export const api = {
  baixar: baixarArquivo,
  receber: receberArquivo,
  enviarArquivo,
  get: (url) => request('GET', url),
  post: (url, body) => request('POST', url, body),
  postForm: (url, body) => request('POST', url, body, { form: true }),
  put: (url, body) => request('PUT', url, body),
  patch: (url, body) => request('PATCH', url, body),
  del: (url) => request('DELETE', url),
};
