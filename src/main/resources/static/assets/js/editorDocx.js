// Editor de Word (.docx) dentro do sistema, com o SuperDoc (codigo aberto, AGPL).
// O editor carrega do CDN oficial (jsDelivr) com versao fixa e verificacao de integridade (SRI).
// Os documentos NAO saem do computador: o arquivo vem do sistema, e editado no navegador e volta para o sistema.
// A telemetria do SuperDoc fica desligada.
import { api } from './api.js';
import { esc } from './util.js';
import { confirmar, aviso } from './modal.js';
import { usuarioAtual } from './app.js';

const VERSAO = '2.39.0';
const BASE = `https://cdn.jsdelivr.net/npm/superdoc@${VERSAO}/dist-cdn`;
const ARQUIVOS = {
  js: { url: `${BASE}/superdoc.min.js`, sri: 'sha384-9+dVHTJRRpoA89DpCaOL9jHk/3HAFQYq2H/Zoj9m9/5AxW+gGBJ/C7MQEvKpwDRt' },
  css: { url: `${BASE}/superdoc.min.css`, sri: 'sha384-Nfx6RV7FZh1dlL+9iLRE/rCzMNJvjK9nc6OTENVlagClMQdLmOBRy78OKSOfh4rF' },
};
const TIPO_DOCX = 'application/vnd.openxmlformats-officedocument.wordprocessingml.document';

let carregando = null;

/** Carrega o SuperDoc uma vez por pagina. */
function carregarSuperDoc() {
  if (window.SuperDoc) return Promise.resolve();
  carregando ??= new Promise((ok, falha) => {
    const css = Object.assign(document.createElement('link'), {
      rel: 'stylesheet', href: ARQUIVOS.css.url, integrity: ARQUIVOS.css.sri, crossOrigin: 'anonymous',
    });
    document.head.appendChild(css);
    const js = Object.assign(document.createElement('script'), {
      src: ARQUIVOS.js.url, integrity: ARQUIVOS.js.sri, crossOrigin: 'anonymous',
    });
    js.onload = () => ok();
    js.onerror = () => {
      carregando = null;
      js.remove();
      falha(new Error('Não foi possível carregar o editor. Ele precisa de internet para abrir.'));
    };
    document.head.appendChild(js);
  });
  return carregando;
}

/**
 * Abre o documento da biblioteca no editor em tela cheia.
 * @param {{ id: number, nome: string, nomeOriginal: string, versao: number }} documento
 * @param {() => void} [aoSalvar] chamado depois de cada gravacao
 */
export async function editarDocumento(documento, aoSalvar) {
  const tela = document.createElement('div');
  tela.className = 'editor-docx';
  tela.setAttribute('role', 'dialog');
  tela.setAttribute('aria-modal', 'true');
  tela.innerHTML = `
    <header class="editor-docx-topo">
      <div class="editor-docx-titulo">
        <strong>${esc(documento.nome)}</strong>
        <span class="editor-docx-situacao" data-situacao>Abrindo…</span>
      </div>
      <div class="barra-acoes">
        <button type="button" class="btn" data-fechar-editor>Fechar</button>
        <button type="button" class="btn btn-primario" data-salvar disabled>Salvar</button>
      </div>
    </header>
    <div class="editor-docx-ferramentas" id="sd-ferramentas"></div>
    <div class="editor-docx-area"><div id="sd-documento"></div></div>`;
  document.body.appendChild(tela);
  document.body.classList.add('sem-rolagem');

  const situacao = tela.querySelector('[data-situacao]');
  const botaoSalvar = tela.querySelector('[data-salvar]');
  let editor = null;
  let alterado = false;
  let salvando = false;
  let versao = documento.versao;

  const marcar = (texto, classe = '') => { situacao.textContent = texto; situacao.className = `editor-docx-situacao ${classe}`; };
  const sujar = () => {
    if (!editor || salvando || alterado) return;
    alterado = true;
    marcar('Alterações não salvas', 'pendente');
  };

  async function fechar() {
    if (alterado && !await confirmar({
      titulo: 'Fechar sem salvar?',
      texto: 'As alterações feitas desde o último "Salvar" serão perdidas.',
      botao: 'Fechar sem salvar', perigo: true,
    })) return;
    document.removeEventListener('keydown', aoTeclar, true);
    window.removeEventListener('beforeunload', aoSairDaPagina);
    try { editor?.destroy?.(); } catch { /* o editor pode nao ter terminado de abrir */ }
    tela.remove();
    document.body.classList.remove('sem-rolagem');
  }

  async function salvar() {
    if (!editor || salvando) return;
    salvando = true;
    botaoSalvar.disabled = true;
    marcar('Salvando…');
    try {
      const blob = await editor.export({ triggerDownload: false });
      const arquivo = new File([blob], documento.nomeOriginal, { type: TIPO_DOCX });
      const r = await api.enviarArquivo(`/api/biblioteca/${documento.id}/arquivo`, arquivo);
      versao = r.versao;
      alterado = false;
      marcar(`Salvo às ${new Date().toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })} · versão ${versao}`, 'salvo');
      aoSalvar?.();
    } catch (e) {
      marcar('Não foi salvo', 'pendente');
      aviso('Não foi possível salvar', e.message);
    } finally {
      salvando = false;
      botaoSalvar.disabled = false;
    }
  }

  // Ctrl+S salva; Esc fecha (perguntando se houver alteracao)
  const aoTeclar = (ev) => {
    if ((ev.ctrlKey || ev.metaKey) && ev.key.toLowerCase() === 's') { ev.preventDefault(); salvar(); }
    else if (ev.key === 'Escape' && document.querySelector('.modal-fundo') == null) { ev.preventDefault(); fechar(); }
  };
  const aoSairDaPagina = (ev) => { if (alterado) { ev.preventDefault(); ev.returnValue = ''; } };
  document.addEventListener('keydown', aoTeclar, true);
  window.addEventListener('beforeunload', aoSairDaPagina);
  tela.querySelector('[data-fechar-editor]').addEventListener('click', fechar);
  botaoSalvar.addEventListener('click', salvar);

  // Qualquer digitacao, colagem ou clique na barra de ferramentas conta como alteracao
  const area = tela.querySelector('.editor-docx-area');
  ['beforeinput', 'paste', 'cut', 'drop'].forEach((t) => area.addEventListener(t, sujar, true));
  tela.querySelector('#sd-ferramentas').addEventListener('click', sujar, true);

  try {
    const [, arquivo] = await Promise.all([carregarSuperDoc(), baixar(documento)]);
    const Classe = window.SuperDoc.SuperDoc ?? window.SuperDoc;
    editor = new Classe({
      selector: '#sd-documento',
      document: arquivo,
      documentMode: 'editing',
      locale: 'pt-BR',
      title: documento.nome,
      contained: true,
      user: { name: usuarioAtual.nome, email: usuarioAtual.email },
      ui: { toolbar: { container: '#sd-ferramentas' }, comments: false },
      telemetry: { enabled: false },
      onReady: () => {
        marcar(`Versão ${versao}`);
        botaoSalvar.disabled = false;
      },
      onContentError: () => marcar('Parte do documento não pôde ser lida pelo editor', 'pendente'),
    });
  } catch (e) {
    marcar('Não abriu', 'pendente');
    tela.querySelector('.editor-docx-area').innerHTML = `<div class="erro editor-docx-erro">${esc(e.message)}</div>`;
  }
}

async function baixar(documento) {
  const resp = await fetch(`/api/biblioteca/${documento.id}/arquivo`, { credentials: 'same-origin' });
  if (!resp.ok) throw new Error('Não foi possível abrir o arquivo do documento.');
  return new File([await resp.blob()], documento.nomeOriginal, { type: TIPO_DOCX });
}
