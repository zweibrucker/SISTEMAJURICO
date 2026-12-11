// Busca geral (Ctrl+K ou botao "Buscar" no topo): clientes, processos e tarefas de qualquer tela.
// Setas sobem/descem, Enter abre, Esc fecha.
import { api } from './api.js';
import { ICONE } from './icones.js';
import { esc, nome, mascaraDoc, rotuloStatus } from './util.js';
import { abrirModal } from './modal.js';
import { abrirTarefa } from './tarefaDetalhe.js';

let aberta = null;

export function ligarBuscaGeral() {
  document.getElementById('btn-busca')?.addEventListener('click', abrirBusca);
  document.addEventListener('keydown', (ev) => {
    if ((ev.ctrlKey || ev.metaKey) && ev.key.toLowerCase() === 'k') {
      ev.preventDefault();
      abrirBusca();
    }
  });
}

function abrirBusca() {
  if (aberta) { aberta.querySelector('input').select(); return; }
  const { el, fechar } = abrirModal(`
    <div class="paleta">
      <label class="paleta-campo">${ICONE.busca}
        <input type="search" placeholder="Buscar cliente, CPF/CNPJ, número do processo ou tarefa" autocomplete="off" aria-label="Buscar">
        <kbd>Esc</kbd>
      </label>
      <div class="paleta-resultados"><p class="paleta-dica">Digite pelo menos 2 letras ou números.</p></div>
    </div>`, { aoFechar: () => { aberta = null; } });
  aberta = el;

  const campo = el.querySelector('input');
  const area = el.querySelector('.paleta-resultados');
  let espera, pedido = 0, atual = -1;

  const itens = () => [...area.querySelectorAll('.paleta-item')];
  const marcar = (i) => {
    const lista = itens();
    if (!lista.length) return;
    atual = (i + lista.length) % lista.length;
    lista.forEach((x, n) => x.classList.toggle('ativo', n === atual));
    lista[atual].scrollIntoView({ block: 'nearest' });
  };
  const abrir = (item) => {
    fechar();
    if (item.dataset.tarefa) abrirTarefa(Number(item.dataset.tarefa));
    else location.hash = item.dataset.href;
  };

  campo.addEventListener('input', () => {
    clearTimeout(espera);
    espera = setTimeout(async () => {
      const termo = campo.value.trim();
      const meu = ++pedido;
      if (termo.length < 2) { area.innerHTML = '<p class="paleta-dica">Digite pelo menos 2 letras ou números.</p>'; return; }
      const r = await api.get(`/api/busca?q=${encodeURIComponent(termo)}`);
      if (meu !== pedido) return; // chegou depois de uma busca mais nova
      area.innerHTML = desenhar(r) || `<p class="paleta-dica">Nada encontrado para “${esc(termo)}”.</p>`;
      atual = -1;
      marcar(0);
      itens().forEach((x, n) => {
        x.addEventListener('click', () => abrir(x));
        x.addEventListener('mousemove', () => { if (atual !== n) marcar(n); });
      });
    }, 150);
  });
  campo.addEventListener('keydown', (ev) => {
    if (ev.key === 'ArrowDown') { ev.preventDefault(); marcar(atual + 1); }
    else if (ev.key === 'ArrowUp') { ev.preventDefault(); marcar(atual - 1); }
    else if (ev.key === 'Enter') { ev.preventDefault(); const x = itens()[atual]; if (x) abrir(x); }
  });
  campo.focus();
}

function desenhar(r) {
  const grupo = (titulo, lista, linha) => (lista.length
    ? `<div class="paleta-grupo">${titulo}</div>${lista.map(linha).join('')}` : '');
  return grupo('Clientes', r.clientes, (c) => `
      <button type="button" class="paleta-item" data-href="#/clientes/${c.id}">
        <span class="paleta-principal">${esc(c.nome)}</span>
        <span class="paleta-sub">${c.documento ? esc(mascaraDoc(c.documento, c.tipo)) : (c.tipo === 'PJ' ? 'Pessoa jurídica' : 'Pessoa física')}</span>
      </button>`)
    + grupo('Processos e serviços', r.processos, (p) => `
      <button type="button" class="paleta-item" data-href="#/processos/${p.id}">
        <span class="paleta-principal">${esc(p.numero)}</span>
        <span class="paleta-sub">${p.tipo && p.tipo !== 'JUDICIAL' ? esc(p.tipoRotulo) + ' · ' : ''}${esc(p.clienteNome)} · ${rotuloStatus(p.status, p.tipo)}</span>
      </button>`)
    + grupo('Tarefas', r.tarefas, (t) => `
      <button type="button" class="paleta-item" data-tarefa="${t.id}">
        <span class="paleta-principal">${esc(t.titulo)}</span>
        <span class="paleta-sub">${t.clienteNome ? esc(t.clienteNome) + ' · ' : ''}${nome(t.status)}</span>
      </button>`);
}
