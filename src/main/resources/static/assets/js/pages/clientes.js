// Lista de clientes: busca, indicador de cadastro incompleto e botao de novo cliente.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, iniciais, mascaraDoc, mascaraTelefone } from '../util.js';
import { formularioCliente } from './clienteForm.js';

let termo = ''; // mantido ao voltar da ficha para a lista

export async function renderClientes(el) {
  el.innerHTML = `
    <div class="pagina-barra">
      <label class="busca-pagina">${ICONE.busca}
        <input type="search" id="busca-clientes" placeholder="Buscar por nome, CPF/CNPJ, telefone ou e-mail" value="${esc(termo)}" aria-label="Buscar clientes">
      </label>
      <button class="btn btn-primario" id="btn-novo-cliente">${ICONE.mais}Novo cliente</button>
    </div>
    <section class="card" id="lista-clientes"><p class="muted">Carregando…</p></section>`;

  const busca = el.querySelector('#busca-clientes');
  let espera;
  busca.addEventListener('input', () => {
    clearTimeout(espera);
    espera = setTimeout(() => { termo = busca.value.trim(); carregar(el); }, 250);
  });
  el.querySelector('#btn-novo-cliente').addEventListener('click', () =>
    formularioCliente({ aoSalvar: (c) => { location.hash = `#/clientes/${c.id}`; } }));

  await carregar(el);
}

async function carregar(el) {
  const lista = await api.get(`/api/clientes?q=${encodeURIComponent(termo)}`);
  const alvo = el.querySelector('#lista-clientes');
  if (!alvo) return; // a pessoa ja saiu da pagina

  if (!lista.length) {
    alvo.innerHTML = termo
      ? `<p class="vazio">Nenhum cliente encontrado para “${esc(termo)}”.</p>`
      : `<div class="em-breve"><h2>Nenhum cliente cadastrado</h2><p>Cadastre o primeiro cliente para começar a vincular processos, atendimentos e financeiro.</p></div>`;
    return;
  }

  alvo.innerHTML = `
    <div class="tabela-rolagem">
      <table class="tabela-clientes">
        <thead><tr><th>Cliente</th><th>CPF / CNPJ</th><th>Contato</th><th>Cidade</th><th class="num">Processos ativos</th></tr></thead>
        <tbody>
          ${lista.map((c) => `
            <tr data-id="${c.id}" tabindex="0">
              <td>
                <div class="cliente-celula">
                  <span class="avatar avatar-peq">${esc(iniciais(c.nome))}</span>
                  <span>
                    <a class="cliente-link" href="#/clientes/${c.id}">${esc(c.nome)}</a>
                    <span class="sub">${c.tipo === 'PJ' ? 'Pessoa jurídica' : 'Pessoa física'}${c.incompleto ? ' · <span class="tag warn">Cadastro incompleto</span>' : ''}</span>
                  </span>
                </div>
              </td>
              <td class="nowrap">${c.documento ? esc(mascaraDoc(c.documento, c.tipo)) : '<span class="muted">—</span>'}</td>
              <td>${c.telefone ? esc(mascaraTelefone(c.telefone)) : ''}${c.email ? `<span class="sub">${esc(c.email)}</span>` : ''}${!c.telefone && !c.email ? '<span class="muted">—</span>' : ''}</td>
              <td>${c.cidade ? esc(c.cidade) + (c.uf ? '/' + esc(c.uf) : '') : '<span class="muted">—</span>'}</td>
              <td class="num">${c.processosAtivos || '<span class="muted">0</span>'}</td>
            </tr>`).join('')}
        </tbody>
      </table>
    </div>
    <p class="muted pequeno rodape-lista">${lista.length} cliente${lista.length === 1 ? '' : 's'}${termo ? ' encontrado' + (lista.length === 1 ? '' : 's') : ''}</p>`;

  // A linha inteira abre a ficha
  alvo.querySelectorAll('tr[data-id]').forEach((tr) => {
    const abrir = () => { location.hash = `#/clientes/${tr.dataset.id}`; };
    tr.addEventListener('click', (ev) => { if (!ev.target.closest('a')) abrir(); });
    tr.addEventListener('keydown', (ev) => { if (ev.key === 'Enter') abrir(); });
  });
}
