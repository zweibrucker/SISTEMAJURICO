// Biblioteca: documentos do escritorio (papel timbrado, contratos, peticoes, declaracoes...).
// Arquivos Word (.docx) com campos {{cliente_nome}}... sao preenchidos com os dados do cliente/processo.
import { api } from '../api.js';
import { esc, fmtData, fmtTamanho, fmtMoeda } from '../util.js';
import { abrirModal, aoEnviar, aviso, excluir, confirmar } from '../modal.js';
import { campoCliente } from '../buscaCliente.js';
import { ICONE } from '../icones.js';
import { editarDocumento, abrirParaPdf } from '../editorDocx.js';

export const CATEGORIAS = {
  PAPEL_TIMBRADO: 'Papel timbrado', CONTRATO: 'Contratos', PETICAO: 'Petições', PROCURACAO: 'Procurações',
  DECLARACAO: 'Declarações', RECIBO: 'Recibos', NOTIFICACAO: 'Notificações', OUTRO: 'Outros',
};
const ACEITOS = '.docx,.doc,.odt,.pdf,.rtf,.txt,.png,.jpg,.jpeg';

const estado = { categoria: '', busca: '', documentos: [] };
let raiz;

export async function renderBiblioteca(el) {
  raiz = el;
  el.innerHTML = `
    <div class="pagina-barra">
      <label class="busca-pagina">${ICONE.busca}
        <input type="search" id="busca-biblioteca" placeholder="Buscar documento" value="${esc(estado.busca)}">
      </label>
      <div class="acoes-barra">
        <button class="btn" id="btn-campos">${ICONE.chaves}Campos automáticos</button>
        <button class="btn btn-primario" id="btn-enviar">${ICONE.mais}Enviar documento</button>
      </div>
    </div>
    <div class="chips bib-categorias">
      <button type="button" class="chip" data-cat="">Todos</button>
      ${Object.entries(CATEGORIAS).map(([k, r]) => `<button type="button" class="chip" data-cat="${k}">${r}</button>`).join('')}
    </div>
    <section class="card"><div class="card-header"><h2>Documentos do escritório</h2><span class="muted pequeno" id="bib-conta"></span></div>
      <div id="bib-documentos"></div></section>`;

  let espera;
  el.querySelector('#busca-biblioteca').addEventListener('input', (ev) => {
    clearTimeout(espera);
    espera = setTimeout(() => { estado.busca = ev.target.value.trim(); desenhar(); }, 150);
  });
  el.querySelectorAll('[data-cat]').forEach((b) => b.addEventListener('click', () => { estado.categoria = b.dataset.cat; desenhar(); }));
  el.querySelector('#btn-enviar').addEventListener('click', () => formularioDocumento());
  el.querySelector('#btn-campos').addEventListener('click', ajudaCampos);
  await carregar();
}

async function carregar() {
  estado.documentos = await api.get('/api/biblioteca');
  desenhar();
}

const norm = (s) => String(s ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

function desenhar() {
  raiz.querySelectorAll('[data-cat]').forEach((b) => b.classList.toggle('ativo', b.dataset.cat === estado.categoria));
  const docs = estado.documentos.filter((d) => (!estado.categoria || d.categoria === estado.categoria)
    && (!estado.busca || [d.nome, d.descricao, d.nomeOriginal, CATEGORIAS[d.categoria]].some((v) => norm(v).includes(norm(estado.busca)))));
  raiz.querySelector('#bib-conta').textContent = `${docs.length} documento${docs.length === 1 ? '' : 's'}`;
  raiz.querySelector('#bib-documentos').innerHTML = docs.length ? `<ul class="bib-lista">${docs.map(itemDocumento).join('')}</ul>`
    : `<p class="vazio">${estado.documentos.length ? 'Nenhum documento com esse filtro.'
      : 'A biblioteca está vazia. Envie os modelos do escritório: papel timbrado, contratos, petições, declarações…'}</p>`;

  const doc = (id) => estado.documentos.find((d) => d.id === Number(id));
  raiz.querySelectorAll('[data-gerar]').forEach((b) => b.addEventListener('click', () =>
    gerarDocumento({ documento: doc(b.dataset.gerar) }).catch((e) => aviso('Atenção', e.message))));
  raiz.querySelectorAll('[data-menu]').forEach((b) => b.addEventListener('click', () => menuDocumento(doc(b.dataset.menu))));
  raiz.querySelectorAll('[data-editar-doc]').forEach((b) => b.addEventListener('click', () => editarDocumento(doc(b.dataset.editarDoc), carregar)));
}

function itemDocumento(d) {
  const ext = (d.nomeOriginal.split('.').pop() || '').toUpperCase().slice(0, 4);
  return `<li class="bib-doc">
    <span class="bib-ext ext-${esc(ext)}">${esc(ext)}</span>
    <div class="bib-doc-corpo">
      <div class="bib-doc-nome">${esc(d.nome)}</div>
      <div class="sub">${CATEGORIAS[d.categoria]} · ${esc(d.nomeOriginal)} · ${fmtTamanho(d.tamanho)} · versão ${d.versao} de ${fmtData(d.atualizadoEm.slice(0, 10))}${d.enviadoPorNome ? ' por ' + esc(d.enviadoPorNome) : ''}</div>
      ${d.descricao ? `<div class="sub">${esc(d.descricao)}</div>` : ''}
    </div>
    <div class="bib-doc-acoes">
      ${d.docx ? `<button class="btn btn-peq" data-editar-doc="${d.id}" title="Abre o documento no editor, sem precisar baixar">${ICONE.editar}Editar</button>` : ''}
      ${d.docx ? `<button class="btn btn-primario btn-peq" data-gerar="${d.id}" title="Preenche os campos {{...}} com os dados do cliente">${ICONE.baixar}Gerar</button>` : ''}
      ${d.visualizavel ? `<a class="btn btn-peq" href="/api/biblioteca/${d.id}/arquivo" target="_blank" rel="noopener">Abrir</a>`
        : `<a class="btn btn-peq" href="/api/biblioteca/${d.id}/arquivo?baixar=true">Baixar</a>`}
      <button class="btn btn-icone" data-menu="${d.id}" title="Mais opções" aria-label="Mais opções">${ICONE.opcoes}</button>
    </div>
  </li>`;
}

// ---------- Menu de um documento ----------
function menuDocumento(d) {
  const { el, fechar, erro } = abrirModal(`
    <h2>${esc(d.nome)}</h2>
    <p class="subtitulo">${CATEGORIAS[d.categoria]} · ${esc(d.nomeOriginal)}</p>
    <div class="menu-lista">
      <button class="btn" data-acao="editar">Editar nome, categoria e descrição</button>
      <label class="btn">Enviar nova versão do arquivo<input type="file" accept="${ACEITOS}" hidden data-versao></label>
      ${d.docx ? '<button class="btn" data-acao="campos">Ver campos deste documento</button>' : ''}
      ${d.versaoAnteriorEm ? `<button class="btn" data-acao="anterior">Voltar para a versão anterior (de ${fmtData(d.versaoAnteriorEm.slice(0, 10))})</button>` : ''}
      ${d.podeExcluir ? '<button class="btn btn-perigo" data-acao="excluir">Excluir</button>' : ''}
    </div>
    <div class="modal-rodape"><button class="btn" data-fechar>Fechar</button></div>`);

  el.querySelector('[data-acao=editar]').addEventListener('click', () => { fechar(); formularioDocumento(d); });
  el.querySelector('[data-versao]').addEventListener('change', async (ev) => {
    try { await api.enviarArquivo(`/api/biblioteca/${d.id}/arquivo`, ev.target.files[0]); fechar(); await carregar(); } catch (e) { erro(e.message); }
  });
  el.querySelector('[data-acao=campos]')?.addEventListener('click', async () => {
    try {
      const c = await api.get(`/api/biblioteca/${d.id}/campos`);
      el.querySelector('.menu-lista').innerHTML = `
        <p class="nota"><strong>Preenchidos pelo sistema:</strong><br>${listaCampos(c.automaticos)}</p>
        <p class="nota"><strong>Perguntados ao gerar:</strong><br>${listaCampos(c.extras)}</p>`;
    } catch (e) { erro(e.message); }
  });
  el.querySelector('[data-acao=anterior]')?.addEventListener('click', async () => {
    fechar();
    if (!await confirmar({ titulo: 'Voltar para a versão anterior?', texto: `O arquivo de <strong>${esc(d.nome)}</strong> volta a ser o de ${fmtData(d.versaoAnteriorEm.slice(0, 10))}. A versão atual fica guardada como anterior, então dá para desfazer.`, botao: 'Voltar versão' })) return;
    try { await api.post(`/api/biblioteca/${d.id}/versao-anterior`); await carregar(); } catch (e) { aviso('Não foi possível voltar a versão', e.message); }
  });
  el.querySelector('[data-acao=excluir]')?.addEventListener('click', () => {
    fechar();
    excluir({ titulo: 'Excluir documento', texto: `Excluir <strong>${esc(d.nome)}</strong> da biblioteca?`,
      url: `/api/biblioteca/${d.id}`, depois: carregar });
  });
}

const listaCampos = (chaves) => (chaves.length ? chaves.map((k) => `<code>{{${esc(k)}}}</code>`).join(' ') : '<span class="muted">nenhum</span>');

// ---------- Enviar (sem d) ou editar (com d) ----------
function formularioDocumento(d = null) {
  const opcoes = Object.entries(CATEGORIAS)
    .map(([k, r]) => `<option value="${k}" ${k === (d?.categoria ?? (estado.categoria || 'OUTRO')) ? 'selected' : ''}>${r}</option>`).join('');
  const { el, fechar, erro } = abrirModal(`
    <h2>${d ? 'Editar documento' : 'Enviar documento'}</h2>
    ${d ? '' : '<p class="subtitulo">Modelos do escritório: papel timbrado, contratos, petições, declarações…</p>'}
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      ${d ? '' : `<label>Arquivo <input type="file" name="arquivo" accept="${ACEITOS}"></label>`}
      <label>Nome <input type="text" name="nome" maxlength="200" value="${esc(d?.nome ?? '')}" ${d ? '' : 'placeholder="Se ficar vazio, usa o nome do arquivo"'}></label>
      <label>Categoria <select name="categoria">${opcoes}</select></label>
      <label><span>Descrição <span class="opcional">(opcional)</span></span><textarea name="descricao" rows="2" maxlength="1000">${esc(d?.descricao ?? '')}</textarea></label>
      ${d ? '' : `<p class="nota">Dica: em arquivos do Word (<strong>.docx</strong>), escreva campos como <code>{{cliente_nome}}</code> ou <code>{{cliente_qualificacao}}</code>.
        Ao clicar em <strong>Gerar</strong>, o sistema troca pelos dados do cliente. Campos que ele não conhece (ex.: <code>{{valor_honorarios}}</code>) são perguntados na hora.</p>`}
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">${d ? 'Salvar' : 'Enviar'}</button>
      </div>
    </form>`);
  const form = el.querySelector('form');
  const f = form.elements;
  f.arquivo?.addEventListener('change', () => { if (/timbrad/i.test(f.arquivo.files[0]?.name ?? '')) f.categoria.value = 'PAPEL_TIMBRADO'; });
  aoEnviar(form, erro, async () => {
    const campos = { nome: f.nome.value, categoria: f.categoria.value, descricao: f.descricao.value };
    if (d) await api.put(`/api/biblioteca/${d.id}`, campos);
    else await api.enviarArquivo('/api/biblioteca', f.arquivo.files[0], campos);
    fechar();
    await carregar();
  });
}

// ---------- Ajuda: campos automaticos ----------
async function ajudaCampos() {
  const campos = await api.get('/api/biblioteca/campos');
  const grupos = [...new Set(campos.map((c) => c.grupo))];
  const { el } = abrirModal(`
    <h2>Campos automáticos</h2>
    <p class="subtitulo">Escreva no seu documento do Word exatamente como abaixo (com as chaves duplas). Clique para copiar.</p>
    ${grupos.map((g) => `<h3 class="secao-titulo">${esc(g)}</h3>
      <ul class="campos-lista">${campos.filter((c) => c.grupo === g).map((c) => `
        <li><button type="button" class="campo-copiar">{{${esc(c.chave)}}}</button><span>${esc(c.descricao)}</span></li>`).join('')}</ul>`).join('')}
    <p class="nota">Qualquer outro nome entre chaves (ex.: <code>{{valor_honorarios}}</code>, <code>{{objeto}}</code>) vira uma pergunta na hora de gerar. Campos sem informação saem como "________" para completar à mão.</p>
    <div class="modal-rodape"><button class="btn btn-primario" data-fechar>Fechar</button></div>`);
  el.classList.add('modal-largo');
  el.querySelectorAll('.campo-copiar').forEach((b) => b.addEventListener('click', async () => {
    const texto = b.textContent;
    try { await navigator.clipboard.writeText(texto); } catch { /* navegador sem permissao */ }
    b.textContent = 'Copiado!';
    setTimeout(() => { b.textContent = texto; }, 900);
  }));
}

// ---------- Gerar documento ----------
let cacheProcessos = null;
const rotuloCampo = (k) => k.replace(/_/g, ' ').replace(/^./, (c) => c.toUpperCase());

/**
 * Formulario para gerar um documento .docx preenchido.
 * @param documento  documento da biblioteca
 * @param cliente    {id, nome} ja escolhido (ex.: vindo da ficha do cliente)
 * @param aoGerar    chamado depois de baixar (ex.: recarregar os arquivos do cliente)
 * @param lancamento recibo: lancamento do financeiro que preenche os campos {{recibo_...}}
 */
export async function gerarDocumento({ documento, cliente = null, aoGerar, lancamento = null } = {}) {
  cacheProcessos ??= await api.get('/api/processos/opcoes');
  const campos = await api.get(`/api/biblioteca/${documento.id}/campos`);
  const { el, fechar, erro } = abrirModal(`
    <h2>${lancamento ? 'Gerar recibo' : 'Gerar documento'}</h2>
    <p class="subtitulo">${esc(documento.nome)}${lancamento ? ` · ${esc(lancamento.descricao)} (${fmtMoeda(lancamento.valor)})` : ''}</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <div class="campo"><span>Cliente</span><div id="campo-cliente-doc"></div></div>
      <div class="linha-2">
        <label><span>Processo <span class="opcional">(opcional)</span></span><select name="processoId"></select></label>
        <label><span>Cidade <span class="opcional">(local da assinatura)</span></span><input type="text" name="cidade" maxlength="100" value="${esc(localStorage.getItem('doc-cidade') ?? '')}" placeholder="Ex.: São Paulo/SP"></label>
      </div>
      ${campos.extras.length ? `<h3 class="secao-titulo">Informações deste documento</h3>
        ${campos.extras.map((k) => `<label><span>${esc(rotuloCampo(k))}</span><input type="text" name="x_${esc(k)}"></label>`).join('')}` : ''}
      <div class="funcoes" role="radiogroup" aria-label="Formato">
        <label class="funcao"><input type="radio" name="formato" value="docx" ${localStorage.getItem('doc-formato') === 'pdf' ? '' : 'checked'}>Word (.docx), para revisar</label>
        <label class="funcao"><input type="radio" name="formato" value="pdf" ${localStorage.getItem('doc-formato') === 'pdf' ? 'checked' : ''}>PDF, pronto para assinar</label>
      </div>
      <label class="check-linha"><input type="checkbox" name="salvarNoCliente" ${cliente ? 'checked' : ''}><span>Salvar uma cópia (.docx) nos arquivos do cliente</span></label>
      <p class="nota">Este documento tem ${campos.automaticos.length} campo(s) preenchido(s) automaticamente${campos.automaticos.length ? ': ' + listaCampos(campos.automaticos) : ''}. Campos sem informação saem como "______".</p>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">${ICONE.baixar}Gerar</button>
      </div>
    </form>`);
  el.classList.add('modal-largo');
  const form = el.querySelector('form');
  const f = form.elements;

  const preencherProcessos = (clienteId) => {
    const lista = clienteId ? cacheProcessos.filter((p) => p.clienteId === clienteId) : [];
    f.processoId.innerHTML = `<option value="">${clienteId ? (lista.length ? 'Nenhum' : 'Cliente sem processos') : 'Escolha o cliente primeiro'}</option>`
      + lista.map((p) => `<option value="${p.id}">${esc(p.numero)}</option>`).join('');
  };
  const campo = campoCliente(el.querySelector('#campo-cliente-doc'), {
    inicial: cliente,
    aoMudar: (c) => {
      preencherProcessos(c?.id);
      if (!c) f.salvarNoCliente.checked = false;
    },
  });
  preencherProcessos(cliente?.id);
  if (lancamento?.processoId) f.processoId.value = String(lancamento.processoId);

  aoEnviar(form, erro, async () => {
    if (campo.textoPendente()) return erro('Selecione o cliente na lista, ou apague o nome.');
    const c = campo.valor();
    if (f.salvarNoCliente.checked && !c) return erro('Escolha o cliente para salvar a cópia nos arquivos dele.');
    if (f.cidade.value.trim()) localStorage.setItem('doc-cidade', f.cidade.value.trim());
    if (lancamento && !c) return erro('Escolha o cliente do recibo.');
    const pdf = f.formato.value === 'pdf';
    localStorage.setItem('doc-formato', pdf ? 'pdf' : 'docx');
    const corpo = {
      clienteId: c?.id ?? null,
      processoId: f.processoId.value ? Number(f.processoId.value) : null,
      cidade: f.cidade.value,
      extras: Object.fromEntries(campos.extras.map((k) => [k, f[`x_${k}`].value])),
      salvarNoCliente: f.salvarNoCliente.checked,
      lancamentoId: lancamento?.id ?? null,
    };
    if (pdf) {
      const r = await api.receber(`/api/biblioteca/${documento.id}/gerar`, corpo);
      fechar();
      await aoGerar?.();
      abrirParaPdf(new File([r.blob], r.nome, { type: r.blob.type }), r.nome.replace(/\.docx$/i, ''));
      return;
    }
    const cab = await api.baixar(`/api/biblioteca/${documento.id}/gerar`, corpo);
    fechar();
    aviso('Documento gerado', `O arquivo foi baixado. Abra no Word para revisar${cab.get('X-Salvo-No-Cliente') ? ' — uma cópia ficou nos Arquivos do cliente' : ''}.`);
    await aoGerar?.();
  });
}

/**
 * Escolher um documento da biblioteca e gerar para um cliente (botao na ficha do cliente).
 * Com lancamento (botao "Recibo" no financeiro), mostra so os modelos da categoria Recibos.
 */
export async function escolherEGerar({ cliente, aoGerar, lancamento = null }) {
  const docx = (await api.get('/api/biblioteca')).filter((d) => d.docx && d.categoria !== 'PAPEL_TIMBRADO'
    && (!lancamento || d.categoria === 'RECIBO'));
  const vazio = lancamento
    ? `<p class="vazio">Nenhum modelo de recibo na biblioteca. Envie um .docx na categoria <strong>Recibos</strong> com os campos
        <code>{{recibo_valor}}</code>, <code>{{recibo_valor_extenso}}</code>, <code>{{recibo_referente}}</code> e <code>{{recibo_data}}</code>.</p>`
    : '<p class="vazio">Nenhum modelo em Word (.docx) na biblioteca ainda. Envie os seus modelos na página Biblioteca.</p>';
  const { el, fechar } = abrirModal(`
    <h2>${lancamento ? 'Gerar recibo' : 'Gerar documento'}</h2>
    <p class="subtitulo">Escolha o modelo para ${esc(cliente.nome)}.</p>
    ${docx.length ? `<div class="menu-lista">${docx.map((d) => `<button class="btn escolha" data-doc="${d.id}"><strong>${esc(d.nome)}</strong><span>${CATEGORIAS[d.categoria]}</span></button>`).join('')}</div>`
      : vazio}
    <div class="modal-rodape"><a class="btn" href="#/biblioteca" data-fechar>Abrir a biblioteca</a><button class="btn" data-fechar>Cancelar</button></div>`);
  el.querySelectorAll('[data-doc]').forEach((b) => b.addEventListener('click', () => {
    fechar();
    gerarDocumento({ documento: docx.find((d) => d.id === Number(b.dataset.doc)), cliente, aoGerar, lancamento }).catch((e) => aviso('Atenção', e.message));
  }));
}
