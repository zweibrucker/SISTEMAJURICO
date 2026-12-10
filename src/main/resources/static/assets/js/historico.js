// Lista do historico de alteracoes (quem criou, alterou ou excluiu, e quando), com "carregar mais".
// Usada na ficha do cliente, na pagina do processo e na tela geral do gestor.
import { api } from './api.js';
import { esc, fmtData, fmtHora } from './util.js';

const ACOES = { CRIOU: ['Criou', 'ok'], ALTEROU: ['Alterou', 'warn'], EXCLUIU: ['Excluiu', 'danger'] };

/**
 * Desenha o historico em el.
 * filtros: { clienteId, processoId, usuarioId, entidade } (vazios sao ignorados)
 * links: mostra atalho para a ficha do cliente/processo (na tela geral)
 */
export async function listaHistorico(el, filtros = {}, { links = false } = {}) {
  el.innerHTML = '<ol class="linha-tempo historico"></ol><div class="rodape-lista" hidden><button class="btn btn-peq" data-mais>Carregar mais</button></div>';
  const lista = el.querySelector('ol');
  const rodape = el.querySelector('.rodape-lista');
  let ultimo = null;

  const carregar = async () => {
    const params = new URLSearchParams(Object.entries({ ...filtros, antes: ultimo }).filter(([, v]) => v != null && v !== ''));
    const itens = await api.get(`/api/historico?${params}`);
    lista.insertAdjacentHTML('beforeend', itens.map((h) => item(h, links)).join(''));
    if (itens.length) ultimo = itens.at(-1).id;
    rodape.hidden = itens.length < 50;
    if (!lista.children.length) el.innerHTML = '<p class="vazio">Nenhuma alteração registrada ainda.</p>';
  };
  rodape.querySelector('[data-mais]').addEventListener('click', carregar);
  await carregar();
}

function item(h, links) {
  const [acao, cor] = ACOES[h.acao] ?? [h.acao, ''];
  const atalho = links && h.acao !== 'EXCLUIU' && (h.processoId
    ? `<a href="#/processos/${h.processoId}">Abrir processo</a>`
    : h.clienteId ? `<a href="#/clientes/${h.clienteId}">Abrir cliente</a>` : '');
  return `<li>
    <div class="lt-data"><strong>${fmtData(h.quando.slice(0, 10))}</strong><span>${fmtHora(h.quando)}</span></div>
    <div class="lt-corpo">
      <div class="lt-topo"><span class="tag ${cor}">${acao}</span><span class="lt-titulo">${esc(h.descricao)}</span></div>
      ${h.detalhes ? `<div class="lt-texto">${esc(h.detalhes)}</div>` : ''}
      <div class="sub">por ${esc(h.usuarioNome ?? 'Sistema')}${atalho ? ` · ${atalho}` : ''}</div>
    </div>
  </li>`;
}
