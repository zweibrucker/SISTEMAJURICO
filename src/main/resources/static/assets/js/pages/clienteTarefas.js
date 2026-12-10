// Aba "Tarefas" da ficha do cliente + lista de tarefas reutilizada na pagina do processo.
// Criar/editar fica em tarefaForm.js; o detalhe completo (subtarefas, chat, anexos) em tarefaDetalhe.js.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, nome, fmtData, tagPrazoTarefa } from '../util.js';
import { formularioTarefa } from '../tarefaForm.js';
import { abrirTarefa } from '../tarefaDetalhe.js';
import { recarregarCliente } from './cliente.js';
import { aviso } from '../modal.js';

const STATUS = ['PENDENTE', 'EM_ANDAMENTO', 'CONCLUIDA'];

export async function renderTarefas(painel, ctx) {
  const lista = await api.get(`/api/tarefas?cliente=${ctx.id}`);
  const recarregar = async () => { await recarregarCliente(); await renderTarefas(painel, ctx); };

  painel.innerHTML = `
    <div class="aba-barra">
      <p class="muted">O que precisa ser feito para este cliente, e por quem. <a href="#/tarefas">Ver quadro de tarefas</a></p>
      <button class="btn btn-primario" data-novo>${ICONE.mais}Nova tarefa</button>
    </div>
    <section class="card">${listaTarefas(lista, { mostrarProcesso: true })}</section>`;

  painel.querySelector('[data-novo]').addEventListener('click', () => formularioTarefa({
    cliente: { id: ctx.cliente.id, nome: ctx.cliente.nome },
    aoSalvar: async (t) => { await recarregar(); abrirTarefa(t.id, { aoMudar: recarregar }); },
  }));
  ligarAcoesTarefas(painel, { aoMudar: recarregar });
}

/** HTML da lista de tarefas (abertas primeiro). Clicar no item abre o detalhe. */
export function listaTarefas(lista, { mostrarProcesso = false } = {}) {
  if (!lista.length) return '<p class="vazio">Nenhuma tarefa.</p>';
  const abertas = lista.filter((t) => t.status !== 'CONCLUIDA');
  const feitas = lista.filter((t) => t.status === 'CONCLUIDA');
  const item = (t) => {
    const feita = t.status === 'CONCLUIDA';
    const extras = [
      t.subtarefasTotal ? `${t.subtarefasFeitas}/${t.subtarefasTotal} subtarefas` : '',
      t.comentarios ? `${t.comentarios} comentário${t.comentarios > 1 ? 's' : ''}` : '',
      t.anexos ? `${t.anexos} arquivo${t.anexos > 1 ? 's' : ''}` : '',
    ].filter(Boolean).join(' · ');
    return `<li class="ativ tarefa clicavel ${feita ? 'feita' : ''}" data-abrir="${t.id}" tabindex="0">
      <label class="check" title="${feita ? 'Reabrir' : 'Concluir'}"><input type="checkbox" data-check="${t.id}" ${feita ? 'checked' : ''}><span></span></label>
      <div class="ativ-corpo">
        <div class="ativ-titulo">${esc(t.titulo)} ${t.prioridade === 'ALTA' && !feita ? '<span class="tag danger">Alta</span>' : ''}
          ${t.modelo ? `<span class="cartao-modelo">${esc(t.modelo)}</span>` : ''}</div>
        <div class="sub">Para <strong>${esc(t.atribuidoANome)}</strong>${t.criadoPorNome ? ' · por ' + esc(t.criadoPorNome) : ''}
          ${mostrarProcesso && t.processoNumero ? ` · Proc. <a href="#/processos/${t.processoId}">${esc(t.processoNumero)}</a>` : ''}
          ${extras ? ` · ${extras}` : ''}</div>
      </div>
      <div class="tarefa-lado">
        ${t.prazo ? `<span class="pequeno">Final ${fmtData(t.prazo)}</span>` : ''}
        ${t.prazoFatal ? `<span class="pequeno texto-fatal">Fatal ${fmtData(t.prazoFatal)}</span>` : ''}
        ${!t.prazo && !t.prazoFatal ? '<span class="muted pequeno">Sem prazo</span>' : ''}
        ${tagPrazoTarefa(t)}
        <select class="select-limpo select-peq" data-status="${t.id}" aria-label="Status">
          ${STATUS.map((s) => `<option value="${s}" ${t.status === s ? 'selected' : ''}>${nome(s)}</option>`).join('')}
        </select>
      </div>
    </li>`;
  };
  return `${abertas.length ? `<ul class="checklist">${abertas.map(item).join('')}</ul>` : '<p class="vazio">Nenhuma tarefa em aberto.</p>'}
    ${feitas.length ? `<h3 class="secao-titulo espaco-topo">Concluídas</h3><ul class="checklist">${feitas.map(item).join('')}</ul>` : ''}`;
}

/** Liga checkbox, select de status e o clique que abre o detalhe da tarefa. */
export function ligarAcoesTarefas(raiz, { aoMudar }) {
  const mudar = async (id, status, desfazer) => {
    try { await api.patch(`/api/tarefas/${id}/status`, { status }); await aoMudar(); } catch (e) { desfazer(); aviso('Atenção', e.message); }
  };
  raiz.querySelectorAll('[data-check]').forEach((c) => c.addEventListener('change', () =>
    mudar(c.dataset.check, c.checked ? 'CONCLUIDA' : 'PENDENTE', () => { c.checked = !c.checked; })));
  raiz.querySelectorAll('[data-status]').forEach((s) => {
    const anterior = s.value;
    s.addEventListener('change', () => mudar(s.dataset.status, s.value, () => { s.value = anterior; }));
  });
  raiz.querySelectorAll('[data-abrir]').forEach((li) => {
    const abrir = (ev) => {
      if (ev.target.closest('label.check, select, a')) return; // controles proprios do item
      abrirTarefa(Number(li.dataset.abrir), { aoMudar });
    };
    li.addEventListener('click', abrir);
    li.addEventListener('keydown', (ev) => { if (ev.key === 'Enter') abrir(ev); });
  });
}
