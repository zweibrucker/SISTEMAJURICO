// Janela (modal) reutilizavel com efeito de vidro. Fecha com Esc, clique fora ou botao [data-fechar].
import { esc } from './util.js';
import { api } from './api.js';

const abertos = new Set();

/** Fecha todos os modais abertos (usado ao trocar de pagina, ex.: botao Voltar do navegador). */
export function fecharTodosModais() {
  [...abertos].forEach((fechar) => fechar());
}

/**
 * Abre um modal com o HTML informado.
 * @returns {{ el: HTMLElement, fechar: () => void, erro: (mensagem: string) => void }}
 */
export function abrirModal(html, { aoFechar } = {}) {
  const fundo = document.createElement('div');
  fundo.className = 'modal-fundo';
  fundo.innerHTML = `<div class="modal" role="dialog" aria-modal="true">${html}</div>`;
  document.body.appendChild(fundo);

  const fechar = () => {
    abertos.delete(fechar);
    if (!fundo.isConnected) return;
    document.removeEventListener('keydown', aoTeclar);
    fundo.remove();
    aoFechar?.();
  };
  // Esc fecha so o modal do topo (ex.: confirmacao aberta sobre o detalhe)
  const aoTeclar = (ev) => {
    if (ev.key === 'Escape' && document.querySelector('.modal-fundo:last-of-type') === fundo) fechar();
  };

  abertos.add(fechar);
  document.addEventListener('keydown', aoTeclar);
  fundo.addEventListener('mousedown', (ev) => { if (ev.target === fundo) fechar(); });
  fundo.querySelectorAll('[data-fechar]').forEach((b) => b.addEventListener('click', fechar));
  fundo.querySelector('input, select, button')?.focus();

  const el = fundo.querySelector('.modal');
  /** Mostra uma mensagem de erro no topo da janela (no <div id="modal-erro">, se houver). */
  const erro = (mensagem) => {
    let caixa = el.querySelector('#modal-erro');
    if (!caixa) el.querySelector('h2')?.after(caixa = Object.assign(document.createElement('div'), { id: 'modal-erro' }));
    caixa.innerHTML = `<div class="erro">${esc(mensagem)}</div>`;
    el.scrollTop = 0;
  };
  return { el, fechar, erro };
}

/**
 * Liga o envio de um formulario de modal: bloqueia o botao enquanto salva e mostra o erro na janela.
 * Dentro de `acao`, `return erro('...')` interrompe com uma mensagem de validacao.
 */
export function aoEnviar(form, erro, acao) {
  form.addEventListener('submit', async (ev) => {
    ev.preventDefault();
    const botao = form.querySelector('[type=submit]');
    botao.disabled = true;
    try { await acao(); } catch (e) { erro(e.message); } finally { botao.disabled = false; }
  });
}

/** Mensagem simples no estilo do sistema (no lugar do alert do navegador). */
export function aviso(titulo, texto = '') {
  abrirModal(`<h2>${esc(titulo)}</h2>${texto ? `<p class="subtitulo">${esc(texto)}</p>` : ''}
    <div class="modal-rodape"><button class="btn btn-primario" data-fechar>Ok</button></div>`);
}

/** Pergunta, exclui (DELETE em `url`) e chama `depois`. Se o servidor recusar, mostra o motivo. */
export async function excluir({ titulo, texto, url, depois }) {
  if (!await confirmar({ titulo, texto, botao: 'Excluir', perigo: true })) return;
  try { await api.del(url); } catch (e) { aviso('Não foi possível excluir', e.message); return; }
  await depois?.();
}

/** Confirmacao simples. Resolve true se a pessoa confirmar. */
export function confirmar({ titulo, texto, botao = 'Confirmar', perigo = false }) {
  return new Promise((resolve) => {
    const { el, fechar } = abrirModal(`
      <h2>${titulo}</h2>
      <p class="subtitulo">${texto}</p>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="button" class="btn ${perigo ? 'btn-perigo-cheio' : 'btn-primario'}" data-ok>${botao}</button>
      </div>`);
    let ok = false;
    el.querySelector('[data-ok]').addEventListener('click', () => { ok = true; fechar(); });
    // resolve quando o modal sair da tela (por qualquer motivo)
    new MutationObserver((_, obs) => {
      if (!el.isConnected) { obs.disconnect(); resolve(ok); }
    }).observe(document.body, { childList: true });
  });
}
