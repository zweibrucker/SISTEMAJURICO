// Formulario (modal) de cadastro e edicao de processo ou servico (analise, revisao, administrativo, consultoria).
import { api } from '../api.js';
import { esc, fmtNumero, parseMoeda, TIPOS_SERVICO, STATUS_JUDICIAL, STATUS_SERVICO, rotuloStatus } from '../util.js';
import { abrirModal, aoEnviar } from '../modal.js';
import { usuarioAtual } from '../app.js';

const AREAS = ['Cível', 'Trabalhista', 'Família', 'Previdenciário', 'Tributário', 'Criminal', 'Consumidor',
  'Empresarial', 'Administrativo', 'Imobiliário', 'Sucessões'];
const POSICOES = ['Autor', 'Réu', 'Reclamante', 'Reclamado', 'Requerente', 'Requerido', 'Exequente', 'Executado',
  'Impetrante', 'Embargante', 'Embargado', 'Apelante', 'Apelado', 'Terceiro interessado'];
const opcional = '<span class="opcional">(opcional)</span>';

/** Textos que mudam conforme o tipo escolhido. */
const TEXTOS = {
  JUDICIAL: { titulo: 'Título', tituloPh: 'Ex.: Ação de cobrança', parte: 'Parte contrária', prazo: 'O que vence', prazoPh: 'Ex.: Contestação' },
  ANALISE: { titulo: 'Título', tituloPh: 'Ex.: Análise do contrato social', parte: 'Parte envolvida', prazo: 'O que entregar', prazoPh: 'Ex.: Parecer escrito' },
  REVISAO: { titulo: 'Título', tituloPh: 'Ex.: Revisão do contrato de locação', parte: 'Parte envolvida', prazo: 'O que entregar', prazoPh: 'Ex.: Contrato revisado' },
  ADMINISTRATIVO: { titulo: 'Título', tituloPh: 'Ex.: Aposentadoria por idade no INSS', parte: 'Parte contrária', prazo: 'O que vence', prazoPh: 'Ex.: Cumprir exigência' },
  CONSULTORIA: { titulo: 'Título', tituloPh: 'Ex.: Notificação extrajudicial', parte: 'Parte contrária', prazo: 'O que entregar', prazoPh: 'Ex.: Enviar notificação' },
};

/**
 * @param cliente   { id, nome } do cliente
 * @param processo  ProcessoDto para editar (ou null para criar)
 * @param colaboradores lista de /api/colaboradores
 */
export function formularioProcesso({ cliente, processo = null, colaboradores, aoSalvar }) {
  const p = processo ?? { tipo: 'JUDICIAL', status: 'ATIVO', responsavelId: usuarioAtual.id };
  const v = (k) => esc(p[k] ?? '');

  const { el, fechar, erro } = abrirModal(`
    <h2>${processo ? `Editar · ${esc(TIPOS_SERVICO[p.tipo] ?? 'Processo')}` : 'Novo processo ou serviço'}</h2>
    <p class="subtitulo">Cliente: <strong>${esc(cliente.nome)}</strong></p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <div class="funcoes funcoes-tipo" role="radiogroup" aria-label="Tipo">
        ${Object.entries(TIPOS_SERVICO).map(([k, t]) => `<label class="funcao"><input type="radio" name="tipo" value="${k}" ${p.tipo === k ? 'checked' : ''}>${t}</label>`).join('')}
      </div>
      <label data-so="JUDICIAL">Número do processo <input type="text" name="numero" maxlength="40" value="${p.tipo === 'JUDICIAL' ? v('numero') : ''}" placeholder="0000000-00.0000.0.00.0000"></label>
      <label><span><span data-rotulo-titulo>Título</span> <span class="opcional" data-so="JUDICIAL">(opcional)</span></span>
        <input type="text" name="titulo" maxlength="200" value="${v('titulo')}"></label>
      <div class="linha-2" data-so="ADMINISTRATIVO">
        <label><span>Número do protocolo ${opcional}</span><input type="text" name="protocolo" maxlength="40" value="${p.tipo === 'ADMINISTRATIVO' ? v('numero') : ''}"></label>
        <label><span>Órgão ${opcional}</span><input type="text" name="orgao" maxlength="200" value="${p.tipo === 'ADMINISTRATIVO' ? v('vara') : ''}" placeholder="Ex.: INSS, Procon, Prefeitura"></label>
      </div>
      <div class="linha-2">
        <label><span>Área ${opcional}</span><input type="text" name="area" maxlength="80" list="lista-areas" value="${v('area')}"></label>
        <label data-so="JUDICIAL"><span>Posição do cliente ${opcional}</span><input type="text" name="posicao" maxlength="40" list="lista-posicoes" value="${v('posicao')}"></label>
        <span data-so="ANALISE REVISAO ADMINISTRATIVO CONSULTORIA"></span>
      </div>
      <datalist id="lista-areas">${AREAS.map((a) => `<option value="${a}">`).join('')}</datalist>
      <datalist id="lista-posicoes">${POSICOES.map((a) => `<option value="${a}">`).join('')}</datalist>
      <label><span><span data-rotulo-parte>Parte contrária</span> ${opcional}</span><input type="text" name="parteContraria" maxlength="200" value="${v('parteContraria')}"></label>
      <label data-so="JUDICIAL"><span>Vara / tribunal ${opcional}</span><input type="text" name="vara" maxlength="200" value="${p.tipo === 'JUDICIAL' ? v('vara') : ''}" placeholder="Ex.: 2ª Vara do Trabalho de São Paulo"></label>
      <div class="linha-2">
        <label>Responsável
          <select name="responsavelId"><option value="">—</option>
            ${colaboradores.map((c) => `<option value="${c.id}" ${c.id === p.responsavelId ? 'selected' : ''}>${esc(c.nome)}</option>`).join('')}
          </select>
        </label>
        <label>Status <select name="status"></select></label>
      </div>
      <div class="linha-2" data-so="JUDICIAL">
        <label><span>Valor da causa ${opcional}</span><input type="text" name="valorCausa" inputmode="decimal" value="${esc(fmtNumero(p.valorCausa))}" placeholder="0,00"></label>
        <span></span>
      </div>
      <div class="linha-2">
        <label><span><span data-rotulo-data>Próximo prazo</span> ${opcional}</span><input type="date" name="proximoPrazo" value="${v('proximoPrazo')}"></label>
        <label><span><span data-rotulo-prazo>O que vence</span> ${opcional}</span><input type="text" name="descricaoPrazo" maxlength="200" value="${v('descricaoPrazo')}"></label>
      </div>
      <label><span>Descrição ${opcional}</span><textarea name="descricao" rows="3" maxlength="2000">${v('descricao')}</textarea></label>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario" data-salvar></button>
      </div>
    </form>`);

  const form = el.querySelector('form');
  const f = form.elements;
  const tipo = () => form.querySelector('input[name=tipo]:checked').value;
  let statusEscolhido = p.status;

  const atualizar = () => {
    const t = tipo();
    const tx = TEXTOS[t];
    form.querySelectorAll('[data-so]').forEach((e) => { e.hidden = !e.dataset.so.split(' ').includes(t); });
    form.querySelector('[data-rotulo-titulo]').textContent = tx.titulo;
    f.titulo.placeholder = tx.tituloPh;
    form.querySelector('[data-rotulo-parte]').textContent = tx.parte;
    form.querySelector('[data-rotulo-data]').textContent = t === 'JUDICIAL' || t === 'ADMINISTRATIVO' ? 'Próximo prazo' : 'Prazo de entrega';
    form.querySelector('[data-rotulo-prazo]').textContent = tx.prazo;
    f.descricaoPrazo.placeholder = tx.prazoPh;
    const lista = t === 'JUDICIAL' ? STATUS_JUDICIAL : STATUS_SERVICO;
    if (!lista.includes(statusEscolhido)) statusEscolhido = 'ATIVO';
    f.status.innerHTML = lista.map((s) => `<option value="${s}" ${s === statusEscolhido ? 'selected' : ''}>${rotuloStatus(s, t)}</option>`).join('');
    form.querySelector('[data-salvar]').textContent = processo ? 'Salvar alterações' : (t === 'JUDICIAL' ? 'Cadastrar processo' : 'Cadastrar serviço');
  };
  form.querySelectorAll('input[name=tipo]').forEach((r) => r.addEventListener('change', () => { atualizar(); primeiroCampo().focus(); }));
  f.status.addEventListener('change', () => { statusEscolhido = f.status.value; });
  const primeiroCampo = () => (tipo() === 'JUDICIAL' ? f.numero : f.titulo);
  atualizar();
  primeiroCampo().focus();

  aoEnviar(form, erro, async () => {
    const t = tipo();
    const judicial = t === 'JUDICIAL';
    if (judicial && !f.numero.value.trim()) return erro('Informe o número do processo.');
    if (!judicial && !f.titulo.value.trim()) return erro('Informe o título do serviço.');
    const valor = judicial ? parseMoeda(f.valorCausa.value) : null;
    if (judicial && (Number.isNaN(valor) || valor < 0)) return erro('Valor da causa inválido. Use o formato 1.234,56.');

    const corpo = {
      tipo: t,
      numero: judicial ? f.numero.value : t === 'ADMINISTRATIVO' ? f.protocolo.value : null,
      titulo: f.titulo.value,
      clienteId: cliente.id,
      responsavelId: f.responsavelId.value ? Number(f.responsavelId.value) : null,
      area: f.area.value,
      vara: judicial ? f.vara.value : t === 'ADMINISTRATIVO' ? f.orgao.value : null,
      parteContraria: f.parteContraria.value,
      posicao: judicial ? f.posicao.value : null,
      valorCausa: valor,
      descricao: f.descricao.value,
      status: f.status.value,
      proximoPrazo: f.proximoPrazo.value || null,
      descricaoPrazo: f.descricaoPrazo.value,
    };
    const salvo = processo ? await api.put(`/api/processos/${processo.id}`, corpo) : await api.post('/api/processos', corpo);
    fechar();
    aoSalvar?.(salvo);
  });
}
