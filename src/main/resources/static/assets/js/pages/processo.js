// Pagina do processo ou servico: dados, prazo, agenda, tarefas, financeiro e (so judicial) movimentacoes nos tribunais.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, nome, fmtData, fmtHora, fmtMoeda, tagPrazo, diasAte, TIPOS_SERVICO, emAndamento } from '../util.js';
import { usuarioAtual, atualizarBadgeAlertas } from '../app.js';
import { excluir, aviso } from '../modal.js';
import { formularioProcesso } from './processoForm.js';
import { listaTarefas, ligarAcoesTarefas } from './clienteTarefas.js';
import { formularioTarefa } from '../tarefaForm.js';
import { abrirTarefa } from '../tarefaDetalhe.js';
import { tagSituacao } from './clienteFinanceiro.js';
import { tagStatus } from './cliente.js';
import { listaHistorico } from '../historico.js';

export async function renderProcesso(el, id) {
  if (!id) { location.hash = '#/clientes'; return; }
  const [d, colaboradores] = await Promise.all([api.get(`/api/processos/${id}`), api.get('/api/colaboradores')]);
  const p = d.processo;
  const recarregar = () => renderProcesso(el, id);

  const dias = p.proximoPrazo ? diasAte(p.proximoPrazo) : null;
  const judicial = p.tipo === 'JUDICIAL';
  const tipoNome = TIPOS_SERVICO[p.tipo] ?? 'Processo';
  const oQue = judicial ? 'processo' : 'serviço';
  const linhas = [
    ['Cliente', `<a href="#/clientes/${p.clienteId}">${esc(p.clienteNome)}</a>${p.posicao ? ` <span class="muted">· ${esc(p.posicao)}</span>` : ''}`],
    judicial && p.titulo ? ['Título', esc(p.titulo)] : [],
    p.tipo === 'ADMINISTRATIVO' ? ['Protocolo', esc(p.numero)] : [],
    [judicial || p.tipo === 'ADMINISTRATIVO' || p.tipo === 'CONSULTORIA' ? 'Parte contrária' : 'Parte envolvida', esc(p.parteContraria)],
    ['Área', esc(p.area)],
    [p.tipo === 'ADMINISTRATIVO' ? 'Órgão' : 'Vara / tribunal', esc(p.vara)],
    ['Responsável', esc(p.responsavelNome)],
    ['Valor da causa', p.valorCausa != null && fmtMoeda(p.valorCausa)],
    ['Cadastrado em', fmtData(p.criadoEm.slice(0, 10))],
  ].filter(([, v]) => v);

  const entradas = d.lancamentos.filter((l) => l.tipo === 'ENTRADA');
  const soma = (lista) => lista.reduce((s, l) => s + Number(l.valor), 0);

  el.innerHTML = `
    <a class="voltar" href="#/clientes/${p.clienteId}/processos">${ICONE.voltar}${esc(p.clienteNome)}</a>
    <section class="card ficha-topo">
      <div class="ficha-ident">
        <div class="ficha-tags"><span class="tag">${esc(tipoNome)}</span>${tagStatus(p.status, p.tipo)}${p.area ? `<span class="tag">${esc(p.area)}</span>` : ''}</div>
        <h2>${esc(p.referencia)}</h2>
        <div class="ficha-contatos"><span>${esc(p.clienteNome)}${p.parteContraria ? ' × ' + esc(p.parteContraria) : ''}</span></div>
      </div>
      <div class="ficha-acoes">
        <button class="btn" data-editar>${ICONE.editar}Editar ${oQue}</button>
        ${usuarioAtual.gestor ? `<button class="btn btn-icone btn-perigo" data-excluir title="Excluir ${oQue}" aria-label="Excluir ${oQue}">${ICONE.lixo}</button>` : ''}
      </div>
    </section>

    <div class="grid-3-2">
      <section class="card">
        <div class="card-header"><h2>Dados do ${oQue}</h2></div>
        <dl class="dados">${linhas.map(([k, v]) => `<dt>${k}</dt><dd>${v}</dd>`).join('')}</dl>
        ${p.descricao ? `<h3 class="secao-titulo espaco-topo">Descrição</h3><div class="detalhe-desc sem-margem">${esc(p.descricao)}</div>` : ''}
      </section>
      <div class="coluna">
        <section class="card prazo-card ${dias != null && dias <= 3 && emAndamento(p.status) ? 'urgente' : ''}">
          <span class="resumo-rotulo">${judicial || p.tipo === 'ADMINISTRATIVO' ? 'Próximo prazo' : 'Prazo de entrega'}</span>
          ${p.proximoPrazo ? `<div class="prazo-data">${fmtData(p.proximoPrazo)}</div>
            <div>${emAndamento(p.status) ? tagPrazo(dias) : ''} ${p.descricaoPrazo ? `<span class="muted">${esc(p.descricaoPrazo)}</span>` : ''}</div>`
            : '<p class="vazio">Nenhum prazo informado.</p>'}
        </section>
        <section class="card">
          <div class="card-header"><h2>Financeiro do ${oQue}</h2><a href="#/clientes/${p.clienteId}/financeiro">Ver tudo</a></div>
          ${d.lancamentos.length ? `
            <div class="fin-mini">
              <div><span class="resumo-rotulo">Recebido</span><strong class="texto-ok">${fmtMoeda(soma(entradas.filter((l) => l.pagoEm)))}</strong></div>
              <div><span class="resumo-rotulo">A receber</span><strong>${fmtMoeda(soma(entradas.filter((l) => !l.pagoEm)))}</strong></div>
            </div>
            <ul class="lista">${d.lancamentos.map((l) => `
              <li><div><div class="principal">${esc(l.descricao)}</div><div class="sub">${fmtData(l.vencimento)} · ${nome(l.categoria)}</div></div>
                <div class="direita"><div class="valor-${l.tipo}">${l.tipo === 'SAIDA' ? '−' : '+'} ${fmtMoeda(l.valor)}</div>${tagSituacao(l)}</div></li>`).join('')}</ul>`
            : '<p class="vazio">Nenhum lançamento vinculado a este ${oQue}.</p>'}
        </section>
      </div>
    </div>

    <div class="grid-2 espaco-topo">
      <section class="card">
        <div class="card-header"><h2>Tarefas</h2><button class="btn btn-peq" data-nova-tarefa>${ICONE.mais}Nova tarefa</button></div>
        <div id="proc-tarefas">${listaTarefas(d.tarefas)}</div>
      </section>
      <section class="card">
        <div class="card-header"><h2>Agenda do ${oQue}</h2><a href="#/agenda">Abrir agenda</a></div>
        ${d.atividades.length ? `<ul class="lista">${d.atividades.map((a) => `
          <li class="${a.concluido ? 'concluida' : ''}"><span class="hora">${fmtHora(a.inicio)}</span>
            <div><div class="principal">${esc(a.titulo)}</div>
            <div class="sub">${fmtData(a.inicio.slice(0, 10))} · <span class="ponto tipo-${a.tipo}"></span>${nome(a.tipo)}${a.responsavelNome ? ' · ' + esc(a.responsavelNome) : ''}${a.concluido ? ' · Concluída' : ''}</div></div>
          </li>`).join('')}</ul>` : '<p class="vazio">Nenhuma atividade vinculada. Ao criar uma atividade na agenda, selecione este ${oQue}.</p>'}
      </section>
    </div>

    ${judicial ? '<section class="card espaco-topo" id="proc-tribunais"></section>' : ''}

    <section class="card espaco-topo">
      <div class="card-header"><h2>Histórico de alterações</h2></div>
      <div id="proc-historico"></div>
    </section>`;
  listaHistorico(el.querySelector('#proc-historico'), { processoId: p.id });
  if (judicial) cardTribunais(el.querySelector('#proc-tribunais'), p.id);

  const cliente = { id: p.clienteId, nome: p.clienteNome };
  el.querySelector('[data-editar]').addEventListener('click', () =>
    formularioProcesso({ cliente, processo: p, colaboradores, aoSalvar: recarregar }));
  el.querySelector('[data-excluir]')?.addEventListener('click', () => excluir({
    titulo: `Excluir ${oQue}`, url: `/api/processos/${p.id}`,
    texto: `Excluir ${judicial ? 'o processo' : 'o serviço'} <strong>${esc(p.referencia)}</strong>? Se houver registros vinculados não dá para excluir — nesse caso, altere o status para ${judicial ? 'Arquivado ou Encerrado' : 'Concluído ou Cancelado'}.`,
    depois: () => { location.hash = `#/clientes/${p.clienteId}/processos`; },
  }));

  el.querySelector('[data-nova-tarefa]').addEventListener('click', () => formularioTarefa({
    processoFixo: { id: p.id, numero: p.referencia, clienteId: p.clienteId, clienteNome: p.clienteNome },
    aoSalvar: async (t) => { await recarregar(); abrirTarefa(t.id, { aoMudar: recarregar }); },
  }));
  ligarAcoesTarefas(el.querySelector('#proc-tarefas'), { aoMudar: recarregar });
}

/** Andamentos do DataJud e intimacoes do DJEN deste processo. */
async function cardTribunais(card, processoId) {
  let d;
  try { d = await api.get(`/api/tribunais/processos/${processoId}`); }
  catch (e) { card.innerHTML = `<div class="erro">Não foi possível carregar as movimentações. ${esc(e.message)}</div>`; return; }
  const novas = d.movimentacoes.filter((m) => !m.lida).length;
  const recarregar = () => cardTribunais(card, processoId);

  card.innerHTML = `
    <div class="card-header">
      <h2>Movimentações nos tribunais ${novas ? `<span class="tag warn">${novas === 1 ? '1 nova' : `${novas} novas`}</span>` : ''}</h2>
      <div class="barra-acoes">
        ${novas ? `<button class="btn btn-peq" data-mov-lidas>${ICONE.check}Marcar como lidas</button>` : ''}
        ${d.consultavel ? `<button class="btn btn-peq" data-mov-consultar>${ICONE.nuvem}Consultar agora</button>` : ''}
      </div>
    </div>
    ${d.intimacoes.length ? `
      <h3 class="secao-titulo">Intimações · DJEN</h3>
      <ul class="mov-lista espaco-baixo">${d.intimacoes.map((i) => `
        <li class="${i.lida ? '' : 'nova'}"><span class="mov-quando">${fmtData(i.data)}</span>
          <div><div class="principal">${esc(i.tipo || 'Publicação')}${i.lida ? '' : ' <span class="tag warn">Nova</span>'}</div>
          <div class="sub">${[esc(i.tribunal), esc(i.orgao)].filter(Boolean).join(' · ')} · <a href="#/intimacoes">ver texto</a></div></div>
        </li>`).join('')}</ul>
      <h3 class="secao-titulo">Andamentos · DataJud</h3>` : ''}
    ${d.movimentacoes.length ? `<ul class="mov-lista">${d.movimentacoes.map((m) => `
      <li class="${m.lida ? '' : 'nova'}"><span class="mov-quando">${fmtData(m.dataHora.slice(0, 10))}<br><span class="muted">${fmtHora(m.dataHora)}</span></span>
        <div><div class="principal">${esc(m.nome)}${m.lida ? '' : ' <span class="tag warn">Nova</span>'}</div>
        ${m.complemento ? `<div class="sub">${esc(m.complemento)}</div>` : ''}</div>
      </li>`).join('')}</ul>`
      : `<p class="vazio">${d.consultavel
        ? 'Nenhuma movimentação trazida ainda. A consulta ao DataJud é automática (7h e 13h) ou pelo botão "Consultar agora". Processos em segredo de justiça não aparecem na base pública do CNJ.'
        : 'O número deste processo não está no padrão CNJ (20 dígitos), por isso não é consultado no DataJud.'}</p>`}`;

  card.querySelector('[data-mov-lidas]')?.addEventListener('click', async () => {
    await api.post(`/api/tribunais/processos/${processoId}/lidas`);
    atualizarBadgeAlertas();
    recarregar();
  });
  card.querySelector('[data-mov-consultar]')?.addEventListener('click', async (ev) => {
    const b = ev.currentTarget;
    b.disabled = true;
    b.innerHTML = `${ICONE.nuvem}Consultando…`;
    try {
      const r = await api.post(`/api/tribunais/processos/${processoId}/atualizar`);
      if (!r.novas) aviso('Consulta concluída', 'Nenhuma movimentação nova no DataJud.');
    } catch (e) {
      aviso('Não foi possível consultar o DataJud', e.message);
    }
    atualizarBadgeAlertas();
    recarregar();
  });
}
