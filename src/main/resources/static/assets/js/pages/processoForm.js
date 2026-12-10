// Formulario (modal) de cadastro e edicao de processo.
import { api } from '../api.js';
import { esc, nome, fmtNumero, parseMoeda } from '../util.js';
import { abrirModal, aoEnviar } from '../modal.js';
import { usuarioAtual } from '../app.js';

const AREAS = ['Cível', 'Trabalhista', 'Família', 'Previdenciário', 'Tributário', 'Criminal', 'Consumidor',
  'Empresarial', 'Administrativo', 'Imobiliário', 'Sucessões'];
const POSICOES = ['Autor', 'Réu', 'Reclamante', 'Reclamado', 'Requerente', 'Requerido', 'Exequente', 'Executado',
  'Impetrante', 'Embargante', 'Embargado', 'Apelante', 'Apelado', 'Terceiro interessado'];
const STATUS = ['ATIVO', 'SUSPENSO', 'ARQUIVADO', 'ENCERRADO'];
const opcional = '<span class="opcional">(opcional)</span>';

/**
 * @param cliente   { id, nome } do cliente dono do processo
 * @param processo  ProcessoDto para editar (ou null para criar)
 * @param colaboradores lista de /api/colaboradores
 */
export function formularioProcesso({ cliente, processo = null, colaboradores, aoSalvar }) {
  const p = processo ?? { status: 'ATIVO', responsavelId: usuarioAtual.id };
  const v = (k) => esc(p[k] ?? '');

  const { el, fechar, erro } = abrirModal(`
    <h2>${processo ? 'Editar processo' : 'Novo processo'}</h2>
    <p class="subtitulo">Cliente: <strong>${esc(cliente.nome)}</strong></p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <label>Número do processo <input type="text" name="numero" maxlength="40" value="${v('numero')}" placeholder="0000000-00.0000.0.00.0000"></label>
      <div class="linha-2">
        <label><span>Área ${opcional}</span><input type="text" name="area" maxlength="80" list="lista-areas" value="${v('area')}"></label>
        <label><span>Posição do cliente ${opcional}</span><input type="text" name="posicao" maxlength="40" list="lista-posicoes" value="${v('posicao')}"></label>
      </div>
      <datalist id="lista-areas">${AREAS.map((a) => `<option value="${a}">`).join('')}</datalist>
      <datalist id="lista-posicoes">${POSICOES.map((a) => `<option value="${a}">`).join('')}</datalist>
      <label><span>Parte contrária ${opcional}</span><input type="text" name="parteContraria" maxlength="200" value="${v('parteContraria')}"></label>
      <label><span>Vara / tribunal ${opcional}</span><input type="text" name="vara" maxlength="200" value="${v('vara')}" placeholder="Ex.: 2ª Vara do Trabalho de São Paulo"></label>
      <div class="linha-2">
        <label>Responsável
          <select name="responsavelId"><option value="">—</option>
            ${colaboradores.map((c) => `<option value="${c.id}" ${c.id === p.responsavelId ? 'selected' : ''}>${esc(c.nome)}</option>`).join('')}
          </select>
        </label>
        <label>Status
          <select name="status">${STATUS.map((s) => `<option value="${s}" ${p.status === s ? 'selected' : ''}>${nome(s)}</option>`).join('')}</select>
        </label>
      </div>
      <div class="linha-2">
        <label><span>Valor da causa ${opcional}</span><input type="text" name="valorCausa" inputmode="decimal" value="${esc(fmtNumero(p.valorCausa))}" placeholder="0,00"></label>
        <span></span>
      </div>
      <div class="linha-2">
        <label><span>Próximo prazo ${opcional}</span><input type="date" name="proximoPrazo" value="${v('proximoPrazo')}"></label>
        <label><span>O que vence ${opcional}</span><input type="text" name="descricaoPrazo" maxlength="200" value="${v('descricaoPrazo')}" placeholder="Ex.: Contestação"></label>
      </div>
      <label><span>Descrição ${opcional}</span><textarea name="descricao" rows="3" maxlength="2000">${v('descricao')}</textarea></label>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">${processo ? 'Salvar alterações' : 'Cadastrar processo'}</button>
      </div>
    </form>`);

  const form = el.querySelector('form');
  const f = form.elements;
  f.numero.focus();

  aoEnviar(form, erro, async () => {
    if (!f.numero.value.trim()) return erro('Informe o número do processo.');
    const valor = parseMoeda(f.valorCausa.value);
    if (Number.isNaN(valor) || valor < 0) return erro('Valor da causa inválido. Use o formato 1.234,56.');

    const corpo = {
      numero: f.numero.value,
      clienteId: cliente.id,
      responsavelId: f.responsavelId.value ? Number(f.responsavelId.value) : null,
      area: f.area.value, vara: f.vara.value, parteContraria: f.parteContraria.value, posicao: f.posicao.value,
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
