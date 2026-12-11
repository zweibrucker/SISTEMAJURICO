// Ficha do cliente: cabecalho + abas (visao geral, processos e servicos, atendimentos, tarefas, arquivos, calculos, financeiro).
// A aba fica na URL: #/clientes/5/financeiro
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import {
  esc, nome, iniciais, mascaraDoc, mascaraTelefone, mascaraCep, fmtData, fmtHora,
  rotuloDia, tagPrazo, diasAte, isoData, TIPOS_SERVICO, rotuloStatus, emAndamento,
} from '../util.js';
import { usuarioAtual } from '../app.js';
import { abrirModal, aoEnviar, aviso, excluir } from '../modal.js';
import { formularioCliente } from './clienteForm.js';
import { formularioProcesso } from './processoForm.js';
import { renderTarefas } from './clienteTarefas.js';
import { renderArquivos } from './clienteArquivos.js';
import { renderCalculos } from './clienteCalculos.js';
import { renderFinanceiro } from './clienteFinanceiro.js';
import { listaHistorico } from '../historico.js';

const ABAS = [
  { id: 'visao', rotulo: 'Visão geral' },
  { id: 'agenda', rotulo: 'Agenda', conta: (c) => c.atividadesFuturas },
  { id: 'processos', rotulo: 'Processos e serviços', conta: (c) => c.processosTotal },
  { id: 'atendimentos', rotulo: 'Atendimentos', conta: (c) => c.atendimentos },
  { id: 'tarefas', rotulo: 'Tarefas', conta: (c) => c.tarefasAbertas },
  { id: 'arquivos', rotulo: 'Arquivos', conta: (c) => c.anexos },
  { id: 'calculos', rotulo: 'Cálculos' },
  { id: 'financeiro', rotulo: 'Financeiro' },
  { id: 'historico', rotulo: 'Histórico' },
];

const CANAIS = ['PRESENCIAL', 'TELEFONE', 'WHATSAPP', 'EMAIL', 'VIDEO', 'ANOTACAO'];

// Contexto compartilhado com as abas
const ctx = { id: null, cliente: null, processos: [], colaboradores: [], raiz: null, aba: 'visao' };

export async function renderCliente(el, id, aba) {
  ctx.id = id;
  ctx.raiz = el;
  const [cliente, processos, colaboradores] = await Promise.all([
    api.get(`/api/clientes/${id}`), api.get(`/api/processos?cliente=${id}`), api.get('/api/colaboradores'),
  ]);
  Object.assign(ctx, { cliente, processos, colaboradores });

  el.innerHTML = `
    <a class="voltar" href="#/clientes">${ICONE.voltar}Clientes</a>
    <section class="card ficha-topo" id="ficha-topo"></section>
    <nav class="abas abas-pagina" id="cliente-abas" role="tablist"></nav>
    <div id="cliente-aba"></div>`;
  el.dataset.cliente = id;

  desenharTopo();
  await mostrarAba(aba);
}

/** Chamado pelo roteador: se a ficha ja esta aberta, so troca a aba. */
export function trocarAbaCliente(el, id, aba) {
  if (el.dataset.cliente !== id || ctx.id !== id || !el.querySelector('#cliente-abas')) return false;
  mostrarAba(aba);
  return true;
}

/** Recarrega cabecalho, contadores e lista de processos (apos qualquer alteracao). */
export async function recarregarCliente() {
  const [cliente, processos] = await Promise.all([
    api.get(`/api/clientes/${ctx.id}`), api.get(`/api/processos?cliente=${ctx.id}`),
  ]);
  Object.assign(ctx, { cliente, processos });
  desenharTopo();
  desenharAbas();
}

async function mostrarAba(aba) {
  ctx.aba = ABAS.some((a) => a.id === aba) ? aba : 'visao';
  desenharAbas();
  const painel = ctx.raiz.querySelector('#cliente-aba');
  painel.innerHTML = '<p class="muted">Carregando…</p>';
  const render = {
    visao: renderVisao, agenda: renderAgendaCliente, processos: renderProcessos, atendimentos: renderAtendimentos,
    tarefas: renderTarefas, arquivos: renderArquivos, calculos: renderCalculos, financeiro: renderFinanceiro, historico: renderHistoricoCliente,
  }[ctx.aba];
  try {
    await render(painel, ctx);
  } catch (e) {
    painel.innerHTML = `<div class="erro">${esc(e.message)}</div>`;
  }
}

// ---------- Cabecalho ----------
function desenharTopo() {
  const c = ctx.cliente;
  const contatos = [
    c.documento && `<span>${c.tipo === 'PJ' ? 'CNPJ' : 'CPF'} ${esc(mascaraDoc(c.documento, c.tipo))}</span>`,
    c.celular && `<span>${esc(mascaraTelefone(c.celular))}</span>`,
    c.telefone && `<span>${esc(mascaraTelefone(c.telefone))}</span>`,
    c.email && `<a href="mailto:${esc(c.email)}">${esc(c.email)}</a>`,
  ].filter(Boolean);

  const topo = ctx.raiz.querySelector('#ficha-topo');
  topo.innerHTML = `
    <span class="avatar avatar-grande">${esc(iniciais(c.nome))}</span>
    <div class="ficha-ident">
      <div class="ficha-tags">
        <span class="tag">${nome(c.tipo)}</span>
        ${c.incompleto ? '<span class="tag warn">Cadastro incompleto</span>' : ''}
        ${c.processosAtivos ? `<span class="tag accent">${c.processosAtivos} em andamento</span>` : ''}
      </div>
      <h2>${esc(c.nome)}</h2>
      ${c.nomeFantasia ? `<div class="muted">${esc(c.nomeFantasia)}</div>` : ''}
      <div class="ficha-contatos">${contatos.join('') || '<span class="muted">Sem documento ou contato cadastrado</span>'}</div>
    </div>
    <div class="ficha-acoes">
      <button class="btn" data-editar>${ICONE.editar}Editar cadastro</button>
      ${usuarioAtual.gestor ? `<button class="btn btn-icone btn-perigo" data-excluir title="Excluir cliente" aria-label="Excluir cliente">${ICONE.lixo}</button>` : ''}
    </div>`;

  topo.querySelector('[data-editar]').addEventListener('click', () =>
    formularioCliente({ cliente: ctx.cliente, aoSalvar: async () => { await recarregarCliente(); if (ctx.aba === 'visao' || ctx.aba === 'financeiro') mostrarAba(ctx.aba); } }));
  topo.querySelector('[data-excluir]')?.addEventListener('click', excluirCliente);
}

function excluirCliente() {
  excluir({
    titulo: 'Excluir cliente', url: `/api/clientes/${ctx.id}`, depois: () => { location.hash = '#/clientes'; },
    texto: `Excluir <strong>${esc(ctx.cliente.nome)}</strong>? Só é possível excluir clientes sem processos, atendimentos, arquivos, tarefas, cálculos, lançamentos ou atividades vinculadas.`,
  });
}

function desenharAbas() {
  const nav = ctx.raiz.querySelector('#cliente-abas');
  nav.innerHTML = ABAS.map((a) => {
    const n = a.conta?.(ctx.cliente);
    return `<a class="aba ${a.id === ctx.aba ? 'ativa' : ''}" role="tab" aria-selected="${a.id === ctx.aba}"
      href="#/clientes/${ctx.id}/${a.id}">${a.rotulo}${n ? `<span class="aba-conta">${n}</span>` : ''}</a>`;
  }).join('');
}

// ---------- Visao geral ----------
function renderVisao(painel) {
  const c = ctx.cliente;
  const grupo = (titulo, linhas) => {
    const itens = linhas.filter(([, v]) => v);
    return itens.length ? `<h3 class="secao-titulo">${titulo}</h3>
      <dl class="dados">${itens.map(([k, v]) => `<dt>${k}</dt><dd>${v}</dd>`).join('')}</dl>` : '';
  };
  const logradouro = [[c.logradouro, c.numero].filter(Boolean).join(', '), c.complemento].filter(Boolean).join(' · ');

  const dados = [
    grupo('Identificação', c.tipo === 'PF' ? [
      ['CPF', c.documento && esc(mascaraDoc(c.documento, 'PF'))],
      ['RG', c.rg && esc(c.rg + (c.rgOrgao ? ' · ' + c.rgOrgao : ''))],
      ['Nascimento', c.dataNascimento && `${fmtData(c.dataNascimento)} · ${idade(c.dataNascimento)} anos`],
      ['Estado civil', esc(c.estadoCivil)],
      ['Nacionalidade', esc(c.nacionalidade)],
      ['Profissão', esc(c.profissao)],
      ['Mãe', esc(c.nomeMae)],
    ] : [
      ['CNPJ', c.documento && esc(mascaraDoc(c.documento, 'PJ'))],
      ['Nome fantasia', esc(c.nomeFantasia)],
      ['Insc. estadual', esc(c.inscricaoEstadual)],
      ['Representante', esc(c.representanteLegal)],
    ]),
    grupo('Contato', [
      ['Celular', c.celular && esc(mascaraTelefone(c.celular))],
      ['Telefone', c.telefone && esc(mascaraTelefone(c.telefone))],
      ['E-mail', c.email && `<a href="mailto:${esc(c.email)}">${esc(c.email)}</a>`],
    ]),
    grupo('Endereço', [
      ['Logradouro', esc(logradouro)],
      ['Bairro', esc(c.bairro)],
      ['Cidade', esc([c.cidade, c.uf].filter(Boolean).join('/'))],
      ['CEP', c.cep && mascaraCep(c.cep)],
    ]),
    grupo('Dados bancários', [
      ['Banco', esc(c.banco)],
      ['Agência / conta', [c.agencia, c.conta].filter(Boolean).map(esc).join(' / ') + (c.tipoConta ? ` · ${esc(c.tipoConta)}` : '')],
      ['PIX', esc(c.pix)],
    ]),
  ].join('');

  painel.innerHTML = `
    <div class="grid-3-2">
      <section class="card">
        <div class="card-header"><h2>Dados do cliente</h2><span class="muted pequeno">Cliente desde ${fmtData(c.criadoEm.slice(0, 10))}</span></div>
        ${dados || '<p class="vazio">Nenhum dado além do nome. Use “Editar cadastro” para completar.</p>'}
        ${c.observacoes ? `<h3 class="secao-titulo">Observações</h3><div class="detalhe-desc sem-margem">${esc(c.observacoes)}</div>` : ''}
      </section>
      <div class="coluna">
        <section class="card mini-kpis">
          ${[['Em andamento', c.processosAtivos, 'processos'], ['Tarefas abertas', c.tarefasAbertas, 'tarefas'],
             ['Atendimentos', c.atendimentos, 'atendimentos'], ['Arquivos', c.anexos, 'arquivos']]
            .map(([r, n, aba]) => `<a class="mini-kpi" href="#/clientes/${c.id}/${aba}"><span class="resumo-valor">${n}</span><span class="resumo-rotulo">${r}</span></a>`).join('')}
        </section>
        <section class="card">
          <div class="card-header"><h2>Próximas atividades</h2><a href="#/clientes/${c.id}/agenda">Ver todas</a></div>
          ${c.proximasAtividades.length ? `<ul class="lista">${c.proximasAtividades.map((a) => `
            <li><span class="hora">${fmtHora(a.inicio)}</span>
              <div><div class="principal">${esc(a.titulo)}</div>
              <div class="sub">${rotuloDia(a.inicio)} · <span class="ponto tipo-${a.tipo}"></span>${nome(a.tipo)}${a.processoNumero ? ' · ' + esc(a.processoNumero) : ''}</div></div>
            </li>`).join('')}</ul>` : '<p class="vazio">Nenhuma atividade agendada para este cliente.</p>'}
        </section>
      </div>
    </div>`;
}

// ---------- Agenda do cliente ----------
async function renderAgendaCliente(painel) {
  const lista = await api.get(`/api/agenda/cliente/${ctx.id}`);
  const hoje = isoData(new Date());
  // Proximas em ordem cronologica; anteriores da mais recente para a mais antiga
  const proximas = lista.filter((a) => a.inicio.slice(0, 10) >= hoje).reverse();
  const anteriores = lista.filter((a) => a.inicio.slice(0, 10) < hoje);

  const item = (a) => `
    <li class="ativ ${a.concluido ? 'feita' : ''}">
      <label class="check" title="${a.concluido ? 'Reabrir' : 'Marcar como concluída'}">
        <input type="checkbox" data-check="${a.id}" ${a.concluido ? 'checked' : ''}><span></span>
      </label>
      <div class="ativ-hora">${fmtData(a.inicio.slice(0, 10)).slice(0, 5)}<small>${fmtHora(a.inicio)}</small></div>
      <div class="ativ-corpo">
        <div class="ativ-titulo">${esc(a.titulo)}</div>
        <div class="sub"><span class="ponto tipo-${a.tipo}"></span>${nome(a.tipo)} · ${rotuloDia(a.inicio)}${a.responsavelNome ? ' · ' + esc(a.responsavelNome) : ''}${a.local ? ' · ' + esc(a.local) : ''}${a.processoNumero ? ` · <a href="#/processos/${a.processoId}">${esc(a.processoNumero)}</a>` : ''}</div>
        ${a.descricao ? `<p class="resumo-desc">${esc(a.descricao)}</p>` : ''}
      </div>
      <a class="btn btn-peq" href="#/agenda" data-ir="${a.inicio.slice(0, 10)}">Ver na agenda</a>
    </li>`;

  painel.innerHTML = `
    <div class="aba-barra">
      <p class="muted">Audiências, reuniões, prazos e demais atividades deste cliente.</p>
      <button class="btn btn-primario" data-novo>${ICONE.mais}Nova atividade</button>
    </div>
    <section class="card">
      <h3 class="secao-titulo">Próximas</h3>
      ${proximas.length ? `<ul class="checklist">${proximas.map(item).join('')}</ul>` : '<p class="vazio">Nenhuma atividade agendada.</p>'}
      ${anteriores.length ? `<h3 class="secao-titulo espaco-topo">Anteriores</h3><ul class="checklist">${anteriores.map(item).join('')}</ul>` : ''}
    </section>`;

  painel.querySelector('[data-novo]').addEventListener('click', () => {
    // A agenda abre o formulario ja com este cliente
    sessionStorage.setItem('agenda-nova', JSON.stringify({ cliente: { id: ctx.cliente.id, nome: ctx.cliente.nome } }));
    location.hash = '#/agenda';
  });
  painel.querySelectorAll('[data-ir]').forEach((b) => b.addEventListener('click', () =>
    sessionStorage.setItem('agenda-nova', JSON.stringify({ dia: b.dataset.ir }))));
  painel.querySelectorAll('[data-check]').forEach((c) => c.addEventListener('change', async () => {
    try {
      await api.patch(`/api/agenda/${c.dataset.check}/concluido`, { concluido: c.checked });
      await recarregarCliente();
      await renderAgendaCliente(painel);
    } catch (e) { c.checked = !c.checked; aviso('Atenção', e.message); }
  }));
}

function idade(iso) {
  const n = new Date(iso + 'T00:00:00');
  const h = new Date();
  return h.getFullYear() - n.getFullYear() - (h < new Date(h.getFullYear(), n.getMonth(), n.getDate()) ? 1 : 0);
}

// ---------- Processos e servicos ----------
function renderProcessos(painel) {
  const lista = ctx.processos;
  const judiciais = lista.filter((p) => p.tipo === 'JUDICIAL').length;
  const servicos = lista.length - judiciais;
  const contagem = [
    judiciais ? `${judiciais} processo${judiciais > 1 ? 's' : ''} judicia${judiciais > 1 ? 'is' : 'l'}` : '',
    servicos ? `${servicos} serviço${servicos > 1 ? 's' : ''}` : '',
  ].filter(Boolean).join(' · ');
  painel.innerHTML = `
    <div class="aba-barra">
      <p class="muted">${contagem || 'Processos judiciais, análises, revisões, processos administrativos e consultorias.'}</p>
      <button class="btn btn-primario" data-novo>${ICONE.mais}Novo processo ou serviço</button>
    </div>
    <section class="card">
      ${lista.length ? `<div class="tabela-rolagem"><table class="tabela-clicavel">
        <thead><tr><th>Número / título</th><th>Tipo · área</th><th>Parte contrária</th><th>Responsável</th><th>Status</th><th>Próximo prazo</th></tr></thead>
        <tbody>${lista.map((p) => `
          <tr data-id="${p.id}" tabindex="0">
            <td><a class="cliente-link ${p.tipo === 'JUDICIAL' ? 'nowrap' : ''}" href="#/processos/${p.id}">${esc(p.referencia)}</a>${p.tipo === 'ADMINISTRATIVO' && p.numero ? `<span class="sub">Protocolo ${esc(p.numero)}</span>` : ''}${p.tipo === 'JUDICIAL' && p.titulo ? `<span class="sub">${esc(p.titulo)}</span>` : ''}</td>
            <td><span class="tag">${esc(TIPOS_SERVICO[p.tipo] ?? p.tipo)}</span>${p.area || p.posicao ? `<span class="sub">${esc([p.area, p.posicao].filter(Boolean).join(' · '))}</span>` : ''}</td>
            <td>${esc(p.parteContraria ?? '—')}</td>
            <td>${esc(p.responsavelNome ?? '—')}</td>
            <td>${tagStatus(p.status, p.tipo)}</td>
            <td>${p.proximoPrazo && emAndamento(p.status) ? `${fmtData(p.proximoPrazo)} ${tagPrazo(diasAte(p.proximoPrazo))}${p.descricaoPrazo ? `<span class="sub">${esc(p.descricaoPrazo)}</span>` : ''}` : '<span class="muted">—</span>'}</td>
          </tr>`).join('')}</tbody></table></div>`
        : '<p class="vazio">Nenhum processo ou serviço cadastrado para este cliente.</p>'}
    </section>`;

  painel.querySelector('[data-novo]').addEventListener('click', () => formularioProcesso({
    cliente: ctx.cliente, colaboradores: ctx.colaboradores,
    aoSalvar: async () => { await recarregarCliente(); renderProcessos(painel); },
  }));
  painel.querySelectorAll('tr[data-id]').forEach((tr) => {
    const abrir = () => { location.hash = `#/processos/${tr.dataset.id}`; };
    tr.addEventListener('click', (ev) => { if (!ev.target.closest('a')) abrir(); });
    tr.addEventListener('keydown', (ev) => { if (ev.key === 'Enter') abrir(); });
  });
}

export function tagStatus(status, tipo) {
  const cls = { ATIVO: 'ok', SUSPENSO: 'warn', AGUARDANDO_CLIENTE: 'warn', CONCLUIDO: 'ok' }[status] ?? '';
  return `<span class="tag ${cls}">${rotuloStatus(status, tipo)}</span>`;
}

/** <option>s com os processos e servicos do cliente (para formularios das abas). */
export function opcoesProcessos(selecionado) {
  return `<option value="">Nenhum (geral do cliente)</option>` + ctx.processos.map((p) => {
    const rotulo = p.tipo === 'JUDICIAL' ? `${p.referencia}${p.area ? ' · ' + p.area : ''}` : `${TIPOS_SERVICO[p.tipo] ?? p.tipo}: ${p.referencia}`;
    return `<option value="${p.id}" ${p.id === selecionado ? 'selected' : ''}>${esc(rotulo)}</option>`;
  }).join('');
}

// ---------- Atendimentos ----------
async function renderAtendimentos(painel) {
  const lista = await api.get(`/api/clientes/${ctx.id}/atendimentos`);
  painel.innerHTML = `
    <div class="aba-barra">
      <p class="muted">Histórico de contatos, reuniões e anotações sobre o cliente.</p>
      <button class="btn btn-primario" data-novo>${ICONE.mais}Registrar atendimento</button>
    </div>
    <section class="card">
      ${lista.length ? `<ol class="linha-tempo">${lista.map((a) => `
        <li>
          <div class="lt-data"><strong>${fmtData(a.data.slice(0, 10))}</strong><span>${fmtHora(a.data)}</span></div>
          <div class="lt-corpo">
            <div class="lt-topo">
              <span class="tag">${nome(a.canal)}</span>
              <span class="lt-titulo">${esc(a.assunto)}</span>
              <span class="lt-acoes">
                <button class="btn btn-icone" data-editar="${a.id}" title="Editar" aria-label="Editar">${ICONE.editar}</button>
                <button class="btn btn-icone btn-perigo" data-excluir="${a.id}" title="Excluir" aria-label="Excluir">${ICONE.lixo}</button>
              </span>
            </div>
            ${a.descricao ? `<p class="lt-texto">${esc(a.descricao)}</p>` : ''}
            <div class="sub">${a.autorNome ? 'Registrado por ' + esc(a.autorNome) : ''}${a.processoNumero ? ` · <a href="#/processos/${a.processoId}">${esc(a.processoNumero)}</a>` : ''}</div>
          </div>
        </li>`).join('')}</ol>`
        : '<p class="vazio">Nenhum atendimento registrado.</p>'}
    </section>`;

  const recarregar = async () => { await recarregarCliente(); await renderAtendimentos(painel); };
  painel.querySelector('[data-novo]').addEventListener('click', () => formularioAtendimento(null, recarregar));
  painel.querySelectorAll('[data-editar]').forEach((b) => b.addEventListener('click', () =>
    formularioAtendimento(lista.find((a) => a.id === Number(b.dataset.editar)), recarregar)));
  painel.querySelectorAll('[data-excluir]').forEach((b) => b.addEventListener('click', () => {
    const a = lista.find((x) => x.id === Number(b.dataset.excluir));
    excluir({ titulo: 'Excluir atendimento', texto: `Excluir o registro <strong>${esc(a.assunto)}</strong>?`,
      url: `/api/clientes/${ctx.id}/atendimentos/${a.id}`, depois: recarregar });
  }));
}

function formularioAtendimento(a, aoSalvar) {
  const agora = new Date();
  const dataIni = a ? a.data.slice(0, 16) : `${isoData(agora)}T${String(agora.getHours()).padStart(2, '0')}:${String(agora.getMinutes()).padStart(2, '0')}`;
  const { el, fechar, erro } = abrirModal(`
    <h2>${a ? 'Editar atendimento' : 'Registrar atendimento'}</h2>
    <p class="subtitulo">${esc(ctx.cliente.nome)}</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <div class="linha-2">
        <label>Data e hora <input type="datetime-local" name="data" value="${dataIni}"></label>
        <label>Canal
          <select name="canal">${CANAIS.map((c) => `<option value="${c}" ${(a?.canal ?? 'PRESENCIAL') === c ? 'selected' : ''}>${nome(c)}</option>`).join('')}</select>
        </label>
      </div>
      <label>Assunto <input type="text" name="assunto" maxlength="200" value="${esc(a?.assunto ?? '')}" placeholder="Ex.: Reunião inicial sobre rescisão"></label>
      <label><span>Processo <span class="opcional">(opcional)</span></span><select name="processoId">${opcoesProcessos(a?.processoId)}</select></label>
      <label><span>Relato <span class="opcional">(o que foi conversado, documentos pedidos, próximos passos)</span></span>
        <textarea name="descricao" rows="5" maxlength="4000">${esc(a?.descricao ?? '')}</textarea></label>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">${a ? 'Salvar alterações' : 'Registrar'}</button>
      </div>
    </form>`);
  const form = el.querySelector('form');
  const f = form.elements;
  f.assunto.focus();

  aoEnviar(form, erro, async () => {
    if (!f.data.value) return erro('Informe a data e a hora.');
    if (!f.assunto.value.trim()) return erro('Informe o assunto.');
    const corpo = {
      data: f.data.value, canal: f.canal.value, assunto: f.assunto.value, descricao: f.descricao.value,
      processoId: f.processoId.value ? Number(f.processoId.value) : null,
    };
    if (a) await api.put(`/api/clientes/${ctx.id}/atendimentos/${a.id}`, corpo);
    else await api.post(`/api/clientes/${ctx.id}/atendimentos`, corpo);
    fechar();
    await aoSalvar();
  });
}

// ---------- Historico ----------
async function renderHistoricoCliente(painel) {
  painel.innerHTML = `<section class="card">
    <div class="card-header"><h2>Histórico de alterações</h2><span class="muted pequeno">cliente, processos, tarefas, atendimentos, arquivos, cálculos e financeiro</span></div>
    <div data-historico></div></section>`;
  await listaHistorico(painel.querySelector('[data-historico]'), { clienteId: ctx.id });
}
