// Formulario (modal) de cadastro e edicao de cliente: pessoa fisica ou juridica.
import { api } from '../api.js';
import { esc, UFS, mascaraDoc, mascaraTelefone, mascaraCep } from '../util.js';
import { abrirModal, aoEnviar } from '../modal.js';

const ESTADOS_CIVIS = ['Solteiro(a)', 'Casado(a)', 'União estável', 'Divorciado(a)', 'Separado(a)', 'Viúvo(a)'];
const TIPOS_CONTA = ['Corrente', 'Poupança', 'Pagamento', 'Salário'];

const opcional = '<span class="opcional">(opcional)</span>';

/**
 * Abre o formulario. Sem `cliente` cria um novo; com `cliente` (dados de GET /api/clientes/{id}) edita.
 * `aoSalvar(clienteSalvo)` e chamado depois de gravar.
 */
export function formularioCliente({ cliente = null, aoSalvar }) {
  const c = cliente ?? { tipo: 'PF', nacionalidade: 'Brasileira' };
  const v = (campo) => esc(c[campo] ?? '');

  const { el, fechar, erro } = abrirModal(`
    <h2>${cliente ? 'Editar cadastro' : 'Novo cliente'}</h2>
    <p class="subtitulo">${cliente ? 'Atualize os dados do cliente.' : 'Somente o nome é obrigatório. Os demais dados podem ser completados depois.'}</p>
    <div id="modal-erro"></div>
    <form class="form form-cliente" novalidate>
      <div class="funcoes">
        <label class="funcao"><input type="radio" name="tipo" value="PF" ${c.tipo === 'PF' ? 'checked' : ''}>Pessoa física</label>
        <label class="funcao"><input type="radio" name="tipo" value="PJ" ${c.tipo === 'PJ' ? 'checked' : ''}>Pessoa jurídica</label>
      </div>

      <h3 class="secao-titulo">Identificação</h3>
      <label><span data-rotulo-nome>Nome completo</span><input type="text" name="nome" maxlength="200" value="${v('nome')}"></label>
      <div class="linha-2">
        <label><span><span data-rotulo-doc>CPF</span> ${opcional}</span><input type="text" name="documento" inputmode="numeric" value="${esc(mascaraDoc(c.documento, c.tipo))}"></label>
        <label data-pf><span>Data de nascimento ${opcional}</span><input type="date" name="dataNascimento" value="${v('dataNascimento')}"></label>
        <label data-pj><span>Inscrição estadual ${opcional}</span><input type="text" name="inscricaoEstadual" maxlength="30" value="${v('inscricaoEstadual')}"></label>
      </div>
      <div class="linha-2" data-pf>
        <label><span>RG ${opcional}</span><input type="text" name="rg" maxlength="30" value="${v('rg')}"></label>
        <label><span>Órgão emissor ${opcional}</span><input type="text" name="rgOrgao" maxlength="30" value="${v('rgOrgao')}" placeholder="Ex.: SSP/SP"></label>
      </div>
      <div class="linha-2" data-pf>
        <label><span>Estado civil ${opcional}</span>
          <select name="estadoCivil"><option value="">—</option>
            ${ESTADOS_CIVIS.map((e) => `<option ${c.estadoCivil === e ? 'selected' : ''}>${e}</option>`).join('')}
          </select>
        </label>
        <label><span>Nacionalidade ${opcional}</span><input type="text" name="nacionalidade" maxlength="60" value="${v('nacionalidade')}"></label>
      </div>
      <div class="linha-2" data-pf>
        <label><span>Profissão ${opcional}</span><input type="text" name="profissao" maxlength="100" value="${v('profissao')}"></label>
        <label><span>Nome da mãe ${opcional}</span><input type="text" name="nomeMae" maxlength="200" value="${v('nomeMae')}"></label>
      </div>
      <div class="linha-2" data-pj>
        <label><span>Nome fantasia ${opcional}</span><input type="text" name="nomeFantasia" maxlength="200" value="${v('nomeFantasia')}"></label>
        <label><span>Representante legal ${opcional}</span><input type="text" name="representanteLegal" maxlength="200" value="${v('representanteLegal')}"></label>
      </div>

      <h3 class="secao-titulo">Contato</h3>
      <label><span>E-mail ${opcional}</span><input type="email" name="email" maxlength="200" value="${v('email')}"></label>
      <div class="linha-2">
        <label><span>Celular / WhatsApp ${opcional}</span><input type="tel" name="celular" value="${esc(mascaraTelefone(c.celular))}" placeholder="(00) 00000-0000"></label>
        <label><span>Telefone ${opcional}</span><input type="tel" name="telefone" value="${esc(mascaraTelefone(c.telefone))}" placeholder="(00) 0000-0000"></label>
      </div>

      <h3 class="secao-titulo">Endereço</h3>
      <div class="linha-cep">
        <label><span>CEP ${opcional}</span><input type="text" name="cep" inputmode="numeric" value="${esc(mascaraCep(c.cep))}" placeholder="00000-000"></label>
        <label><span>Logradouro <span class="opcional" data-cep-status></span></span><input type="text" name="logradouro" maxlength="200" value="${v('logradouro')}" placeholder="Rua, avenida…"></label>
      </div>
      <div class="linha-3">
        <label><span>Número</span><input type="text" name="numero" maxlength="20" value="${v('numero')}"></label>
        <label><span>Complemento</span><input type="text" name="complemento" maxlength="100" value="${v('complemento')}"></label>
        <label><span>Bairro</span><input type="text" name="bairro" maxlength="100" value="${v('bairro')}"></label>
      </div>
      <div class="linha-uf">
        <label>UF
          <select name="uf"><option value="">—</option>${UFS.map((u) => `<option ${c.uf === u ? 'selected' : ''}>${u}</option>`).join('')}</select>
        </label>
        <label>Cidade <input type="text" name="cidade" maxlength="100" value="${v('cidade')}"></label>
      </div>

      <h3 class="secao-titulo">Dados bancários <span class="opcional">· para repasses</span></h3>
      <div class="linha-2">
        <label>Banco <input type="text" name="banco" maxlength="100" value="${v('banco')}" placeholder="Ex.: 341 - Itaú"></label>
        <label>Tipo de conta
          <select name="tipoConta"><option value="">—</option>
            ${TIPOS_CONTA.map((t) => `<option ${c.tipoConta === t ? 'selected' : ''}>${t}</option>`).join('')}
          </select>
        </label>
      </div>
      <div class="linha-2">
        <label>Agência <input type="text" name="agencia" maxlength="20" value="${v('agencia')}"></label>
        <label>Conta <input type="text" name="conta" maxlength="30" value="${v('conta')}"></label>
      </div>
      <label>Chave PIX <input type="text" name="pix" maxlength="200" value="${v('pix')}"></label>

      <h3 class="secao-titulo">Observações</h3>
      <textarea name="observacoes" rows="3" maxlength="4000" aria-label="Observações">${v('observacoes')}</textarea>

      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">${cliente ? 'Salvar alterações' : 'Cadastrar cliente'}</button>
      </div>
    </form>`);
  el.classList.add('modal-largo');

  const form = el.querySelector('form');
  const f = form.elements;
  const tipo = () => form.querySelector('input[name=tipo]:checked').value;

  // Alterna os campos de PF / PJ
  const aplicarTipo = () => {
    const pj = tipo() === 'PJ';
    form.querySelectorAll('[data-pf]').forEach((x) => { x.hidden = pj; });
    form.querySelectorAll('[data-pj]').forEach((x) => { x.hidden = !pj; });
    form.querySelector('[data-rotulo-nome]').textContent = pj ? 'Razão social' : 'Nome completo';
    form.querySelector('[data-rotulo-doc]').textContent = pj ? 'CNPJ' : 'CPF';
    f.documento.placeholder = pj ? '00.000.000/0000-00' : '000.000.000-00';
    f.documento.value = mascaraDoc(f.documento.value, tipo());
  };
  form.querySelectorAll('input[name=tipo]').forEach((r) => r.addEventListener('change', aplicarTipo));
  aplicarTipo();

  // Mascaras enquanto digita
  f.documento.addEventListener('input', () => { f.documento.value = mascaraDoc(f.documento.value, tipo()); });
  [f.telefone, f.celular].forEach((i) => i.addEventListener('input', () => { i.value = mascaraTelefone(i.value); }));
  f.cep.addEventListener('input', () => {
    f.cep.value = mascaraCep(f.cep.value);
    if (f.cep.value.length === 9) buscarCep(f.cep.value.replace(/\D/g, ''));
  });

  // Endereco pelo CEP (servico publico ViaCEP, consultado direto do navegador)
  const statusCep = form.querySelector('[data-cep-status]');
  async function buscarCep(cep) {
    statusCep.textContent = '· buscando CEP…';
    try {
      const r = await (await fetch(`https://viacep.com.br/ws/${cep}/json/`)).json();
      if (r.erro) { statusCep.textContent = '· CEP não encontrado'; return; }
      f.logradouro.value = r.logradouro || f.logradouro.value;
      f.bairro.value = r.bairro || f.bairro.value;
      f.cidade.value = r.localidade || f.cidade.value;
      f.uf.value = r.uf || f.uf.value;
      if (!f.complemento.value && r.complemento) f.complemento.value = r.complemento;
      statusCep.textContent = '';
      f.numero.focus();
    } catch {
      statusCep.textContent = '· não foi possível consultar o CEP; preencha manualmente';
    }
  }

  f.nome.focus();

  aoEnviar(form, erro, async () => {
    if (!f.nome.value.trim()) return erro(tipo() === 'PJ' ? 'Informe a razão social.' : 'Informe o nome do cliente.');

    const corpo = { tipo: tipo() };
    ['nome', 'documento', 'rg', 'rgOrgao', 'dataNascimento', 'nacionalidade', 'estadoCivil', 'profissao', 'nomeMae',
      'nomeFantasia', 'inscricaoEstadual', 'representanteLegal', 'email', 'telefone', 'celular',
      'cep', 'logradouro', 'numero', 'complemento', 'bairro', 'cidade', 'uf',
      'banco', 'agencia', 'conta', 'tipoConta', 'pix', 'observacoes']
      .forEach((k) => { corpo[k] = f[k].value.trim() || null; });

    const salvo = cliente ? await api.put(`/api/clientes/${cliente.id}`, corpo) : await api.post('/api/clientes', corpo);
    fechar();
    aoSalvar?.(salvo);
  });
}
