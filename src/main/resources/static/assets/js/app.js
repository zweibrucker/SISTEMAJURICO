// Roteador simples baseado no hash da URL (#/dashboard, #/clientes...).
import { api } from './api.js';
import { nome } from './util.js';
import { fecharTodosModais } from './modal.js';
import { ligarBuscaGeral } from './buscaGeral.js';
import { renderDashboard } from './pages/dashboard.js';
import { renderColaboradores } from './pages/colaboradores.js';
import { renderAgenda } from './pages/agenda.js';
import { renderClientes } from './pages/clientes.js';
import { renderCliente, trocarAbaCliente } from './pages/cliente.js';
import { renderProcesso } from './pages/processo.js';
import { renderTarefas } from './pages/tarefas.js';
import { renderAlertas } from './pages/alertas.js';
import { renderBiblioteca } from './pages/biblioteca.js';
import { renderFeriados } from './pages/feriados.js';
import { renderHistoricoGeral } from './pages/historicoGeral.js';
import { renderRelatorios } from './pages/relatorios.js';
import { renderIntimacoes } from './pages/intimacoes.js';

// Cada rota recebe (elemento, parametro, extra) — ex.: #/clientes/5/financeiro -> "5", "financeiro"
const rotas = {
  dashboard:     { titulo: 'Dashboard',     render: renderDashboard },
  agenda:        { titulo: 'Agenda',        render: renderAgenda },
  processos:     { titulo: 'Processo',      render: renderProcesso, menu: 'clientes' },
  clientes:      { titulo: (id) => (id ? 'Ficha do cliente' : 'Clientes'), render: (el, id, aba) => (id ? renderCliente(el, id, aba) : renderClientes(el)) },
  tarefas:       { titulo: 'Tarefas',       render: renderTarefas },
  alertas:       { titulo: 'Alertas',       render: renderAlertas },
  intimacoes:    { titulo: 'Intimações',    render: renderIntimacoes },
  biblioteca:    { titulo: 'Biblioteca',    render: renderBiblioteca },
  relatorios:    { titulo: 'Relatórios',    render: renderRelatorios },
  colaboradores: { titulo: 'Colaboradores', render: renderColaboradores },
  feriados:      { titulo: 'Feriados',      render: renderFeriados },
  historico:     { titulo: 'Histórico',     render: renderHistoricoGeral, soGestor: true },
};

const conteudo = document.getElementById('conteudo');

/** Usuario logado, disponivel para as paginas. */
export let usuarioAtual = null;

async function navegar() {
  let [chave, parametro, extra] = location.hash.replace(/^#\/?/, '').split('/');
  if (!rotas[chave] || (rotas[chave].soGestor && !usuarioAtual.gestor)) chave = 'dashboard';
  const rota = rotas[chave];
  fecharTodosModais();

  const titulo = typeof rota.titulo === 'function' ? rota.titulo(parametro) : rota.titulo;
  document.getElementById('titulo-pagina').textContent = titulo;
  document.title = `${titulo} · Jura`;
  document.querySelectorAll('#menu a').forEach((a) =>
    a.classList.toggle('ativo', a.dataset.rota === (rota.menu ?? chave)));

  // Trocar so a aba da ficha do cliente nao recarrega a pagina inteira
  if (chave === 'clientes' && parametro && trocarAbaCliente(conteudo, parametro, extra)) return;

  atualizarBadgeAlertas();
  conteudo.innerHTML = '<p class="muted">Carregando…</p>';
  try {
    await rota.render(conteudo, parametro, extra);
    // Transicao suave so ao trocar de pagina (nao a cada atualizacao dentro dela)
    conteudo.classList.add('entrar');
    setTimeout(() => conteudo.classList.remove('entrar'), 450);
  } catch (e) {
    console.error(e);
    conteudo.innerHTML = `<div class="erro">Não foi possível carregar a página. ${e.message}</div>`;
  }
}

async function iniciar() {
  usuarioAtual = await api.get('/api/auth/me');

  document.getElementById('usuario-nome').textContent = usuarioAtual.nome;
  document.getElementById('usuario-perfil').textContent =
    nome(usuarioAtual.perfil) + (usuarioAtual.gestor ? ' · Gestor' : '');
  if (usuarioAtual.gestor) {
    atualizarPendentes();
    document.querySelectorAll('[data-so-gestor]').forEach((a) => { a.hidden = false; });
  }

  document.getElementById('btn-sair').addEventListener('click', async () => {
    await api.post('/api/auth/logout');
    location.href = '/login.html';
  });

  const hoje = new Date().toLocaleDateString('pt-BR', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
  document.getElementById('data-hoje').textContent = hoje.charAt(0).toUpperCase() + hoje.slice(1);

  ligarBuscaGeral();
  window.addEventListener('hashchange', navegar);
  navegar();
}

/** Numero no menu "Alertas": meus alertas vencidos ou de hoje. */
export async function atualizarBadgeAlertas() {
  try {
    const { urgentes } = await api.get('/api/alertas/contagem');
    const b = document.getElementById('badge-alertas');
    b.hidden = !urgentes;
    b.textContent = urgentes;
  } catch { /* o menu nao deve quebrar a navegacao */ }
}

/** Mostra no menu quantos cadastros aguardam aprovacao. */
export async function atualizarPendentes() {
  const lista = await api.get('/api/usuarios');
  const pendentes = lista.filter((u) => !u.ativo).length;
  const b = document.getElementById('badge-colaboradores');
  b.hidden = !pendentes;
  b.textContent = pendentes;
}

iniciar();
