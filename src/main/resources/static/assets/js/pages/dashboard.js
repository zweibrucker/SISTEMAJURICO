import { api } from '../api.js';
import { esc, fmtData, fmtHora, nome, hojeISO } from '../util.js';
import { abrirTarefa } from '../tarefaDetalhe.js';
import { itemAlerta, ligarAlertas } from './alertas.js';

export async function renderDashboard(el) {
  const d = await api.get('/api/dashboard');
  const recarregar = () => renderDashboard(el);

  el.innerHTML = `
    <section class="kpis">
      ${kpi('Clientes', d.totais.clientes, '#/clientes')}
      ${kpi('Processos ativos', d.totais.processosAtivos, '#/clientes', false,
        d.totais.servicosAndamento ? `+ ${d.totais.servicosAndamento} serviço${d.totais.servicosAndamento > 1 ? 's' : ''} em andamento` : '')}
      ${kpi('Tarefas em aberto', d.totais.tarefasAbertas, '#/tarefas')}
      ${kpi('Alertas vencidos ou de hoje', d.totais.alertasUrgentes, '#/alertas', d.totais.alertasUrgentes > 0)}
    </section>

    <section class="grid-2">
      <div class="card">
        <div class="card-header">
          <h2>Agenda de hoje</h2>
          <a href="#/agenda">Ver agenda</a>
        </div>
        ${agenda(d.agenda, d.tarefasHoje)}
      </div>
      <div class="card">
        <div class="card-header">
          <h2>Alertas</h2>
          <a href="#/alertas">Ver todos${d.totalAlertas > d.alertas.length ? ` (${d.totalAlertas})` : ''}</a>
        </div>
        <div id="dash-alertas">${d.alertas.length
          ? `<ul class="alertas alertas-compacto">${d.alertas.map(itemAlerta).join('')}</ul>`
          : '<p class="vazio">Nada vencido nem vencendo nos próximos 7 dias.</p>'}</div>
      </div>
    </section>

    <section class="card">
      <div class="card-header">
        <h2>Tarefas em aberto</h2>
        <a href="#/tarefas">Ver quadro</a>
      </div>
      ${tarefas(d.tarefas)}
    </section>`;

  ligarAlertas(el.querySelector('#dash-alertas'), recarregar);
  el.querySelectorAll('[data-tarefa]').forEach((a) => a.addEventListener('click', (ev) => {
    ev.preventDefault();
    abrirTarefa(Number(a.dataset.tarefa), { aoMudar: recarregar });
  }));
}

function kpi(rotulo, valor, link, urgente = false, nota = '') {
  return `<a class="kpi ${urgente ? 'urgente' : ''}" href="${link}">
    <div class="rotulo">${esc(rotulo)}</div>
    <div class="valor">${valor}</div>${nota ? `<div class="kpi-nota">${esc(nota)}</div>` : ''}
  </a>`;
}

/** Somente o dia de hoje: tarefas que vencem hoje primeiro, depois os compromissos por horario. */
function agenda(eventos, tarefasHoje = []) {
  if (!eventos.length && !tarefasHoje.length) return '<p class="vazio">Nenhum compromisso para hoje.</p>';
  return `<ul class="lista">
    ${tarefasHoje.map((t) => `
      <li class="${t.concluida ? 'concluida' : ''}">
        <span class="hora">Prazo</span>
        <div>
          <div class="principal"><a href="#/tarefas" data-tarefa="${t.id}">${esc(t.titulo)}</a></div>
          <div class="sub">Tarefa${t.responsavel ? ' · ' + esc(t.responsavel) : ''}${t.cliente ? ' · ' + esc(t.cliente) : ''}${t.concluida ? ' · Concluída' : ''}</div>
        </div>
        <span class="direita">${t.tipoPrazo === 'FATAL'
          ? `<span class="tag ${t.concluida ? '' : 'fatal'}">Prazo fatal</span>`
          : `<span class="tag ${t.concluida ? '' : 'warn'}">Prazo final</span>`}</span>
      </li>`).join('')}
    ${eventos.map((e) => `
      <li class="${e.concluido ? 'concluida' : ''}">
        <span class="hora">${fmtHora(e.inicio)}</span>
        <div>
          <div class="principal">${esc(e.titulo)}</div>
          <div class="sub">${esc(e.responsavel ?? '')}${e.cliente ? ' · ' + esc(e.cliente) : ''}${e.local ? ' · ' + esc(e.local) : ''}${e.concluido ? ' · Concluída' : ''}</div>
        </div>
        <span class="direita"><span class="tag">${nome(e.tipo)}</span></span>
      </li>`).join('')}
  </ul>`;
}

function tarefas(lista) {
  if (!lista.length) return '<p class="vazio">Nenhuma tarefa em aberto.</p>';
  const classePrio = { ALTA: 'danger', MEDIA: 'warn', BAIXA: '' };
  const hoje = hojeISO();
  const vencida = (iso) => (iso && iso < hoje ? 'class="texto-danger"' : '');
  return `<table>
    <thead><tr><th>Tarefa</th><th>Para</th><th>De</th><th>Prazo final</th><th>Prazo fatal</th><th>Prioridade</th></tr></thead>
    <tbody>
      ${lista.map((t) => `
        <tr>
          <td><a href="#/tarefas" data-tarefa="${t.id}">${esc(t.titulo)}</a></td>
          <td>${esc(t.atribuidoA)}</td>
          <td class="muted">${esc(t.criadoPor ?? '—')}</td>
          <td ${vencida(t.prazo)}>${fmtData(t.prazo)}</td>
          <td ${t.prazoFatal ? 'class="texto-fatal"' : ''}>${fmtData(t.prazoFatal)}</td>
          <td><span class="tag ${classePrio[t.prioridade]}">${nome(t.prioridade)}</span></td>
        </tr>`).join('')}
    </tbody>
  </table>`;
}
