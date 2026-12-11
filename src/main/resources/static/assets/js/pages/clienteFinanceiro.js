// Aba "Financeiro": resumo (recebido, a receber, despesas, saldo), contratos de honorarios, conta bancaria e lancamentos.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, nome, fmtData, fmtMoeda, fmtNumero, parseMoeda, hojeISO } from '../util.js';
import { abrirModal, aoEnviar, aviso, excluir } from '../modal.js';
import { recarregarCliente, opcoesProcessos } from './cliente.js';
import { formularioCliente } from './clienteForm.js';
import { escolherEGerar } from './biblioteca.js';

const CATEGORIAS = {
  ENTRADA: ['HONORARIOS', 'ACORDO', 'SUCUMBENCIA', 'REEMBOLSO', 'OUTROS'],
  SAIDA: ['CUSTAS', 'PERICIA', 'REPASSE', 'REEMBOLSO', 'OUTROS'],
};
const FILTROS = [['todos', 'Todos'], ['ENTRADA', 'Entradas'], ['SAIDA', 'Saídas'], ['abertos', 'Em aberto']];

let filtro = 'todos';

export async function renderFinanceiro(painel, ctx) {
  const [fin, contratos] = await Promise.all([
    api.get(`/api/clientes/${ctx.id}/financeiro`),
    api.get(`/api/clientes/${ctx.id}/contratos`),
  ]);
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

    <section class="card espaco-baixo">
      <div class="card-header">
        <h2>Contratos de honorários</h2>
        <button class="btn" data-novo-contrato>${ICONE.mais}Novo contrato</button>
      </div>
      ${contratos.length ? `<ul class="contratos">${contratos.map(itemContrato).join('')}</ul>`
        : '<p class="vazio">Nenhum contrato. Cadastre os honorários combinados: o sistema cria as parcelas no financeiro e mostra quanto falta receber.</p>'}
    </section>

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
                ${l.pagoEm && l.tipo === 'ENTRADA' ? `<button class="btn btn-icone" data-recibo="${l.id}" title="Gerar recibo" aria-label="Gerar recibo">${ICONE.doc}</button>` : ''}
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
  painel.querySelectorAll('[data-recibo]').forEach((b) => b.addEventListener('click', () =>
    escolherEGerar({ cliente: ctx.cliente, lancamento: achar(b.dataset.recibo) }).catch((e) => aviso('Atenção', e.message))));

  painel.querySelector('[data-novo-contrato]').addEventListener('click', () => formularioContrato(ctx, recarregar));
  const contrato = (id) => contratos.find((c) => c.id === Number(id));
  painel.querySelectorAll('[data-exito]').forEach((b) => b.addEventListener('click', () => formularioExito(ctx, contrato(b.dataset.exito), recarregar)));
  painel.querySelectorAll('[data-excluir-contrato]').forEach((b) => b.addEventListener('click', () => {
    const c = contrato(b.dataset.excluirContrato);
    excluir({
      titulo: 'Excluir contrato',
      texto: `Excluir o contrato <strong>${esc(c.descricao)}</strong>? As parcelas ainda não recebidas saem do financeiro; as já recebidas continuam lá.`,
      url: `/api/clientes/${ctx.id}/contratos/${c.id}`, depois: recarregar,
    });
  }));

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

const TIPOS_CONTRATO = { FIXO: 'Valor fixo', MENSAL: 'Mensal', EXITO: 'Só êxito' };
const pct = (v) => `${String(Number(v)).replace('.', ',')}%`;

function resumoContrato(c) {
  const partes = [];
  if (c.tipo === 'FIXO') partes.push(c.parcelas > 1 ? `${fmtMoeda(c.valor)} em ${c.parcelas}x a partir de ${fmtData(c.primeiroVencimento)}` : `${fmtMoeda(c.valor)} à vista em ${fmtData(c.primeiroVencimento)}`);
  if (c.tipo === 'MENSAL') partes.push(`${fmtMoeda(c.valor)} por mês, ${c.parcelas} ${c.parcelas === 1 ? 'mês' : 'meses'} a partir de ${fmtData(c.primeiroVencimento)}`);
  if (c.percentualExito) partes.push(`${c.tipo === 'EXITO' ? '' : '+ '}${pct(c.percentualExito)} de êxito${c.exitoLancado ? ' (lançado)' : ''}`);
  return partes.join(' · ');
}

function itemContrato(c) {
  const total = Number(c.total);
  const feito = total ? Math.round((Number(c.recebido) / total) * 100) : 0;
  return `<li class="contrato">
    <div class="contrato-cabeca">
      <div>
        <div class="principal">${esc(c.descricao)} <span class="tag">${TIPOS_CONTRATO[c.tipo]}</span></div>
        <div class="sub">${resumoContrato(c)}${c.processoNumero ? ` · Proc. <a href="#/processos/${c.processoId}">${esc(c.processoNumero)}</a>` : ''}</div>
      </div>
      <div class="barra-acoes">
        ${c.percentualExito ? `<button class="btn btn-peq" data-exito="${c.id}">Lançar êxito</button>` : ''}
        <button class="btn btn-icone btn-perigo" data-excluir-contrato="${c.id}" title="Excluir contrato" aria-label="Excluir contrato">${ICONE.lixo}</button>
      </div>
    </div>
    ${total ? `<div class="contrato-progresso" role="progressbar" aria-valuenow="${feito}" aria-valuemin="0" aria-valuemax="100"><span style="width:${feito}%"></span></div>
    <div class="sub">Recebido <strong class="texto-ok">${fmtMoeda(c.recebido)}</strong> de ${fmtMoeda(c.total)} · falta ${fmtMoeda(c.aReceber)}${Number(c.atrasado) ? ` · <span class="texto-danger">${fmtMoeda(c.atrasado)} atrasado</span>` : ''} · ${c.pagos} de ${c.lancamentos} ${c.lancamentos === 1 ? 'lançamento recebido' : 'lançamentos recebidos'}</div>`
      : '<div class="sub">Nada lançado ainda: quando a causa terminar, use "Lançar êxito".</div>'}
  </li>`;
}

function formularioContrato(ctx, aoSalvar) {
  const { el, fechar, erro } = abrirModal(`
    <h2>Novo contrato de honorários</h2>
    <p class="subtitulo">${esc(ctx.cliente.nome)}</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <div class="funcoes" role="radiogroup" aria-label="Tipo de contrato">
        ${Object.entries(TIPOS_CONTRATO).map(([k, v], i) => `<label class="funcao"><input type="radio" name="tipo" value="${k}" ${i === 0 ? 'checked' : ''}>${v}</label>`).join('')}
      </div>
      <label>A que se refere <input type="text" name="descricao" maxlength="200" placeholder="Ex.: Reclamação trabalhista contra a empresa X"></label>
      <div class="linha-2" data-so="FIXO MENSAL">
        <label><span data-rotulo-valor>Valor total (R$)</span><input type="text" name="valor" inputmode="decimal" placeholder="0,00"></label>
        <label><span data-rotulo-parcelas>Parcelas</span><input type="number" name="parcelas" min="1" max="120" value="1"></label>
      </div>
      <div class="linha-2">
        <label data-so="FIXO MENSAL">1º vencimento <input type="date" name="primeiroVencimento" value="${hojeISO()}"></label>
        <label><span>Êxito (%) <span class="opcional" data-exito-opcional>(opcional)</span></span><input type="text" name="percentualExito" inputmode="decimal" placeholder="Ex.: 30"></label>
      </div>
      <label><span>Processo <span class="opcional">(opcional)</span></span><select name="processoId">${opcoesProcessos(null)}</select></label>
      <p class="nota" data-previa></p>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">Criar contrato</button>
      </div>
    </form>`);
  const form = el.querySelector('form');
  const f = form.elements;
  const tipo = () => form.querySelector('input[name=tipo]:checked').value;

  const atualizar = () => {
    const t = tipo();
    form.querySelectorAll('[data-so]').forEach((e) => { e.hidden = !e.dataset.so.split(' ').includes(t); });
    form.querySelector('[data-rotulo-valor]').textContent = t === 'MENSAL' ? 'Valor por mês (R$)' : 'Valor total (R$)';
    form.querySelector('[data-rotulo-parcelas]').textContent = t === 'MENSAL' ? 'Meses' : 'Parcelas';
    form.querySelector('[data-exito-opcional]').hidden = t === 'EXITO';
    const valor = parseMoeda(f.valor.value);
    const n = Number(f.parcelas.value) || 1;
    let previa = '';
    if (t === 'FIXO' && valor > 0) previa = n > 1 ? `Serão criadas ${n} parcelas de cerca de ${fmtMoeda(Math.floor((valor / n) * 100) / 100)} no financeiro, uma por mês.` : `Será criado 1 lançamento de ${fmtMoeda(valor)} no financeiro.`;
    if (t === 'MENSAL' && valor > 0) previa = `Serão criados ${n} lançamentos de ${fmtMoeda(valor)}, um por mês (total ${fmtMoeda(valor * n)}).`;
    if (t === 'EXITO') previa = 'Nada é lançado agora: quando a causa terminar, use "Lançar êxito" e informe o valor obtido.';
    form.querySelector('[data-previa]').textContent = previa;
  };
  form.querySelectorAll('input[name=tipo]').forEach((r) => r.addEventListener('change', atualizar));
  [f.valor, f.parcelas].forEach((c) => c.addEventListener('input', atualizar));
  atualizar();
  f.descricao.focus();

  aoEnviar(form, erro, async () => {
    const t = tipo();
    const valor = parseMoeda(f.valor.value);
    const exito = f.percentualExito.value.trim() ? parseMoeda(f.percentualExito.value) : null;
    if (!f.descricao.value.trim()) return erro('Informe a que se refere o contrato.');
    if (t !== 'EXITO' && !(valor > 0)) return erro('Informe um valor válido (ex.: 1.500,00).');
    if (exito != null && !(exito > 0 && exito <= 100)) return erro('A porcentagem de êxito deve ser entre 0,01 e 100.');
    if (t === 'EXITO' && exito == null) return erro('Informe a porcentagem de êxito.');
    await api.post(`/api/clientes/${ctx.id}/contratos`, {
      tipo: t, descricao: f.descricao.value,
      valor: t === 'EXITO' ? null : valor,
      parcelas: t === 'EXITO' ? null : Number(f.parcelas.value) || 1,
      primeiroVencimento: t === 'EXITO' ? null : f.primeiroVencimento.value || null,
      percentualExito: exito,
      processoId: f.processoId.value ? Number(f.processoId.value) : null,
    });
    fechar();
    await aoSalvar();
  });
}

function formularioExito(ctx, c, aoSalvar) {
  const { el, fechar, erro } = abrirModal(`
    <h2>Lançar honorários de êxito</h2>
    <p class="subtitulo">${esc(c.descricao)} · ${pct(c.percentualExito)} de êxito</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <div class="linha-2">
        <label>Valor obtido na causa (R$) <input type="text" name="valorObtido" inputmode="decimal" placeholder="0,00"></label>
        <label>Vencimento <input type="date" name="vencimento" value="${hojeISO()}"></label>
      </div>
      <p class="nota" data-previa>Informe o valor obtido (acordo, condenação, levantamento).</p>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">Lançar no financeiro</button>
      </div>
    </form>`);
  const form = el.querySelector('form');
  const f = form.elements;
  f.valorObtido.focus();
  f.valorObtido.addEventListener('input', () => {
    const v = parseMoeda(f.valorObtido.value);
    form.querySelector('[data-previa]').textContent = v > 0
      ? `Honorários: ${fmtMoeda(Math.round(v * Number(c.percentualExito)) / 100)} (${pct(c.percentualExito)} de ${fmtMoeda(v)}).`
      : 'Informe o valor obtido (acordo, condenação, levantamento).';
  });
  aoEnviar(form, erro, async () => {
    const v = parseMoeda(f.valorObtido.value);
    if (!(v > 0)) return erro('Informe um valor válido (ex.: 50.000,00).');
    if (!f.vencimento.value) return erro('Informe o vencimento.');
    await api.post(`/api/clientes/${ctx.id}/contratos/${c.id}/exito`, { valorObtido: v, vencimento: f.vencimento.value });
    fechar();
    await aoSalvar();
  });
}