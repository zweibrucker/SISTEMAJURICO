// Alertas: tudo o que esta vencido ou vence nos proximos dias (processos, tarefas, agenda, financeiro e novidades dos tribunais).
import { api } from '../api.js';
import { esc, fmtData, toDate } from '../util.js';
import { abrirTarefa } from '../tarefaDetalhe.js';

const TIPOS = {
  PRAZO_PROCESSO: { rotulo: 'Prazo processual', grupo: 'processos' },
  PRAZO_FATAL: { rotulo: 'Prazo fatal · tarefa', grupo: 'tarefas' },
  PRAZO_FINAL: { rotulo: 'Prazo final · tarefa', grupo: 'tarefas' },
  PRAZO_AGENDA: { rotulo: 'Prazo · agenda', grupo: 'agenda' },
  AUDIENCIA: { rotulo: 'Audiência', grupo: 'agenda' },
  ATIVIDADE_PENDENTE: { rotulo: 'Atividade não concluída', grupo: 'agenda' },
  RECEBER: { rotulo: 'A receber', grupo: 'financeiro' },
  PAGAR: { rotulo: 'A pagar', grupo: 'financeiro' },
  INTIMACAO: { rotulo: 'Intimação · DJEN', grupo: 'tribunais' },
  MOVIMENTACAO: { rotulo: 'Movimentação · DataJud', grupo: 'tribunais' },
};
const GRUPOS = [['', 'Tudo'], ['processos', 'Processos'], ['tarefas', 'Tarefas'], ['agenda', 'Agenda'], ['financeiro', 'Financeiro'], ['tribunais', 'Tribunais']];
const JANELAS = [3, 7, 15, 30];

const estado = { visao: 'meus', grupo: '', dias: 7, lista: [] };
let raiz;

export async function renderAlertas(el) {
  raiz = el;
  el.innerHTML = `
    <div class="pagina-barra">
      <div class="segmentos" role="group" aria-label="Visão">
        <button type="button" class="segmento" data-visao="meus">Meus alertas</button>
        <button type="button" class="segmento" data-visao="todos">Todo o escritório</button>
      </div>
      <div class="chips" id="grupos">${GRUPOS.map(([g, r]) => `<button type="button" class="chip" data-grupo="${g}">${r}</button>`).join('')}</div>
      <select id="janela" class="select-limpo" aria-label="Período">
        ${JANELAS.map((d) => `<option value="${d}">Vencidos + próximos ${d} dias</option>`).join('')}
      </select>
    </div>
    <div class="agenda-resumo alertas-resumo" id="alertas-resumo"></div>
    <section class="card" id="alertas-lista"></section>`;

  el.querySelector('#janela').value = String(estado.dias);
  el.querySelector('#janela').addEventListener('change', (ev) => { estado.dias = Number(ev.target.value); carregar(); });
  el.querySelectorAll('[data-visao]').forEach((b) => b.addEventListener('click', () => { estado.visao = b.dataset.visao; desenhar(); }));
  el.querySelectorAll('[data-grupo]').forEach((b) => b.addEventListener('click', () => { estado.grupo = b.dataset.grupo; desenhar(); }));
  await carregar();
}

async function carregar() {
  estado.lista = await api.get(`/api/alertas?dias=${estado.dias}`);
  desenhar();
}

function desenhar() {
  raiz.querySelectorAll('[data-visao]').forEach((b) => b.classList.toggle('ativo', b.dataset.visao === estado.visao));
  raiz.querySelectorAll('[data-grupo]').forEach((b) => b.classList.toggle('ativo', b.dataset.grupo === estado.grupo));

  const daVisao = estado.lista.filter((x) => estado.visao === 'todos' || x.meu).map((x) => x.alerta);
  const lista = daVisao.filter((a) => !estado.grupo || TIPOS[a.tipo].grupo === estado.grupo);
  const por = (g) => lista.filter((a) => a.gravidade === g);
  const tribunais = lista.filter((a) => TIPOS[a.tipo].grupo === 'tribunais').length;
  const vencemHoje = por('HOJE').length - tribunais;

  raiz.querySelector('#alertas-resumo').innerHTML = `
    <div class="resumo-item"><span class="resumo-valor ${por('VENCIDO').length ? 'texto-danger' : ''}">${por('VENCIDO').length}</span><span class="resumo-rotulo">Vencidos</span></div>
    <div class="resumo-item"><span class="resumo-valor ${vencemHoje ? 'texto-fatal' : ''}">${vencemHoje}</span><span class="resumo-rotulo">Vencem hoje</span></div>
    <div class="resumo-item"><span class="resumo-valor">${tribunais}</span><span class="resumo-rotulo">Novas dos tribunais</span></div>
    <div class="resumo-item"><span class="resumo-valor">${por('PROXIMO').length}</span><span class="resumo-rotulo">Próximos ${estado.dias} dias</span></div>
    <div class="resumo-item"><span class="resumo-valor">${lista.filter((a) => a.tipo === 'PRAZO_FATAL' || a.tipo === 'PRAZO_PROCESSO').length}</span><span class="resumo-rotulo">Prazos fatais e processuais</span></div>
    <div class="resumo-item"><span class="resumo-valor">${lista.filter((a) => TIPOS[a.tipo].grupo === 'financeiro').length}</span><span class="resumo-rotulo">Financeiro</span></div>`;

  const secao = (titulo, itens, classe) => (itens.length ? `
    <h3 class="secao-titulo ${classe}">${titulo} <span class="col-conta">${itens.length}</span></h3>
    <ul class="alertas">${itens.map(itemAlerta).join('')}</ul>` : '');

  const card = raiz.querySelector('#alertas-lista');
  card.innerHTML = lista.length
    ? secao('Vencidos', por('VENCIDO'), 'secao-vencidos') + secao('Hoje', por('HOJE'), 'secao-hoje') + secao(`Próximos ${estado.dias} dias`, por('PROXIMO'), '')
    : `<p class="vazio alertas-vazio">${estado.visao === 'meus' ? 'Nenhum alerta para você' : 'Nenhum alerta no escritório'} neste período. Tudo em dia.</p>`;
  ligarAlertas(card, carregar);
}

/** Um alerta (usado tambem no dashboard). */
export function itemAlerta(a) {
  const d = toDate(a.data);
  return `<li class="alerta alerta-${a.gravidade}" data-alerta="${esc(a.chave)}" data-tipo="${a.tipo}" data-ref="${a.refId}"
      data-link="${esc(a.link)}" data-data="${a.data}" tabindex="0" role="button">
    <div class="alerta-data"><strong>${String(d.getDate()).padStart(2, '0')}</strong><span>${d.toLocaleDateString('pt-BR', { month: 'short' }).replace('.', '')}</span></div>
    <div class="alerta-corpo">
      <div class="alerta-titulo">${esc(a.titulo)}</div>
      <div class="sub">${TIPOS[a.tipo].rotulo}${a.detalhe ? ' · ' + esc(a.detalhe) : ''}${a.clienteNome ? ' · ' + esc(a.clienteNome) : ''}${a.responsavelNome ? ' · ' + esc(a.responsavelNome) : ''}</div>
    </div>
    <span class="alerta-tag">${tagAlerta(a)}</span>
  </li>`;
}

function tagAlerta(a) {
  const n = Math.abs(a.dias);
  // Novidades dos tribunais: ficam em "Hoje" ate alguem ler; a data e a da publicacao/andamento
  if (TIPOS[a.tipo].grupo === 'tribunais') return `<span class="tag warn">Nova · ${fmtData(a.data).slice(0, 5)}</span>`;
  if (a.gravidade === 'VENCIDO') {
    const quando = n === 1 ? 'ontem' : `há ${n} dias`;
    if (a.tipo === 'ATIVIDADE_PENDENTE') return `<span class="tag warn">Pendente · ${quando}</span>`;
    if (a.tipo === 'RECEBER' || a.tipo === 'PAGAR') return `<span class="tag danger">Atrasado · ${quando}</span>`;
    return `<span class="tag fatal">Venceu ${quando}</span>`;
  }
  if (a.gravidade === 'HOJE') return `<span class="tag ${a.tipo === 'PRAZO_FATAL' || a.tipo === 'PRAZO_PROCESSO' ? 'fatal' : 'warn'}">Hoje</span>`;
  return `<span class="tag ${n <= 2 ? 'warn' : ''}">${n === 1 ? 'Amanhã' : `Em ${n} dias`} · ${fmtData(a.data).slice(0, 5)}</span>`;
}

/** Clique no alerta: tarefas abrem o detalhe; agenda abre no dia; o resto vai para a pagina. */
export function ligarAlertas(raizLista, aoMudar) {
  raizLista.querySelectorAll('[data-alerta]').forEach((li) => {
    const abrir = () => {
      const { tipo, ref, link, data } = li.dataset;
      if (tipo === 'PRAZO_FATAL' || tipo === 'PRAZO_FINAL') { abrirTarefa(Number(ref), { aoMudar }); return; }
      if (TIPOS[tipo].grupo === 'agenda') sessionStorage.setItem('agenda-nova', JSON.stringify({ dia: data }));
      location.hash = link;
    };
    li.addEventListener('click', abrir);
    li.addEventListener('keydown', (ev) => { if (ev.key === 'Enter') abrir(); });
  });
}
