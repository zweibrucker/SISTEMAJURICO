// Relatorios: financeiro, tarefas por pessoa e processos, num periodo.
// Exporta para Excel (.xlsx gerado pelo servidor) e PDF (impressao do navegador -> "Salvar como PDF").
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, fmtData, fmtMoeda, isoData } from '../util.js';

const TIPOS = { financeiro: 'Financeiro', tarefas: 'Tarefas', processos: 'Processos e serviços' };

/** Periodos prontos: [rotulo, () => [de, ate]] */
const PERIODOS = {
  mes: ['Este mês', (h) => [new Date(h.getFullYear(), h.getMonth(), 1), new Date(h.getFullYear(), h.getMonth() + 1, 0)]],
  anterior: ['Mês passado', (h) => [new Date(h.getFullYear(), h.getMonth() - 1, 1), new Date(h.getFullYear(), h.getMonth(), 0)]],
  trimestre: ['Últimos 3 meses', (h) => [new Date(h.getFullYear(), h.getMonth() - 2, 1), new Date(h.getFullYear(), h.getMonth() + 1, 0)]],
  ano: ['Este ano', (h) => [new Date(h.getFullYear(), 0, 1), new Date(h.getFullYear(), 11, 31)]],
  anoPassado: ['Ano passado', (h) => [new Date(h.getFullYear() - 1, 0, 1), new Date(h.getFullYear() - 1, 11, 31)]],
};

const estado = { tipo: 'financeiro', periodo: 'mes', de: '', ate: '' };

function aplicarPeriodo(chave) {
  const [de, ate] = PERIODOS[chave][1](new Date());
  Object.assign(estado, { periodo: chave, de: isoData(de), ate: isoData(ate) });
}

export async function renderRelatorios(el) {
  if (!estado.de) aplicarPeriodo('mes');
  el.innerHTML = `
    <div class="pagina-barra rel-barra">
      <div class="segmentos" role="tablist">
        ${Object.entries(TIPOS).map(([k, r]) => `<button type="button" class="segmento ${k === estado.tipo ? 'ativo' : ''}" data-tipo="${k}">${r}</button>`).join('')}
      </div>
      <div class="acoes-barra">
        <select id="rel-periodo" class="select-limpo" aria-label="Período">
          ${Object.entries(PERIODOS).map(([k, [r]]) => `<option value="${k}">${r}</option>`).join('')}
          <option value="livre">Escolher datas…</option>
        </select>
        <input type="date" id="rel-de" class="select-limpo" value="${estado.de}" aria-label="De">
        <input type="date" id="rel-ate" class="select-limpo" value="${estado.ate}" aria-label="Até">
        <a class="btn" id="rel-excel" download>${ICONE.baixar}Excel</a>
        <button class="btn btn-primario" id="rel-pdf">${ICONE.doc}PDF / Imprimir</button>
      </div>
    </div>
    <div id="rel-conteudo"><p class="muted">Carregando…</p></div>`;

  const sel = el.querySelector('#rel-periodo'), de = el.querySelector('#rel-de'), ate = el.querySelector('#rel-ate');
  sel.value = estado.periodo;
  const carregar = () => desenhar(el);
  el.querySelectorAll('[data-tipo]').forEach((b) => b.addEventListener('click', () => {
    estado.tipo = b.dataset.tipo;
    el.querySelectorAll('[data-tipo]').forEach((x) => x.classList.toggle('ativo', x === b));
    carregar();
  }));
  sel.addEventListener('change', () => {
    if (sel.value === 'livre') { estado.periodo = 'livre'; de.focus(); return; }
    aplicarPeriodo(sel.value);
    de.value = estado.de; ate.value = estado.ate;
    carregar();
  });
  [de, ate].forEach((campo) => campo.addEventListener('change', () => {
    if (!de.value || !ate.value) return;
    Object.assign(estado, { periodo: 'livre', de: de.value, ate: ate.value });
    sel.value = 'livre';
    carregar();
  }));
  el.querySelector('#rel-pdf').addEventListener('click', () => window.print());
  await carregar();
}

async function desenhar(el) {
  const params = `de=${estado.de}&ate=${estado.ate}`;
  el.querySelector('#rel-excel').href = `/api/relatorios/${estado.tipo}/excel?${params}`;
  const area = el.querySelector('#rel-conteudo');
  let r;
  try {
    r = await api.get(`/api/relatorios/${estado.tipo}?${params}`);
  } catch (e) {
    area.innerHTML = `<div class="erro">${esc(e.message)}</div>`;
    return;
  }
  area.innerHTML = `
    <header class="rel-impressao">
      <img src="assets/img/logo.png" alt="">
      <div><h1>${esc(r.titulo)}</h1><p>${esc(r.periodo)} · emitido em ${new Date().toLocaleString('pt-BR')}</p></div>
    </header>
    <p class="rel-periodo muted">${esc(r.periodo)}</p>
    <section class="card kpis rel-kpis" style="grid-template-columns:repeat(${r.indicadores.length}, 1fr)">
      ${r.indicadores.map((i) => `<div class="kpi ${i.destaque}">
        <div class="rotulo">${esc(i.rotulo)}</div><div class="valor">${valor(i.valor, i.tipo)}</div></div>`).join('')}
    </section>
    ${r.tabelas.map(tabela).join('')}`;
}

function valor(v, tipo) {
  if (v == null || v === '') return '<span class="muted">—</span>';
  switch (tipo) {
    case 'MOEDA': return fmtMoeda(v);
    case 'DATA': return fmtData(v);
    case 'PERCENTUAL': return `${v}%`;
    case 'NUMERO': return Number(v).toLocaleString('pt-BR');
    default: return esc(v);
  }
}

function tabela(t) {
  const num = (c) => (c.tipo === 'MOEDA' || c.tipo === 'NUMERO' ? 'num' : '');
  return `<section class="card espaco-topo rel-tabela">
    <div class="card-header"><h2>${esc(t.titulo)}</h2><span class="muted pequeno">${t.linhas.length} ${t.linhas.length === 1 ? 'linha' : 'linhas'}</span></div>
    ${t.linhas.length ? `<div class="tabela-rolagem"><table>
      <thead><tr>${t.colunas.map((c) => `<th class="${num(c)}">${esc(c.nome)}</th>`).join('')}</tr></thead>
      <tbody>${t.linhas.map((linha, n) => `<tr>${linha.map((v, i) => {
        const texto = valor(v, t.colunas[i].tipo);
        const link = i === 0 && t.links?.[n] ? `<a href="${t.links[n]}">${texto}</a>` : texto;
        return `<td class="${num(t.colunas[i])} ${t.colunas[i].tipo === 'DATA' ? 'nowrap' : ''}">${link}</td>`;
      }).join('')}</tr>`).join('')}</tbody>
      ${t.total ? `<tfoot><tr>${t.total.map((v, i) => `<td class="${num(t.colunas[i])}">${valor(v, t.colunas[i].tipo)}</td>`).join('')}</tr></tfoot>` : ''}
    </table></div>` : '<p class="vazio">Nada no período.</p>'}
  </section>`;
}
