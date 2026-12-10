// Pagina do processo: dados, prazo, agenda, tarefas e financeiro vinculados.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, nome, fmtData, fmtHora, fmtMoeda, tagPrazo, diasAte } from '../util.js';
import { usuarioAtual } from '../app.js';
import { excluir } from '../modal.js';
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
  const linhas = [
    ['Cliente', `<a href="#/clientes/${p.clienteId}">${esc(p.clienteNome)}</a>${p.posicao ? ` <span class="muted">· ${esc(p.posicao)}</span>` : ''}`],
    ['Parte contrária', esc(p.parteContraria)],
    ['Área', esc(p.area)],
    ['Vara / tribunal', esc(p.vara)],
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
        <div class="ficha-tags">${tagStatus(p.status)}${p.area ? `<span class="tag">${esc(p.area)}</span>` : ''}</div>
        <h2>${esc(p.numero)}</h2>
        <div class="ficha-contatos"><span>${esc(p.clienteNome)}${p.parteContraria ? ' × ' + esc(p.parteContraria) : ''}</span></div>
      </div>
      <div class="ficha-acoes">
        <button class="btn" data-editar>${ICONE.editar}Editar processo</button>
        ${usuarioAtual.gestor ? `<button class="btn btn-icone btn-perigo" data-excluir title="Excluir processo" aria-label="Excluir processo">${ICONE.lixo}</button>` : ''}
      </div>
    </section>

    <div class="grid-3-2">
      <section class="card">
        <div class="card-header"><h2>Dados do processo</h2></div>
        <dl class="dados">${linhas.map(([k, v]) => `<dt>${k}</dt><dd>${v}</dd>`).join('')}</dl>
        ${p.descricao ? `<h3 class="secao-titulo espaco-topo">Descrição</h3><div class="detalhe-desc sem-margem">${esc(p.descricao)}</div>` : ''}
      </section>
      <div class="coluna">
        <section class="card prazo-card ${dias != null && dias <= 3 && p.status === 'ATIVO' ? 'urgente' : ''}">
          <span class="resumo-rotulo">Próximo prazo</span>
          ${p.proximoPrazo ? `<div class="prazo-data">${fmtData(p.proximoPrazo)}</div>
            <div>${p.status === 'ATIVO' ? tagPrazo(dias) : ''} ${p.descricaoPrazo ? `<span class="muted">${esc(p.descricaoPrazo)}</span>` : ''}</div>`
            : '<p class="vazio">Nenhum prazo informado.</p>'}
        </section>
        <section class="card">
          <div class="card-header"><h2>Financeiro do processo</h2><a href="#/clientes/${p.clienteId}/financeiro">Ver tudo</a></div>
          ${d.lancamentos.length ? `
            <div class="fin-mini">
              <div><span class="resumo-rotulo">Recebido</span><strong class="texto-ok">${fmtMoeda(soma(entradas.filter((l) => l.pagoEm)))}</strong></div>
              <div><span class="resumo-rotulo">A receber</span><strong>${fmtMoeda(soma(entradas.filter((l) => !l.pagoEm)))}</strong></div>
            </div>
            <ul class="lista">${d.lancamentos.map((l) => `
              <li><div><div class="principal">${esc(l.descricao)}</div><div class="sub">${fmtData(l.vencimento)} · ${nome(l.categoria)}</div></div>
                <div class="direita"><div class="valor-${l.tipo}">${l.tipo === 'SAIDA' ? '−' : '+'} ${fmtMoeda(l.valor)}</div>${tagSituacao(l)}</div></li>`).join('')}</ul>`
            : '<p class="vazio">Nenhum lançamento vinculado a este processo.</p>'}
        </section>
      </div>
    </div>

    <div class="grid-2 espaco-topo">
      <section class="card">
        <div class="card-header"><h2>Tarefas</h2><button class="btn btn-peq" data-nova-tarefa>${ICONE.mais}Nova tarefa</button></div>
        <div id="proc-tarefas">${listaTarefas(d.tarefas)}</div>
      </section>
      <section class="card">
        <div class="card-header"><h2>Agenda do processo</h2><a href="#/agenda">Abrir agenda</a></div>
        ${d.atividades.length ? `<ul class="lista">${d.atividades.map((a) => `
          <li class="${a.concluido ? 'concluida' : ''}"><span class="hora">${fmtHora(a.inicio)}</span>
            <div><div class="principal">${esc(a.titulo)}</div>
            <div class="sub">${fmtData(a.inicio.slice(0, 10))} · <span class="ponto tipo-${a.tipo}"></span>${nome(a.tipo)}${a.responsavelNome ? ' · ' + esc(a.responsavelNome) : ''}${a.concluido ? ' · Concluída' : ''}</div></div>
          </li>`).join('')}</ul>` : '<p class="vazio">Nenhuma atividade vinculada. Ao criar uma atividade na agenda, selecione este processo.</p>'}
      </section>
    </div>

    <section class="card espaco-topo">
      <div class="card-header"><h2>Histórico de alterações</h2></div>
      <div id="proc-historico"></div>
    </section>`;
  listaHistorico(el.querySelector('#proc-historico'), { processoId: p.id });

  const cliente = { id: p.clienteId, nome: p.clienteNome };
  el.querySelector('[data-editar]').addEventListener('click', () =>
    formularioProcesso({ cliente, processo: p, colaboradores, aoSalvar: recarregar }));
  el.querySelector('[data-excluir]')?.addEventListener('click', () => excluir({
    titulo: 'Excluir processo', url: `/api/processos/${p.id}`,
    texto: `Excluir o processo <strong>${esc(p.numero)}</strong>? Processos com registros vinculados não podem ser excluídos — nesse caso, altere o status para Arquivado ou Encerrado.`,
    depois: () => { location.hash = `#/clientes/${p.clienteId}/processos`; },
  }));

  el.querySelector('[data-nova-tarefa]').addEventListener('click', () => formularioTarefa({
    processoFixo: { id: p.id, numero: p.numero, clienteId: p.clienteId, clienteNome: p.clienteNome },
    aoSalvar: async (t) => { await recarregar(); abrirTarefa(t.id, { aoMudar: recarregar }); },
  }));
  ligarAcoesTarefas(el.querySelector('#proc-tarefas'), { aoMudar: recarregar });
}
