// Campo de busca de cliente com sugestoes enquanto digita e opcao de cadastro rapido.
// Reutilizavel em qualquer formulario (agenda, tarefas, processos...).
import { api } from './api.js';
import { ICONE } from './icones.js';
import { esc, iniciais, mascaraTelefone } from './util.js';

/** Minusculas e sem acentos ("João" -> "joao"). */
const normalizar = (s) => String(s ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();

/**
 * Monta o campo dentro de `el`.
 * @param {HTMLElement} el
 * @param {{ inicial?: {id:number, nome:string}|null, aoMudar?: (cliente) => void }} opcoes
 * @returns {{ valor: () => ({id, nome}|null), definir: (cliente) => void, textoPendente: () => boolean }}
 */
export function campoCliente(el, { inicial = null, aoMudar = () => {} } = {}) {
  el.classList.add('busca');
  el.innerHTML = `
    <div class="busca-campo">
      ${ICONE.busca}
      <input type="text" autocomplete="off" spellcheck="false" placeholder="Digite o nome do cliente"
             role="combobox" aria-autocomplete="list" aria-expanded="false">
      <button type="button" class="busca-limpar" aria-label="Remover cliente" hidden>×</button>
    </div>
    <ul class="busca-lista" role="listbox" hidden></ul>`;

  const input = el.querySelector('input');
  const lista = el.querySelector('.busca-lista');
  const limpar = el.querySelector('.busca-limpar');
  let selecionado = null;
  let itens = [];
  let ativo = -1;
  let timer = null;
  let sequencia = 0; // descarta respostas antigas quando a pessoa digita rapido

  function definir(cliente, avisar = true) {
    selecionado = cliente;
    input.value = cliente ? cliente.nome : '';
    el.classList.toggle('vinculado', !!cliente);
    limpar.hidden = !cliente;
    fecharLista();
    if (avisar) aoMudar(cliente);
  }

  function fecharLista() {
    lista.hidden = true;
    input.setAttribute('aria-expanded', 'false');
  }

  async function buscar() {
    const termo = input.value.trim();
    const minha = ++sequencia;
    let resultado;
    try {
      resultado = await api.get('/api/clientes/busca?q=' + encodeURIComponent(termo));
    } catch (e) {
      lista.innerHTML = `<li class="busca-vazio">${esc(e.message)}</li>`;
      lista.hidden = false;
      return;
    }
    if (minha !== sequencia) return;

    itens = resultado.map((c) => ({ tipo: 'cliente', cliente: c }));
    const existeIgual = resultado.some((c) => normalizar(c.nome) === normalizar(termo));
    if (termo && !existeIgual) itens.push({ tipo: 'novo', nome: termo.replace(/\s+/g, ' ') });
    ativo = itens.length ? 0 : -1;
    desenharLista(termo);
  }

  function desenharLista(termo) {
    if (!itens.length) {
      lista.innerHTML = `<li class="busca-vazio">${termo ? 'Nenhum cliente encontrado.' : 'Nenhum cliente cadastrado ainda. Digite o nome para cadastrar.'}</li>`;
    } else {
      lista.innerHTML = itens.map((it, i) => it.tipo === 'cliente'
        ? `<li role="option" data-i="${i}" class="${i === ativo ? 'ativo' : ''}">
             <span class="busca-avatar">${esc(iniciais(it.cliente.nome))}</span>
             <span class="busca-texto">
               <span class="busca-nome">${destacar(it.cliente.nome, termo)}</span>
               ${detalheCliente(it.cliente)}
             </span>
           </li>`
        : `<li role="option" data-i="${i}" class="busca-novo ${i === ativo ? 'ativo' : ''}">
             <span class="busca-avatar">${ICONE.mais}</span>
             <span class="busca-texto">
               <span class="busca-nome">Cadastrar “${esc(it.nome)}”</span>
               <span class="busca-sub">Novo cliente · os demais dados podem ser completados depois</span>
             </span>
           </li>`).join('');
    }
    lista.hidden = false;
    input.setAttribute('aria-expanded', 'true');
  }

  async function escolher(i) {
    const it = itens[i];
    if (!it) return;
    if (it.tipo === 'cliente') { definir(it.cliente); return; }
    try {
      const novo = await api.post('/api/clientes/rapido', { nome: it.nome });
      definir(novo);
    } catch (e) {
      lista.innerHTML = `<li class="busca-vazio">${esc(e.message)}</li>`;
    }
  }

  function mover(direcao) {
    if (lista.hidden || !itens.length) return;
    ativo = (ativo + direcao + itens.length) % itens.length;
    lista.querySelectorAll('li[data-i]').forEach((li) => li.classList.toggle('ativo', Number(li.dataset.i) === ativo));
    lista.querySelector('li.ativo')?.scrollIntoView({ block: 'nearest' });
  }

  // ----- Eventos -----
  input.addEventListener('input', () => {
    if (selecionado && input.value !== selecionado.nome) {
      selecionado = null; // mudou o texto: desfaz o vinculo
      el.classList.remove('vinculado');
      aoMudar(null);
    }
    limpar.hidden = !input.value;
    clearTimeout(timer);
    timer = setTimeout(buscar, 180);
  });
  input.addEventListener('focus', () => { if (!selecionado) buscar(); });
  input.addEventListener('blur', () => setTimeout(fecharLista, 150));
  input.addEventListener('keydown', (ev) => {
    if (ev.key === 'ArrowDown') { ev.preventDefault(); if (lista.hidden) buscar(); else mover(1); }
    else if (ev.key === 'ArrowUp') { ev.preventDefault(); mover(-1); }
    else if (ev.key === 'Enter' && !lista.hidden) { ev.preventDefault(); escolher(ativo); }
    else if (ev.key === 'Escape' && !lista.hidden) { ev.stopPropagation(); fecharLista(); }
  });
  // mousedown (e nao click) para escolher antes de o campo perder o foco
  lista.addEventListener('mousedown', (ev) => {
    const li = ev.target.closest('li[data-i]');
    if (!li) return;
    ev.preventDefault();
    escolher(Number(li.dataset.i));
  });
  limpar.addEventListener('click', () => { definir(null); input.focus(); });

  if (inicial) definir(inicial, false);

  return {
    valor: () => selecionado,
    definir,
    textoPendente: () => !selecionado && input.value.trim() !== '',
  };
}

function detalheCliente(c) {
  const partes = [c.tipo === 'PJ' ? 'Pessoa jurídica' : 'Pessoa física', c.documento, c.telefone && mascaraTelefone(c.telefone)].filter(Boolean);
  return `<span class="busca-sub">${esc(partes.join(' · '))}</span>`;
}

/** Destaca em negrito o trecho digitado (sem considerar acentos). */
function destacar(nome, termo) {
  const t = normalizar(termo);
  const n = normalizar(nome);
  const i = t ? n.indexOf(t) : -1;
  if (i < 0) return esc(nome);
  return esc(nome.slice(0, i)) + '<mark>' + esc(nome.slice(i, i + t.length)) + '</mark>' + esc(nome.slice(i + t.length));
}
