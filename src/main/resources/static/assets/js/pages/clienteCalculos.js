// Aba "Calculos": atualizacao de valores (correcao, juros, multa, honorarios). Simula ao digitar; salvar guarda no cliente.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, nome, fmtData, fmtMoeda, fmtNumero, parseMoeda, hojeISO } from '../util.js';
import { excluir } from '../modal.js';
import { opcoesProcessos } from './cliente.js';

export async function renderCalculos(painel, ctx) {
  const salvos = await api.get(`/api/clientes/${ctx.id}/calculos`);

  painel.innerHTML = `
    <div class="calc-grid">
      <section class="card">
        <div class="card-header"><h2>Atualização de valores</h2><button class="btn btn-peq" data-limpar>Limpar</button></div>
        <form class="form" novalidate id="form-calculo">
          <div class="linha-2">
            <label>Valor base (R$) <input type="text" name="valorBase" inputmode="decimal" placeholder="0,00"></label>
            <label>Data base <input type="date" name="dataBase"></label>
          </div>
          <div class="linha-2">
            <label>Data final <input type="date" name="dataFinal" value="${hojeISO()}"></label>
            <label><span>Correção acumulada (%) <span class="opcional">índice do período</span></span><input type="text" name="correcaoPercentual" inputmode="decimal" placeholder="Ex.: 4,83"></label>
          </div>
          <div class="linha-2">
            <label>Juros ao mês (%) <input type="text" name="jurosMensal" inputmode="decimal" placeholder="Ex.: 1,00"></label>
            <label>Juros
              <select name="tipoJuros"><option value="SIMPLES">Simples</option><option value="COMPOSTO">Compostos</option></select>
            </label>
          </div>
          <div class="linha-2">
            <label>Multa (%) <input type="text" name="multaPercentual" inputmode="decimal" placeholder="Ex.: 10"></label>
            <label>Honorários (%) <input type="text" name="honorariosPercentual" inputmode="decimal" placeholder="Ex.: 10"></label>
          </div>
          <p class="nota">Juros pro rata die (mês de 30 dias). Multa sobre valor corrigido + juros; honorários sobre o subtotal. Informe o índice de correção acumulado do período (IPCA-E, INPC, etc.).</p>
        </form>
      </section>

      <section class="card calc-resultado" id="calc-resultado"></section>
    </div>

    <section class="card espaco-topo">
      <div class="card-header"><h2>Cálculos salvos</h2></div>
      ${salvos.length ? `<div class="tabela-rolagem"><table>
        <thead><tr><th>Título</th><th>Período</th><th class="num">Valor base</th><th class="num">Total</th><th>Processo</th><th></th></tr></thead>
        <tbody>${salvos.map((c) => `
          <tr>
            <td><strong>${esc(c.titulo)}</strong><span class="sub">${fmtData(c.criadoEm.slice(0, 10))}${c.criadoPorNome ? ' · ' + esc(c.criadoPorNome) : ''}</span></td>
            <td class="nowrap">${fmtData(c.dataBase)} → ${fmtData(c.dataFinal)}</td>
            <td class="num">${fmtMoeda(c.valorBase)}</td>
            <td class="num"><strong>${fmtMoeda(c.total)}</strong></td>
            <td>${c.processoNumero ? `<a href="#/processos/${c.processoId}">${esc(c.processoNumero)}</a>` : '<span class="muted">—</span>'}</td>
            <td class="nowrap direita-celula">
              <button class="btn btn-peq" data-abrir="${c.id}">Abrir</button>
              <button class="btn btn-icone btn-perigo" data-excluir="${c.id}" title="Excluir" aria-label="Excluir">${ICONE.lixo}</button>
            </td>
          </tr>`).join('')}</tbody></table></div>`
        : '<p class="vazio">Nenhum cálculo salvo. Faça uma simulação acima e salve para guardar a memória de cálculo.</p>'}
    </section>`;

  const form = painel.querySelector('#form-calculo');
  const f = form.elements;
  const resultado = painel.querySelector('#calc-resultado');

  const ler = () => {
    const pct = (campo) => parseMoeda(f[campo].value);
    return {
      valorBase: parseMoeda(f.valorBase.value), dataBase: f.dataBase.value || null, dataFinal: f.dataFinal.value || null,
      correcaoPercentual: pct('correcaoPercentual'), jurosMensal: pct('jurosMensal'), tipoJuros: f.tipoJuros.value,
      multaPercentual: pct('multaPercentual'), honorariosPercentual: pct('honorariosPercentual'),
    };
  };

  const desenharResultado = (r, dados, erro) => {
    if (erro || !r) {
      resultado.innerHTML = `<div class="card-header"><h2>Resultado</h2></div>
        ${erro ? `<div class="erro">${esc(erro)}</div>` : '<p class="vazio">Preencha valor base, data base e data final para calcular.</p>'}`;
      return;
    }
    const linha = (rotulo, valor, detalhe = '') => `<div class="calc-linha"><span>${rotulo}${detalhe ? `<small>${detalhe}</small>` : ''}</span><span>${fmtMoeda(valor)}</span></div>`;
    const p = (v) => (v ? fmtNumero(v, 2).replace(/,00$/, '') + '%' : '0%');
    resultado.innerHTML = `
      <div class="card-header"><h2>Resultado</h2><span class="muted pequeno">${r.dias} dias · ${fmtNumero(r.meses)} meses</span></div>
      ${linha('Valor base', dados.valorBase)}
      ${linha('Valor corrigido', r.valorCorrigido, `correção de ${p(dados.correcaoPercentual)}`)}
      ${linha('Juros', r.valorJuros, `${p(dados.jurosMensal)} a.m. · ${nome(dados.tipoJuros).toLowerCase()}`)}
      ${linha('Multa', r.valorMulta, p(dados.multaPercentual))}
      ${linha('Subtotal', r.subtotal)}
      ${linha('Honorários', r.valorHonorarios, p(dados.honorariosPercentual))}
      <div class="calc-total"><span>Total atualizado</span><strong>${fmtMoeda(r.total)}</strong></div>
      <form class="form calc-salvar" novalidate>
        <label>Título para salvar <input type="text" name="titulo" maxlength="200" placeholder="Ex.: Verbas rescisórias atualizadas"></label>
        <label><span>Processo <span class="opcional">(opcional)</span></span><select name="processoId">${opcoesProcessos(null)}</select></label>
        <label><span>Observações <span class="opcional">(opcional)</span></span><textarea name="observacoes" rows="2" maxlength="2000"></textarea></label>
        <div id="calc-erro"></div>
        <button type="submit" class="btn btn-primario">Salvar no cliente</button>
      </form>`;

    const fs = resultado.querySelector('.calc-salvar');
    fs.addEventListener('submit', async (ev) => {
      ev.preventDefault();
      const e = fs.elements;
      if (!e.titulo.value.trim()) {
        resultado.querySelector('#calc-erro').innerHTML = '<div class="erro">Dê um título ao cálculo.</div>';
        return;
      }
      try {
        await api.post(`/api/clientes/${ctx.id}/calculos`, {
          ...dados, titulo: e.titulo.value, observacoes: e.observacoes.value,
          processoId: e.processoId.value ? Number(e.processoId.value) : null,
        });
        await renderCalculos(painel, ctx);
      } catch (err) {
        resultado.querySelector('#calc-erro').innerHTML = `<div class="erro">${esc(err.message)}</div>`;
      }
    });
  };

  // Simula ao digitar (com pequena espera)
  let espera;
  let pedido = 0;
  const simular = () => {
    clearTimeout(espera);
    espera = setTimeout(async () => {
      const dados = ler();
      if (dados.valorBase == null || !dados.dataBase || !dados.dataFinal) return desenharResultado(null, dados);
      const invalido = Object.entries(dados).find(([, v]) => Number.isNaN(v));
      if (invalido) return desenharResultado(null, dados, 'Há um valor inválido. Use números como 1.234,56 ou 1,5.');
      const meu = ++pedido;
      try {
        const r = await api.post('/api/calculos/simular', dados);
        if (meu === pedido) desenharResultado(r, dados);
      } catch (e) {
        if (meu === pedido) desenharResultado(null, dados, e.message);
      }
    }, 350);
  };
  form.addEventListener('input', simular);
  form.addEventListener('change', simular);
  painel.querySelector('[data-limpar]').addEventListener('click', () => {
    form.reset();
    f.dataFinal.value = hojeISO();
    simular();
  });
  desenharResultado(null, ler());

  // Abrir um calculo salvo: carrega os parametros no formulario
  painel.querySelectorAll('[data-abrir]').forEach((b) => b.addEventListener('click', () => {
    const c = salvos.find((x) => x.id === Number(b.dataset.abrir));
    f.valorBase.value = fmtNumero(c.valorBase);
    f.dataBase.value = c.dataBase;
    f.dataFinal.value = c.dataFinal;
    f.correcaoPercentual.value = c.correcaoPercentual != null ? fmtNumero(c.correcaoPercentual, 2) : '';
    f.jurosMensal.value = c.jurosMensal != null ? fmtNumero(c.jurosMensal, 2) : '';
    f.tipoJuros.value = c.tipoJuros ?? 'SIMPLES';
    f.multaPercentual.value = c.multaPercentual != null ? fmtNumero(c.multaPercentual, 2) : '';
    f.honorariosPercentual.value = c.honorariosPercentual != null ? fmtNumero(c.honorariosPercentual, 2) : '';
    simular();
    painel.scrollIntoView({ behavior: 'smooth' });
  }));
  painel.querySelectorAll('[data-excluir]').forEach((b) => b.addEventListener('click', () => {
    const c = salvos.find((x) => x.id === Number(b.dataset.excluir));
    excluir({ titulo: 'Excluir cálculo', texto: `Excluir <strong>${esc(c.titulo)}</strong>?`,
      url: `/api/clientes/${ctx.id}/calculos/${c.id}`, depois: () => renderCalculos(painel, ctx) });
  }));
}
