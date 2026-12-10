// Agenda: a esquerda a agenda do dia (com checklist), a direita o calendario mensal.
// Clicar em um dia seleciona o dia e abre um resumo com atalhos para a atividade ou o processo.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, nome, isoData, hojeISO, toDate, fmtHora, dataPorExtenso } from '../util.js';
import { usuarioAtual } from '../app.js';
import { abrirModal, aoEnviar, aviso, excluir } from '../modal.js';
import { campoCliente } from '../buscaCliente.js';
import { abrirTarefa } from '../tarefaDetalhe.js';

const TIPOS = ['AUDIENCIA', 'PRAZO', 'REUNIAO', 'DILIGENCIA', 'TAREFA', 'OUTRO'];
const SEMANA = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];
const MAX_POR_DIA = 3; // atividades visiveis em cada quadrado do calendario
const DURACAO_PADRAO = 60; // minutos ocupados por atividade sem termino (igual ao servidor)
const DIA_INICIO = 7 * 60, DIA_FIM = 20 * 60; // faixa dos horarios livres sugeridos

const minutos = (hm) => (hm ? Number(hm.slice(0, 2)) * 60 + Number(hm.slice(3, 5)) : null);
const hhmm = (m) => `${String(Math.floor(m / 60) % 24).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;

// Estado da pagina (mantido enquanto a pessoa navega pelos meses)
const estado = {
  mes: primeiroDoMes(new Date()),
  dia: hojeISO(),
  responsavel: '',
  atividades: [],
  prazosTarefas: [], // prazos fatal/final das tarefas, exibidos junto com as atividades
  colaboradores: [],
  feriados: {}, // dias sem expediente forense: iso -> {descricao, tipo}
};

let raiz; // elemento da pagina

export async function renderAgenda(el) {
  raiz = el;
  cacheProcessos = null; // recarrega a lista de processos ao entrar na pagina
  estado.colaboradores = await api.get('/api/colaboradores');

  el.innerHTML = `
    <div class="agenda-barra">
      <div class="agenda-nav">
        <button class="btn btn-icone" data-nav="-1" title="Mês anterior" aria-label="Mês anterior">${ICONE.voltar}</button>
        <h2 id="mes-titulo"></h2>
        <button class="btn btn-icone" data-nav="1" title="Próximo mês" aria-label="Próximo mês">${ICONE.seta}</button>
        <button class="btn btn-peq" data-nav="hoje">Hoje</button>
      </div>
      <div class="agenda-filtros">
        <select id="filtro-resp" class="select-limpo" aria-label="Responsável">
          <option value="">Todos os responsáveis</option>
          <option value="${usuarioAtual.id}">Somente as minhas</option>
          ${estado.colaboradores.filter((c) => c.id !== usuarioAtual.id)
            .map((c) => `<option value="${c.id}">${esc(c.nome)}</option>`).join('')}
        </select>
        <button class="btn btn-primario" id="btn-nova">${ICONE.mais}Nova atividade</button>
      </div>
    </div>
    <div id="agenda-resumo" class="agenda-resumo"></div>
    <div class="agenda-grid">
      <section class="card agenda-dia" id="agenda-dia"></section>
      <section class="card calendario" id="calendario"></section>
    </div>`;

  el.querySelector('#filtro-resp').value = estado.responsavel;
  el.querySelector('#filtro-resp').addEventListener('change', (ev) => { estado.responsavel = ev.target.value; carregar(); });
  el.querySelector('#btn-nova').addEventListener('click', () => formulario({ data: estado.dia }));
  el.querySelectorAll('[data-nav]').forEach((b) => b.addEventListener('click', () => {
    if (b.dataset.nav === 'hoje') {
      estado.mes = primeiroDoMes(new Date());
      estado.dia = hojeISO();
    } else {
      estado.mes = new Date(estado.mes.getFullYear(), estado.mes.getMonth() + Number(b.dataset.nav), 1);
    }
    carregar();
  }));

  // Atalhos vindos da ficha do cliente: abrir num dia ou ja com o formulario preenchido
  const pedido = JSON.parse(sessionStorage.getItem('agenda-nova') ?? 'null');
  sessionStorage.removeItem('agenda-nova');
  if (pedido?.dia) {
    estado.dia = pedido.dia;
    estado.mes = primeiroDoMes(toDate(pedido.dia));
  }

  await carregar();
  if (pedido?.cliente) formulario({ data: estado.dia, cliente: pedido.cliente });
}

// ---------- Dados ----------
function primeiroDoMes(d) { return new Date(d.getFullYear(), d.getMonth(), 1); }

/** Semanas completas (5 ou 6) que cobrem o mes, comecando no domingo. */
function diasDoCalendario() {
  const deslocamento = estado.mes.getDay(); // dias do mes anterior na primeira semana
  const diasNoMes = new Date(estado.mes.getFullYear(), estado.mes.getMonth() + 1, 0).getDate();
  const total = Math.ceil((deslocamento + diasNoMes) / 7) * 7;
  const inicio = new Date(estado.mes.getFullYear(), estado.mes.getMonth(), 1 - deslocamento);
  return Array.from({ length: total }, (_, i) => new Date(inicio.getFullYear(), inicio.getMonth(), inicio.getDate() + i));
}

async function carregar() {
  const dias = diasDoCalendario();
  const params = new URLSearchParams({ de: isoData(dias[0]), ate: isoData(dias.at(-1)) });
  if (estado.responsavel) params.set('responsavel', estado.responsavel);
  const periodo = `de=${isoData(dias[0])}&ate=${isoData(dias.at(-1))}`;
  const [atividades, tarefas, feriados] = await Promise.all([api.get(`/api/agenda?${params}`),
    api.get(`/api/tarefas/agenda?${params}`), api.get(`/api/feriados/dias?${periodo}`)]);
  estado.feriados = Object.fromEntries(feriados.map((d) => [d.data, d]));
  estado.atividades = atividades;
  estado.prazosTarefas = tarefas.flatMap(prazosDaTarefa);
  desenhar();
}

/**
 * Uma tarefa vira ate dois itens na agenda: o prazo fatal e o prazo final (se for em outro dia).
 * Os itens de tarefa nao tem horario e aparecem no topo do dia.
 */
function prazosDaTarefa(t) {
  const item = (data, tipo) => ({
    chave: `${t.id}-${tipo}`, tarefaId: t.id, tarefa: true, tipo, data,
    inicio: `${data}T00:00:00`, titulo: t.titulo, concluido: t.status === 'CONCLUIDA',
    responsavelNome: t.atribuidoANome, clienteId: t.clienteId, clienteNome: t.clienteNome,
    processoId: t.processoId, processoNumero: t.processoNumero, modelo: t.modelo,
  });
  const itens = [];
  if (t.prazoFatal) itens.push(item(t.prazoFatal, 'FATAL'));
  if (t.prazo && t.prazo !== t.prazoFatal) itens.push(item(t.prazo, 'FINAL'));
  return itens;
}

/** Itens do dia: prazos de tarefas primeiro (fatal antes do final), depois as atividades por horario. */
function atividadesDoDia(iso) {
  const tarefas = estado.prazosTarefas.filter((p) => p.data === iso)
    .sort((a, b) => (a.tipo === b.tipo ? 0 : a.tipo === 'FATAL' ? -1 : 1));
  return [...tarefas, ...estado.atividades.filter((a) => a.inicio.startsWith(iso))];
}

/** Coluna de horario: atividades mostram a hora; prazos de tarefa, a palavra "Prazo". */
function horaItem(a) {
  if (a.tarefa) return '<span class="ativ-prazo">Prazo</span>';
  return `${fmtHora(a.inicio)}${a.fim ? `<small>${fmtHora(a.fim)}</small>` : ''}`;
}

/** "Prazo fatal · tarefa" / "Audiencia" */
function rotuloTipo(a) {
  return a.tarefa ? `${a.tipo === 'FATAL' ? 'Prazo fatal' : 'Prazo final'} · tarefa` : nome(a.tipo);
}

async function concluirTarefa(id, concluida) {
  await api.patch(`/api/tarefas/${id}/status`, { status: concluida ? 'CONCLUIDA' : 'PENDENTE' });
  await carregar();
}

// ---------- Desenho ----------
function desenhar() {
  const titulo = estado.mes.toLocaleDateString('pt-BR', { month: 'long', year: 'numeric' });
  raiz.querySelector('#mes-titulo').textContent = titulo.charAt(0).toUpperCase() + titulo.slice(1);
  desenharResumo();
  desenharDia();
  desenharCalendario();
}

/** Controle do planejado no mes. */
function desenharResumo() {
  const prefixo = isoData(estado.mes).slice(0, 7); // "2026-12"
  const doMes = [...estado.atividades, ...estado.prazosTarefas].filter((a) => a.inicio.startsWith(prefixo));
  const feitas = doMes.filter((a) => a.concluido).length;
  const atrasadas = doMes.filter((a) => !a.concluido && a.inicio.slice(0, 10) < hojeISO()).length;
  const pct = doMes.length ? Math.round((feitas / doMes.length) * 100) : 0;
  // "Prazos" soma as atividades do tipo Prazo e os prazos fatais das tarefas
  const porTipo = (...tipos) => doMes.filter((a) => tipos.includes(a.tipo)).length;

  raiz.querySelector('#agenda-resumo').innerHTML = `
    <div class="resumo-item"><span class="resumo-valor">${doMes.length}</span><span class="resumo-rotulo">Planejadas no mês</span></div>
    <div class="resumo-item resumo-progresso">
      <span class="resumo-valor">${feitas}<small> / ${doMes.length}</small></span>
      <span class="resumo-rotulo">Concluídas · ${pct}%</span>
      <div class="barra"><div class="feito" style="width:${pct}%"></div></div>
    </div>
    <div class="resumo-item"><span class="resumo-valor ${atrasadas ? 'texto-danger' : ''}">${atrasadas}</span><span class="resumo-rotulo">Pendentes de dias passados</span></div>
    <div class="resumo-item"><span class="resumo-valor">${porTipo('AUDIENCIA')}</span><span class="resumo-rotulo">Audiências</span></div>
    <div class="resumo-item"><span class="resumo-valor">${porTipo('PRAZO', 'FATAL')}</span><span class="resumo-rotulo">Prazos</span></div>`;
}

/** Painel da esquerda: agenda do dia selecionado, em forma de checklist. */
function desenharDia() {
  const lista = atividadesDoDia(estado.dia);
  const feitas = lista.filter((a) => a.concluido).length;
  const hoje = estado.dia === hojeISO();

  const painel = raiz.querySelector('#agenda-dia');
  painel.innerHTML = `
    <div class="agenda-dia-topo">
      <span class="agenda-dia-rotulo">${hoje ? 'Agenda de hoje' : 'Agenda do dia'}</span>
      <h2>${esc(dataPorExtenso(estado.dia))}</h2>
      <span class="muted pequeno">${lista.length ? `${feitas} de ${lista.length} concluída${lista.length > 1 ? 's' : ''}` : 'Nenhuma atividade'}</span>
      ${estado.feriados[estado.dia] ? `<div class="dia-feriado">${esc(estado.feriados[estado.dia].descricao)} · prazos não correm</div>` : ''}
    </div>
    ${lista.length ? `<ul class="checklist">${lista.map(itemChecklist).join('')}</ul>`
      : '<p class="vazio">Dia livre. Adicione uma atividade para planejar.</p>'}
    <button class="btn btn-adicionar" data-novo>${ICONE.mais}Adicionar atividade neste dia</button>`;

  painel.querySelector('[data-novo]').addEventListener('click', () => formulario({ data: estado.dia }));
  painel.querySelectorAll('input[data-check], input[data-check-tarefa]').forEach((c) => c.addEventListener('change', async () => {
    try {
      if (c.dataset.checkTarefa) await concluirTarefa(Number(c.dataset.checkTarefa), c.checked);
      else await alternarConcluido(Number(c.dataset.check), c.checked);
    } catch (e) {
      c.checked = !c.checked; // desfaz a marcacao se o servidor recusar
      aviso('Atenção', e.message);
    }
  }));
  painel.querySelectorAll('[data-abrir], [data-abrir-tarefa]').forEach((li) => {
    li.addEventListener('click', (ev) => { if (!ev.target.closest('.check')) abrirItem(li.dataset); }); // o checkbox nao abre
    li.addEventListener('keydown', (ev) => { if (ev.key === 'Enter') abrirItem(li.dataset); });
  });
}

/** Abre uma atividade (data-abrir) ou uma tarefa (data-abrir-tarefa). */
function abrirItem(dados) {
  if (dados.abrirTarefa) abrirTarefa(Number(dados.abrirTarefa), { aoMudar: carregar });
  else detalhe(Number(dados.abrir));
}

function itemChecklist(a) {
  const atributos = a.tarefa ? `data-abrir-tarefa="${a.tarefaId}"` : `data-abrir="${a.id}"`;
  const check = a.tarefa ? `data-check-tarefa="${a.tarefaId}"` : `data-check="${a.id}"`;
  return `<li class="ativ ${a.concluido ? 'feita' : ''} ${a.tarefa ? 'ativ-tarefa' : ''}" ${atributos} tabindex="0">
    <label class="check" title="${a.tarefa ? 'Concluir a tarefa' : 'Marcar como concluída'}">
      <input type="checkbox" ${check} ${a.concluido ? 'checked' : ''}><span></span>
    </label>
    <div class="ativ-hora">${horaItem(a)}</div>
    <div class="ativ-corpo">
      <div class="ativ-titulo">${esc(a.titulo)}</div>
      <div class="sub"><span class="ponto tipo-${a.tipo}"></span>${rotuloTipo(a)}${a.responsavelNome ? ' · ' + esc(a.responsavelNome) : ''}</div>
      ${linhaCliente(a)}
    </div>
  </li>`;
}

/** Calendario mensal da direita. */
function desenharCalendario() {
  const mesAtual = estado.mes.getMonth();
  const hoje = hojeISO();
  const cal = raiz.querySelector('#calendario');

  cal.innerHTML = `
    <div class="cal-semana">${SEMANA.map((d) => `<span>${d}</span>`).join('')}</div>
    <div class="cal-grade">
      ${diasDoCalendario().map((d) => {
        const iso = isoData(d);
        const lista = atividadesDoDia(iso);
        const feriado = estado.feriados[iso];
        const classes = ['cal-dia',
          d.getMonth() !== mesAtual && 'fora',
          feriado && 'feriado',
          iso === hoje && 'hoje',
          iso === estado.dia && 'selecionado',
          iso < hoje && 'passado'].filter(Boolean).join(' ');
        return `<div class="${classes}" data-dia="${iso}" role="button" tabindex="0" aria-label="${esc(dataPorExtenso(iso))}: ${lista.length} atividade(s)">
          <span class="cal-num">${d.getDate()}</span>
          ${feriado ? `<span class="cal-feriado" title="${esc(feriado.descricao)}">${feriado.tipo === 'RECESSO' ? 'Recesso' : esc(feriado.descricao)}</span>` : ''}
          ${lista.slice(0, MAX_POR_DIA).map((a) => `
            <span class="cal-ativ tipo-${a.tipo} ${a.concluido ? 'feita' : ''}" title="${a.tarefa ? rotuloTipo(a) : fmtHora(a.inicio)} · ${esc(a.titulo)}${a.clienteNome ? ' · ' + esc(a.clienteNome) : ''}">
              <span class="ponto"></span><span>${esc(a.titulo)}</span>
            </span>`).join('')}
          ${lista.length > MAX_POR_DIA ? `<span class="cal-mais">+${lista.length - MAX_POR_DIA} mais</span>` : ''}
        </div>`;
      }).join('')}
    </div>`;

  cal.querySelectorAll('.cal-dia').forEach((c) => {
    const abrir = () => selecionarDia(c.dataset.dia);
    c.addEventListener('click', abrir);
    c.addEventListener('keydown', (ev) => { if (ev.key === 'Enter' || ev.key === ' ') { ev.preventDefault(); abrir(); } });
  });
}

function selecionarDia(iso) {
  estado.dia = iso;
  // Dia de outro mes: navega para aquele mes
  if (iso.slice(0, 7) !== isoData(estado.mes).slice(0, 7)) {
    estado.mes = primeiroDoMes(toDate(iso));
    carregar().then(() => resumoDoDia(iso));
    return;
  }
  desenharDia();
  desenharCalendario();
  resumoDoDia(iso);
}

// ---------- Popup do dia ----------
function resumoDoDia(iso) {
  const lista = atividadesDoDia(iso);
  const { el, fechar } = abrirModal(`
    <span class="agenda-dia-rotulo">${lista.length} atividade${lista.length === 1 ? '' : 's'}</span>
    <h2>${esc(dataPorExtenso(iso, true))}</h2>
    ${estado.feriados[iso] ? `<div class="dia-feriado">${esc(estado.feriados[iso].descricao)} · prazos não correm</div>` : ''}
    <div class="resumo-dia">
      ${lista.length ? lista.map((a) => `
        <div class="resumo-ativ ${a.concluido ? 'feita' : ''}">
          <div class="resumo-ativ-topo">
            <span class="ativ-hora">${horaItem(a)}</span>
            <div class="ativ-corpo">
              <div class="ativ-titulo">${esc(a.titulo)}</div>
              <div class="sub"><span class="ponto tipo-${a.tipo}"></span>${rotuloTipo(a)}${a.responsavelNome ? ' · ' + esc(a.responsavelNome) : ''}${a.concluido ? ' · Concluída' : ''}</div>
              ${linhaCliente(a)}
              ${a.descricao ? `<p class="resumo-desc">${esc(resumir(a.descricao, 140))}</p>` : ''}
            </div>
          </div>
          <div class="resumo-ativ-acoes">
            ${a.tarefa ? `<button class="btn btn-peq" data-abrir-tarefa="${a.tarefaId}">Abrir tarefa</button>`
              : `<button class="btn btn-peq" data-abrir="${a.id}">Abrir atividade</button>`}
            ${a.processoId ? `<button class="btn btn-peq" data-processo="${a.processoId}">Ver processo</button>` : ''}
          </div>
        </div>`).join('') : '<p class="vazio">Nenhuma atividade neste dia.</p>'}
    </div>
    <div class="modal-rodape">
      <button type="button" class="btn" data-fechar>Fechar</button>
      <button type="button" class="btn btn-primario" data-novo>${ICONE.mais}Nova atividade neste dia</button>
    </div>`);

  el.querySelectorAll('[data-abrir], [data-abrir-tarefa]').forEach((b) => b.addEventListener('click', () => { fechar(); abrirItem(b.dataset); }));
  el.querySelectorAll('[data-processo]').forEach((b) => b.addEventListener('click', () => { fechar(); location.hash = `#/processos/${b.dataset.processo}`; }));
  el.querySelector('[data-novo]').addEventListener('click', () => { fechar(); formulario({ data: iso }); });
}

// ---------- Detalhe da atividade ----------
function detalhe(id) {
  const a = estado.atividades.find((x) => x.id === id);
  if (!a) return;
  const data = a.inicio.slice(0, 10);
  const horario = fmtHora(a.inicio) + (a.fim ? ' às ' + fmtHora(a.fim) : '');

  const linhas = [
    ['Data', esc(dataPorExtenso(data, true))],
    ['Horário', horario],
    a.local && ['Local', esc(a.local)],
    ['Responsável', esc(a.responsavelNome ?? '—')],
    a.clienteNome && ['Cliente', `${esc(a.clienteNome)}
      <button type="button" class="link-acao" data-cliente>Ver cliente${ICONE.seta}</button>`],
    a.processoNumero && ['Processo', `${esc(a.processoNumero)}
      <button type="button" class="link-acao" data-processo>Ver processo${ICONE.seta}</button>`],
    a.criadoPorNome && ['Criada por', esc(a.criadoPorNome)],
  ].filter(Boolean);

  const { el, fechar, erro } = abrirModal(`
    <div class="detalhe-topo">
      <span class="tag tag-tipo tipo-${a.tipo}"><span class="ponto"></span>${nome(a.tipo)}</span>
      ${a.concluido ? '<span class="tag ok">Concluída</span>' : ''}
    </div>
    <h2>${esc(a.titulo)}</h2>
    <dl class="detalhe">${linhas.map(([k, v]) => `<dt>${k}</dt><dd>${v}</dd>`).join('')}</dl>
    ${a.descricao ? `<div class="detalhe-desc">${esc(a.descricao)}</div>` : ''}
    <div id="modal-erro"></div>
    <div class="modal-rodape modal-rodape-dividido">
      <button type="button" class="btn btn-perigo" data-excluir>Excluir</button>
      <span class="direita">
        <button type="button" class="btn" data-concluir>${a.concluido ? 'Reabrir' : 'Marcar como concluída'}</button>
        <button type="button" class="btn btn-primario" data-editar>Editar</button>
      </span>
    </div>`);

  el.querySelector('[data-editar]').addEventListener('click', () => { fechar(); formulario({ atividade: a }); });
  el.querySelector('[data-processo]')?.addEventListener('click', () => { fechar(); location.hash = `#/processos/${a.processoId}`; });
  el.querySelector('[data-cliente]')?.addEventListener('click', () => { fechar(); location.hash = `#/clientes/${a.clienteId}/agenda`; });
  el.querySelector('[data-concluir]').addEventListener('click', async () => {
    try { await alternarConcluido(a.id, !a.concluido); fechar(); } catch (e) { erro(e.message); }
  });
  el.querySelector('[data-excluir]').addEventListener('click', () => {
    fechar();
    excluir({ titulo: 'Excluir atividade', url: `/api/agenda/${a.id}`, depois: carregar,
      texto: `Excluir <strong>${esc(a.titulo)}</strong> da agenda? Esta ação não pode ser desfeita.` });
  });
}

async function alternarConcluido(id, concluido) {
  await api.patch(`/api/agenda/${id}/concluido`, { concluido });
  await carregar();
}

// ---------- Formulario (nova / editar) ----------
let cacheProcessos = null;

async function formulario({ atividade = null, data = hojeISO(), cliente = null }) {
  cacheProcessos ??= await api.get('/api/processos/opcoes');
  const a = atividade;
  const dataInicial = a ? a.inicio.slice(0, 10) : data;
  const horaInicial = a ? a.inicio.slice(11, 16) : '09:00';
  const horaFim = a?.fim ? a.fim.slice(11, 16) : '';
  const respInicial = a ? a.responsavelId : usuarioAtual.id;

  const { el, fechar, erro } = abrirModal(`
    <h2>${a ? 'Editar atividade' : 'Nova atividade'}</h2>
    <p class="subtitulo">${a ? 'Altere os dados e salve.' : 'Planeje uma atividade na agenda do escritório.'}</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <label>Título <input type="text" name="titulo" maxlength="200" value="${esc(a?.titulo ?? '')}" placeholder="Ex.: Reunião com João"></label>
      <div class="campo">
        <span>Cliente <span class="opcional">(opcional · busque um cadastrado ou cadastre um novo)</span></span>
        <div id="campo-cliente"></div>
      </div>
      <div class="linha-2">
        <label>Tipo
          <select name="tipo">${TIPOS.map((t) => `<option value="${t}" ${(a?.tipo ?? 'TAREFA') === t ? 'selected' : ''}>${nome(t)}</option>`).join('')}</select>
        </label>
        <label>Data <input type="date" name="data" value="${dataInicial}"></label>
      </div>
      <div class="linha-2">
        <label>Início <input type="time" name="hora" value="${horaInicial}"></label>
        <label><span>Término <span class="opcional">(opcional · sem término ocupa ${DURACAO_PADRAO} min)</span></span><input type="time" name="horaFim" value="${horaFim}"></label>
      </div>
      <div id="disponibilidade" class="disp" aria-live="polite"></div>
      <label><span>Local <span class="opcional">(opcional)</span></span><input type="text" name="local" maxlength="200" value="${esc(a?.local ?? '')}" placeholder="Ex.: Fórum Central, sala 12"></label>
      <div class="linha-2">
        <label>Responsável
          <select name="responsavelId">
            ${estado.colaboradores.map((c) => `<option value="${c.id}" ${c.id === respInicial ? 'selected' : ''}>${esc(c.nome)}</option>`).join('')}
          </select>
        </label>
        <label><span>Processo <span class="opcional">(opcional)</span></span>
          <select name="processoId"></select>
        </label>
      </div>
      <label><span>Descrição <span class="opcional">(opcional)</span></span><textarea name="descricao" rows="3" maxlength="2000">${esc(a?.descricao ?? '')}</textarea></label>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">${a ? 'Salvar alterações' : 'Adicionar à agenda'}</button>
      </div>
    </form>`);

  const form = el.querySelector('form');
  const f = form.elements;
  f.titulo.focus();

  // Processos: com cliente escolhido, mostra so os processos dele
  const preencherProcessos = (clienteId, selecionadoId) => {
    const lista = clienteId ? cacheProcessos.filter((p) => p.clienteId === clienteId) : cacheProcessos;
    const vazio = clienteId ? 'Nenhum processo deste cliente' : 'Nenhum processo cadastrado';
    f.processoId.innerHTML = `<option value="">${lista.length ? 'Nenhum' : vazio}</option>`
      + lista.map((p) => `<option value="${p.id}">${esc(p.numero)}${clienteId ? '' : ' · ' + esc(p.cliente)}</option>`).join('');
    f.processoId.disabled = !lista.length;
    f.processoId.value = lista.some((p) => p.id === selecionadoId) ? String(selecionadoId) : '';
  };

  const campo = campoCliente(el.querySelector('#campo-cliente'), {
    inicial: a?.clienteId ? { id: a.clienteId, nome: a.clienteNome } : cliente,
    aoMudar: (c) => preencherProcessos(c?.id ?? null, Number(f.processoId.value) || null),
  });
  preencherProcessos(a?.clienteId ?? cliente?.id ?? null, a?.processoId ?? null);

  // Escolher um processo sem cliente preenche o cliente automaticamente
  f.processoId.addEventListener('change', () => {
    const p = cacheProcessos.find((x) => x.id === Number(f.processoId.value));
    if (p && !campo.valor()) campo.definir({ id: p.clienteId, nome: p.cliente });
  });

  // ---- Disponibilidade do responsavel: horarios ocupados, livres e aviso de choque ----
  let ocupados = [];
  let pedidoDisp = 0;
  const disp = el.querySelector('#disponibilidade');
  const duracao = () => {
    const ini = minutos(f.hora.value), fim = minutos(f.horaFim.value);
    return ini != null && fim != null && fim > ini ? fim - ini : DURACAO_PADRAO;
  };
  const choqueAtual = () => {
    if (f.tipo.value === 'PRAZO' || !f.hora.value) return null;
    const ini = minutos(f.hora.value), fim = ini + duracao();
    return ocupados.find((o) => ini < o.fim && o.ini < fim) ?? null;
  };
  const desenharDisp = () => {
    if (f.tipo.value === 'PRAZO') {
      disp.innerHTML = '<p class="nota">Atividades do tipo Prazo marcam um vencimento e não ocupam horário na agenda.</p>';
      return;
    }
    if (!f.data.value || !f.responsavelId.value) { disp.innerHTML = ''; return; }
    const pessoa = estado.colaboradores.find((c) => c.id === Number(f.responsavelId.value))?.nome ?? 'Responsável';
    const dur = duracao();
    const choque = choqueAtual();
    const agora = f.data.value === hojeISO() ? new Date().getHours() * 60 + new Date().getMinutes() : -1;
    const livres = [];
    for (let m = DIA_INICIO; m + dur <= DIA_FIM; m += 30) {
      if (m < agora) continue;
      if (!ocupados.some((o) => m < o.fim && o.ini < m + dur)) livres.push(m);
    }
    disp.innerHTML = `
      <div class="disp-topo">
        <span>Agenda de <strong>${esc(pessoa.split(' ')[0])}</strong> · ${esc(dataPorExtenso(f.data.value))}</span>
        ${choque ? '<span class="tag danger">Choque de horário</span>'
          : f.hora.value ? '<span class="tag ok">Horário livre</span>' : ''}
      </div>
      ${choque ? `<div class="disp-alerta">Já existe <strong>${esc(choque.titulo)}</strong> das ${hhmm(choque.ini)} às ${hhmm(choque.fim)}. Escolha um horário livre abaixo.</div>` : ''}
      ${ocupados.length ? `<div class="disp-linha"><span class="disp-rotulo">Ocupado</span><div class="disp-chips">
        ${ocupados.map((o) => `<span class="disp-ocupado" title="${esc(o.titulo)}">${hhmm(o.ini)}–${hhmm(o.fim)} · ${esc(o.titulo)}</span>`).join('')}
      </div></div>` : ''}
      <div class="disp-linha"><span class="disp-rotulo">Livre${dur !== DURACAO_PADRAO ? ` (${dur} min)` : ''}</span><div class="disp-chips">
        ${livres.length ? livres.map((m) => `<button type="button" class="disp-livre ${hhmm(m) === f.hora.value ? 'ativo' : ''}" data-slot="${m}">${hhmm(m)}</button>`).join('')
          : `<span class="muted pequeno">${agora >= 0 ? `Não há mais horários livres hoje entre ${hhmm(DIA_INICIO)} e ${hhmm(DIA_FIM)}.`
            : `Nenhum horário livre entre ${hhmm(DIA_INICIO)} e ${hhmm(DIA_FIM)}.`} Você ainda pode digitar outro horário.</span>`}
      </div></div>`;
    disp.querySelectorAll('[data-slot]').forEach((b) => b.addEventListener('click', () => {
      const m = Number(b.dataset.slot);
      const temFim = !!f.horaFim.value;
      const d = duracao();
      f.hora.value = hhmm(m);
      if (temFim) f.horaFim.value = hhmm(m + d); // mantem a duracao escolhida
      desenharDisp();
    }));
  };
  const carregarDisp = async () => {
    const pedido = ++pedidoDisp;
    if (!f.data.value || !f.responsavelId.value) { ocupados = []; desenharDisp(); return; }
    const lista = await api.get(`/api/agenda?de=${f.data.value}&ate=${f.data.value}&responsavel=${f.responsavelId.value}`);
    if (pedido !== pedidoDisp) return; // resposta antiga (a pessoa trocou o dia/responsavel no meio)
    ocupados = lista.filter((o) => o.id !== a?.id && o.tipo !== 'PRAZO').map((o) => {
      const ini = minutos(o.inicio.slice(11, 16));
      const fim = o.fim && o.fim.slice(0, 10) === o.inicio.slice(0, 10) && minutos(o.fim.slice(11, 16)) > ini
        ? minutos(o.fim.slice(11, 16)) : ini + DURACAO_PADRAO;
      return { ini, fim, titulo: o.titulo };
    });
    desenharDisp();
  };
  f.data.addEventListener('change', carregarDisp);
  f.responsavelId.addEventListener('change', carregarDisp);
  ['tipo', 'hora', 'horaFim'].forEach((n) => f[n].addEventListener('input', desenharDisp));
  f.tipo.addEventListener('change', desenharDisp);
  carregarDisp();

  aoEnviar(form, erro, async () => {
    if (!f.titulo.value.trim()) return erro('Informe o título.');
    if (campo.textoPendente()) return erro('Selecione o cliente na lista (ou a opção de cadastrar), ou apague o nome.');
    if (!f.data.value || !f.hora.value) return erro('Informe a data e o horário de início.');
    if (f.horaFim.value && f.horaFim.value <= f.hora.value) return erro('O término deve ser depois do início.');
    const choque = choqueAtual();
    if (choque) return erro(`Choque de horário: já existe "${choque.titulo}" das ${hhmm(choque.ini)} às ${hhmm(choque.fim)}. Escolha um horário livre.`);

    const corpo = {
      titulo: f.titulo.value,
      tipo: f.tipo.value,
      inicio: `${f.data.value}T${f.hora.value}`,
      fim: f.horaFim.value ? `${f.data.value}T${f.horaFim.value}` : null,
      local: f.local.value,
      descricao: f.descricao.value,
      responsavelId: f.responsavelId.value ? Number(f.responsavelId.value) : null,
      processoId: f.processoId.value ? Number(f.processoId.value) : null,
      clienteId: campo.valor()?.id ?? null,
    };
    if (a) await api.put(`/api/agenda/${a.id}`, corpo);
    else await api.post('/api/agenda', corpo);
    fechar();
    // Vai para o mes/dia da atividade salva
    estado.dia = f.data.value;
    estado.mes = primeiroDoMes(toDate(f.data.value));
    await carregar();
  });
}

/** Linha "Cliente · Proc. numero" (quando houver). */
function linhaCliente(a) {
  if (!a.clienteNome && !a.processoNumero) return '';
  const partes = [
    a.clienteNome && `<span class="cliente-chip">${ICONE.pessoa}${esc(a.clienteNome)}</span>`,
    a.processoNumero && `Proc. ${esc(a.processoNumero)}`,
  ].filter(Boolean);
  return `<div class="sub">${partes.join(' · ')}</div>`;
}

function resumir(texto, max) {
  return texto.length > max ? texto.slice(0, max - 1) + '…' : texto;
}
