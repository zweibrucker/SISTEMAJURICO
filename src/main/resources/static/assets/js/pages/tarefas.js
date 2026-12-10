// Tarefas em quadro Kanban: Pendentes, Em processo e Concluidas. Arraste os cartoes entre as colunas.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, fmtData, iniciais, tagPrazoTarefa, diasAte } from '../util.js';
import { usuarioAtual } from '../app.js';
import { formularioTarefa } from '../tarefaForm.js';
import { abrirTarefa } from '../tarefaDetalhe.js';
import { aviso } from '../modal.js';

const COLUNAS = [
  { status: 'PENDENTE', titulo: 'Pendentes' },
  { status: 'EM_ANDAMENTO', titulo: 'Em processo' },
  { status: 'CONCLUIDA', titulo: 'Concluídas' },
];
const VISOES = [['minhas', 'Minhas'], ['criadas', 'Que enviei'], ['todas', 'Todas']];
const PESO_PRIORIDADE = { ALTA: 0, MEDIA: 1, BAIXA: 2 };

const estado = { visao: 'minhas', busca: '', historico: false, tarefas: [] };
let raiz;

export async function renderTarefas(el) {
  raiz = el;
  el.innerHTML = `
    <div class="pagina-barra kanban-barra">
      <div class="segmentos" role="group" aria-label="Visão">
        ${VISOES.map(([v, r]) => `<button type="button" class="segmento ${estado.visao === v ? 'ativo' : ''}" data-visao="${v}">${r}</button>`).join('')}
      </div>
      <label class="busca-pagina">${ICONE.busca}
        <input type="search" id="busca-tarefas" placeholder="Buscar por tarefa, cliente, processo ou pessoa" value="${esc(estado.busca)}">
      </label>
      <button class="btn btn-primario" id="btn-nova-tarefa">${ICONE.mais}Nova tarefa</button>
    </div>
    <div class="agenda-resumo kanban-resumo" id="kanban-resumo"></div>
    <div class="kanban" id="kanban"></div>
    <label class="kanban-historico"><input type="checkbox" id="historico" ${estado.historico ? 'checked' : ''}> Mostrar concluídas há mais de 30 dias</label>`;

  el.querySelectorAll('[data-visao]').forEach((b) => b.addEventListener('click', () => {
    estado.visao = b.dataset.visao;
    el.querySelectorAll('[data-visao]').forEach((x) => x.classList.toggle('ativo', x === b));
    desenhar();
  }));
  let espera;
  el.querySelector('#busca-tarefas').addEventListener('input', (ev) => {
    clearTimeout(espera);
    espera = setTimeout(() => { estado.busca = ev.target.value.trim(); desenhar(); }, 150);
  });
  el.querySelector('#historico').addEventListener('change', (ev) => { estado.historico = ev.target.checked; carregar(); });
  el.querySelector('#btn-nova-tarefa').addEventListener('click', () => nova());

  await carregar();
}

async function carregar() {
  estado.tarefas = await api.get(`/api/tarefas${estado.historico ? '?historico=true' : ''}`);
  desenhar();
}

function nova() {
  formularioTarefa({ aoSalvar: async (t) => { await carregar(); abrirTarefa(t.id, { aoMudar: carregar }); } });
}

const norm = (s) => String(s ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

function visiveis() {
  const eu = usuarioAtual.id;
  const termo = norm(estado.busca);
  return estado.tarefas.filter((t) => {
    if (estado.visao === 'minhas' && t.atribuidoAId !== eu && !t.participantes.some((p) => p.id === eu)) return false;
    if (estado.visao === 'criadas' && t.criadoPorId !== eu) return false;
    if (!termo) return true;
    return [t.titulo, t.clienteNome, t.processoNumero, t.atribuidoANome, t.modelo, ...t.participantes.map((p) => p.nome)]
      .some((v) => norm(v).includes(termo));
  });
}

/** Mais urgente primeiro: prazo fatal, depois prazo final, depois prioridade. */
function ordenar(a, b) {
  const chave = (t) => t.prazoFatal ?? t.prazo ?? '9999-12-31';
  return chave(a).localeCompare(chave(b)) || PESO_PRIORIDADE[a.prioridade] - PESO_PRIORIDADE[b.prioridade];
}

function desenhar() {
  const lista = visiveis();
  const abertas = lista.filter((t) => t.status !== 'CONCLUIDA');
  const fatalVencido = abertas.filter((t) => t.prazoFatal && diasAte(t.prazoFatal) < 0).length;
  const fatalProximo = abertas.filter((t) => t.prazoFatal && diasAte(t.prazoFatal) >= 0 && diasAte(t.prazoFatal) <= 3).length;
  const atrasadas = abertas.filter((t) => t.prazo && diasAte(t.prazo) < 0).length;

  raiz.querySelector('#kanban-resumo').innerHTML = `
    <div class="resumo-item"><span class="resumo-valor">${abertas.length}</span><span class="resumo-rotulo">Em aberto</span></div>
    <div class="resumo-item"><span class="resumo-valor ${fatalProximo ? 'texto-fatal' : ''}">${fatalProximo}</span><span class="resumo-rotulo">Fatal em até 3 dias</span></div>
    <div class="resumo-item"><span class="resumo-valor ${fatalVencido ? 'texto-fatal' : ''}">${fatalVencido}</span><span class="resumo-rotulo">Prazo fatal vencido</span></div>
    <div class="resumo-item"><span class="resumo-valor ${atrasadas ? 'texto-danger' : ''}">${atrasadas}</span><span class="resumo-rotulo">Após o prazo final</span></div>
    <div class="resumo-item"><span class="resumo-valor">${lista.length - abertas.length}</span><span class="resumo-rotulo">Concluídas${estado.historico ? '' : ' · 30 dias'}</span></div>`;

  const kanban = raiz.querySelector('#kanban');
  kanban.innerHTML = COLUNAS.map((c) => {
    const itens = lista.filter((t) => t.status === c.status).sort(c.status === 'CONCLUIDA'
      ? (a, b) => (b.concluidaEm ?? '').localeCompare(a.concluidaEm ?? '') : ordenar);
    return `<section class="coluna-kanban col-${c.status}" data-coluna="${c.status}">
      <header><span class="col-ponto"></span><h2>${c.titulo}</h2><span class="col-conta">${itens.length}</span>
        ${c.status === 'PENDENTE' ? `<button class="btn btn-icone col-mais" data-nova title="Nova tarefa" aria-label="Nova tarefa">${ICONE.mais}</button>` : ''}
      </header>
      <div class="col-cartoes">
        ${itens.map(cartao).join('') || `<p class="col-vazia">${c.status === 'CONCLUIDA' ? 'Nada concluído ainda.' : 'Arraste tarefas para cá.'}</p>`}
      </div>
    </section>`;
  }).join('');

  kanban.querySelector('[data-nova]').addEventListener('click', nova);
  ligarArrastar(kanban);
  kanban.querySelectorAll('.cartao').forEach((c) => {
    const abrir = () => abrirTarefa(Number(c.dataset.id), { aoMudar: carregar });
    c.addEventListener('click', abrir);
    c.addEventListener('keydown', (ev) => { if (ev.key === 'Enter') abrir(); });
  });
}

function cartao(t) {
  const fatalPerto = t.status !== 'CONCLUIDA' && t.prazoFatal && diasAte(t.prazoFatal) <= 3;
  const pessoas = [{ nome: t.atribuidoANome }, ...t.participantes];
  return `<article class="cartao ${fatalPerto ? 'cartao-fatal' : ''} prio-borda-${t.prioridade}" draggable="true" tabindex="0" data-id="${t.id}">
    <div class="cartao-tags">
      ${t.modelo ? `<span class="cartao-modelo">${esc(t.modelo)}</span>` : ''}
      ${t.prioridade === 'ALTA' ? '<span class="tag danger">Alta</span>' : ''}
      ${tagPrazoTarefa(t)}
    </div>
    <h3 class="cartao-titulo">${esc(t.titulo)}</h3>
    ${t.clienteNome ? `<div class="cartao-cliente">${ICONE.pessoa}${esc(t.clienteNome)}${t.processoNumero ? `<span class="muted"> · ${esc(t.processoNumero)}</span>` : ''}</div>` : ''}
    ${t.prazo || t.prazoFatal ? `<div class="cartao-prazos">
      ${t.prazo ? `<span>Final <strong>${fmtData(t.prazo).slice(0, 5)}</strong></span>` : ''}
      ${t.prazoFatal ? `<span class="prazo-fatal-mini">Fatal <strong>${fmtData(t.prazoFatal).slice(0, 5)}</strong></span>` : ''}
    </div>` : ''}
    ${t.subtarefasTotal ? `<div class="barra cartao-barra"><div class="feito" style="width:${Math.round(t.subtarefasFeitas / t.subtarefasTotal * 100)}%"></div></div>` : ''}
    <footer>
      <span class="cartao-icones">
        ${t.subtarefasTotal ? `<span title="Subtarefas">${ICONE.check}${t.subtarefasFeitas}/${t.subtarefasTotal}</span>` : ''}
        ${t.comentarios ? `<span title="Comentários">${ICONE.chat}${t.comentarios}</span>` : ''}
        ${t.anexos ? `<span title="Arquivos">${ICONE.clipe}${t.anexos}</span>` : ''}
      </span>
      <span class="avatares" title="${esc(pessoas.map((p) => p.nome).join(', '))}">
        ${pessoas.slice(0, 3).map((p, i) => `<span class="msg-avatar mini ${i === 0 ? 'resp' : ''}">${esc(iniciais(p.nome))}</span>`).join('')}
        ${pessoas.length > 3 ? `<span class="msg-avatar mini">+${pessoas.length - 3}</span>` : ''}
      </span>
    </footer>
  </article>`;
}

function ligarArrastar(kanban) {
  kanban.querySelectorAll('.cartao').forEach((c) => {
    c.addEventListener('dragstart', (ev) => {
      ev.dataTransfer.setData('text/plain', c.dataset.id);
      ev.dataTransfer.effectAllowed = 'move';
      requestAnimationFrame(() => c.classList.add('arrastando'));
    });
    c.addEventListener('dragend', () => c.classList.remove('arrastando'));
  });
  kanban.querySelectorAll('[data-coluna]').forEach((col) => {
    col.addEventListener('dragover', (ev) => { ev.preventDefault(); col.classList.add('alvo'); });
    col.addEventListener('dragleave', (ev) => { if (!col.contains(ev.relatedTarget)) col.classList.remove('alvo'); });
    col.addEventListener('drop', async (ev) => {
      ev.preventDefault();
      col.classList.remove('alvo');
      const id = Number(ev.dataTransfer.getData('text/plain'));
      const t = estado.tarefas.find((x) => x.id === id);
      const novo = col.dataset.coluna;
      if (!t || t.status === novo) return;
      const anterior = t.status;
      t.status = novo; // atualiza na hora; desfaz se o servidor recusar
      desenhar();
      try {
        Object.assign(t, await api.patch(`/api/tarefas/${id}/status`, { status: novo }));
        desenhar();
      } catch (e) {
        t.status = anterior;
        desenhar();
        aviso('Atenção', e.message);
      }
    });
  });
}
