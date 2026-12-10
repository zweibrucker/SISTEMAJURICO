// Aba "Financeiro": resumo (recebido, a receber, despesas, saldo), conta bancaria do cliente e lancamentos.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, nome, fmtData, fmtMoeda, fmtNumero, parseMoeda, hojeISO } from '../util.js';
import { abrirModal, aoEnviar, aviso, excluir } from '../modal.js';
import { recarregarCliente, opcoesProcessos } from './cliente.js';
import { formularioCliente } from './clienteForm.js';

const CATEGORIAS = {
  ENTRADA: ['HONORARIOS', 'ACORDO', 'SUCUMBENCIA', 'REEMBOLSO', 'OUTROS'],
  SAIDA: ['CUSTAS', 'PERICIA', 'REPASSE', 'REEMBOLSO', 'OUTROS'],
};
const FILTROS = [['todos', 'Todos'], ['ENTRADA', 'Entradas'], ['SAIDA', 'Saídas'], ['abertos', 'Em aberto']];

let filtro = 'todos';

export async function renderFinanceiro(painel, ctx) {
  const fin = await api.get(`/api/clientes/${ctx.id}/financeiro`);
  const r = fin.resumo;
  const cb = fin.contaBancaria;
  const recarregar = () => renderFinanceiro(painel, ctx);

  const visiveis = fin.lancamentos.filter((l) => filtro === 'todos' || l.tipo === filtro || (filtro === 'abertos' && !l.pagoEm));

  painel.innerHTML = `
    <div class="agenda-resumo fin-resumo">
      <div class="resumo-item"><span class="resumo-valor texto-ok">${fmtMoeda(r.entradasRecebidas)}</span><span class="resumo-rotulo">Recebido</span></div>
      <div class="resumo-item"><span class="resumo-valor">${fmtMoeda(r.entradasPendentes)}</span><span class="resumo-rotulo">A receber${Number(r.entradasAtrasadas) ? ` · <span class="texto-danger">${fmtMoeda(r.entradasAtrasadas)} atrasado</span>` : ''}</span></div>
      <div class="resumo-item"><span class="resumo-valor">${fmtMoeda(r.saidasPagas)}</span><span class="resumo-rotulo">Saídas pagas</span></div>
      <div class="resumo-item"><span class="resumo-valor">${fmtMoeda(r.saidasPendentes)}</span><span class="resumo-rotulo">Saídas a pagar</span></div>
      <div class="resumo-item"><span class="resumo-valor ${Number(r.saldoRealizado) < 0 ? 'texto-danger' : ''}">${fmtMoeda(r.saldoRealizado)}</span><span class="resumo-rotulo">Saldo realizado · previsto ${fmtMoeda(r.saldoPrevisto)}</span></div>
    </div>

    <div class="fin-grid">
      <section class="card">
        <div class="card-header fin-cabecalho">
          <div class="chips">${FILTROS.map(([id, rot]) => `<button class="chip ${filtro === id ? 'ativo' : ''}" data-filtro="${id}">${rot}</button>`).join('')}</div>
          <button class="btn btn-primario" data-novo>${ICONE.mais}Novo lançamento</button>
        </div>
        ${visiveis.length ? `<div class="tabela-rolagem"><table>
          <thead><tr><th>Vencimento</th><th>Descrição</th><th class="num">Valor</th><th>Situação</th><th></th></tr></thead>
          <tbody>${visiveis.map((l) => `
            <tr>
              <td class="nowrap">${fmtData(l.vencimento)}</td>
              <td><strong>${esc(l.descricao)}</strong>
                <span class="sub">${nome(l.tipo)} · ${nome(l.categoria)}${l.processoNumero ? ` · Proc. <a href="#/processos/${l.processoId}">${esc(l.processoNumero)}</a>` : ''}${l.conta ? ' · ' + esc(l.conta) : ''}</span></td>
              <td class="num nowrap valor-${l.tipo}">${l.tipo === 'SAIDA' ? '−' : '+'} ${fmtMoeda(l.valor)}</td>
              <td>${tagSituacao(l)}</td>
              <td class="nowrap direita-celula">
                ${l.pagoEm ? `<button class="btn btn-peq" data-reabrir="${l.id}">Desfazer</button>`
                  : `<button class="btn btn-peq" data-pagar="${l.id}">${l.tipo === 'ENTRADA' ? 'Recebido' : 'Pago'}</button>`}
                <button class="btn btn-icone" data-editar="${l.id}" title="Editar" aria-label="Editar">${ICONE.editar}</button>
                <button class="btn btn-icone btn-perigo" data-excluir="${l.id}" title="Excluir" aria-label="Excluir">${ICONE.lixo}</button>
              </td>
            </tr>`).join('')}</tbody></table></div>`
          : `<p class="vazio">${fin.lancamentos.length ? 'Nenhum lançamento neste filtro.' : 'Nenhum lançamento. Registre honorários, acordos, custas e repasses deste cliente.'}</p>`}
      </section>

      <section class="card conta-bancaria">
        <div class="card-header"><h2>Conta do cliente</h2><button class="btn btn-peq" data-conta>Editar</button></div>
        ${cb.banco || cb.conta || cb.pix ? `<dl class="dados dados-compacto">
          ${[['Banco', cb.banco], ['Agência', cb.agencia], ['Conta', cb.conta && cb.conta + (cb.tipoConta ? ` · ${cb.tipoConta}` : '')], ['PIX', cb.pix]]
            .filter(([, v]) => v).map(([k, v]) => `<dt>${k}</dt><dd>${esc(v)}</dd>`).join('')}
        </dl>` : '<p class="vazio">Sem dados bancários. Cadastre para facilitar os repasses.</p>'}
      </section>
    </div>`;

  painel.querySelectorAll('[data-filtro]').forEach((b) => b.addEventListener('click', () => { filtro = b.dataset.filtro; recarregar(); }));
  painel.querySelector('[data-novo]').addEventListener('click', () => formularioLancamento(ctx, null, recarregar));
  painel.querySelector('[data-conta]').addEventListener('click', () =>
    formularioCliente({ cliente: ctx.cliente, aoSalvar: async () => { await recarregarCliente(); await recarregar(); } }));

  const achar = (id) => fin.lancamentos.find((l) => l.id === Number(id));
  const pagamento = async (id, pagoEm) => {
    try { await api.patch(`/api/clientes/${ctx.id}/lancamentos/${id}/pagamento`, { pagoEm }); await recarregar(); } catch (e) { aviso('Atenção', e.message); }
  };
  painel.querySelectorAll('[data-pagar]').forEach((b) => b.addEventListener('click', () => pagamento(b.dataset.pagar, hojeISO())));
  painel.querySelectorAll('[data-reabrir]').forEach((b) => b.addEventListener('click', () => pagamento(b.dataset.reabrir, null)));
  painel.querySelectorAll('[data-editar]').forEach((b) => b.addEventListener('click', () => formularioLancamento(ctx, achar(b.dataset.editar), recarregar)));
  painel.querySelectorAll('[data-excluir]').forEach((b) => b.addEventListener('click', () => {
    const l = achar(b.dataset.excluir);
    excluir({ titulo: 'Excluir lançamento', texto: `Excluir <strong>${esc(l.descricao)}</strong> (${fmtMoeda(l.valor)})?`,
      url: `/api/clientes/${ctx.id}/lancamentos/${l.id}`, depois: recarregar });
  }));
}

export function tagSituacao(l) {
  if (l.situacao === 'PAGO') return `<span class="tag ok">${l.tipo === 'ENTRADA' ? 'Recebido' : 'Pago'} ${fmtData(l.pagoEm)}</span>`;
  if (l.situacao === 'ATRASADO') return '<span class="tag danger">Atrasado</span>';
  return '<span class="tag warn">Pendente</span>';
}

function formularioLancamento(ctx, l, aoSalvar) {
  const tipoIni = l?.tipo ?? 'ENTRADA';
  const { el, fechar, erro } = abrirModal(`
    <h2>${l ? 'Editar lançamento' : 'Novo lançamento'}</h2>
    <p class="subtitulo">${esc(ctx.cliente.nome)}</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <div class="funcoes">
        <label class="funcao"><input type="radio" name="tipo" value="ENTRADA" ${tipoIni === 'ENTRADA' ? 'checked' : ''}>Entrada (a receber)</label>
        <label class="funcao"><input type="radio" name="tipo" value="SAIDA" ${tipoIni === 'SAIDA' ? 'checked' : ''}>Saída (despesa / repasse)</label>
      </div>
      <label>Descrição <input type="text" name="descricao" maxlength="200" value="${esc(l?.descricao ?? '')}" placeholder="Ex.: Honorários iniciais — parcela 1/3"></label>
      <div class="linha-2">
        <label>Categoria <select name="categoria"></select></label>
        <label>Valor (R$) <input type="text" name="valor" inputmode="decimal" value="${esc(fmtNumero(l?.valor))}" placeholder="0,00"></label>
      </div>
      <div class="linha-2">
        <label>Vencimento <input type="date" name="vencimento" value="${esc(l?.vencimento ?? hojeISO())}"></label>
        <label><span>Pago em <span class="opcional">(vazio = pendente)</span></span><input type="date" name="pagoEm" max="${hojeISO()}" value="${esc(l?.pagoEm ?? '')}"></label>
      </div>
      <div class="linha-2">
        <label><span>Processo <span class="opcional">(opcional)</span></span><select name="processoId">${opcoesProcessos(l?.processoId)}</select></label>
        <label><span>Conta / forma <span class="opcional">(opcional)</span></span><input type="text" name="conta" maxlength="200" value="${esc(l?.conta ?? '')}" placeholder="Ex.: PIX conta do escritório"></label>
      </div>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">${l ? 'Salvar alterações' : 'Adicionar lançamento'}</button>
      </div>
    </form>`);
  const form = el.querySelector('form');
  const f = form.elements;
  const tipo = () => form.querySelector('input[name=tipo]:checked').value;

  const preencherCategorias = (sel) => {
    const lista = CATEGORIAS[tipo()];
    f.categoria.innerHTML = lista.map((c) => `<option value="${c}" ${c === sel ? 'selected' : ''}>${nome(c)}</option>`).join('');
  };
  preencherCategorias(l?.categoria);
  form.querySelectorAll('input[name=tipo]').forEach((r) => r.addEventListener('change', () => preencherCategorias(f.categoria.value)));
  f.descricao.focus();

  aoEnviar(form, erro, async () => {
    const valor = parseMoeda(f.valor.value);
    if (!f.descricao.value.trim()) return erro('Informe a descrição.');
    if (valor == null || Number.isNaN(valor) || valor <= 0) return erro('Informe um valor válido (ex.: 1.500,00).');
    if (!f.vencimento.value) return erro('Informe o vencimento.');
    const corpo = {
      tipo: tipo(), categoria: f.categoria.value, descricao: f.descricao.value, valor,
      vencimento: f.vencimento.value, pagoEm: f.pagoEm.value || null, conta: f.conta.value,
      processoId: f.processoId.value ? Number(f.processoId.value) : null,
    };
    if (l) await api.put(`/api/clientes/${ctx.id}/lancamentos/${l.id}`, corpo);
    else await api.post(`/api/clientes/${ctx.id}/lancamentos`, corpo);
    fechar();
    await aoSalvar();
  });
}
