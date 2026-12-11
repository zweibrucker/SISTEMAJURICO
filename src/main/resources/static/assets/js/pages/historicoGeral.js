// Historico geral do escritorio (somente gestor): todas as alteracoes, com filtro por pessoa e tipo de registro.
import { api } from '../api.js';
import { esc } from '../util.js';
import { listaHistorico } from '../historico.js';

const TIPOS = {
  CLIENTE: 'Clientes', PROCESSO: 'Processos', TAREFA: 'Tarefas', ATIVIDADE: 'Agenda', ATENDIMENTO: 'Atendimentos',
  ARQUIVO: 'Arquivos', CALCULO: 'Cálculos', LANCAMENTO: 'Financeiro', CONTRATO: 'Honorários', DOCUMENTO: 'Biblioteca',
  COLABORADOR: 'Colaboradores', FERIADO: 'Feriados',
};

const filtros = { usuarioId: '', entidade: '' };

export async function renderHistoricoGeral(el) {
  const pessoas = await api.get('/api/usuarios');
  el.innerHTML = `
    <div class="pagina-barra">
      <div class="acoes-barra">
        <select id="hist-pessoa" class="select-limpo" aria-label="Pessoa">
          <option value="">Todas as pessoas</option>
          ${pessoas.map((u) => `<option value="${u.id}">${esc(u.nome)}</option>`).join('')}
        </select>
        <select id="hist-tipo" class="select-limpo" aria-label="Tipo de registro">
          <option value="">Todos os registros</option>
          ${Object.entries(TIPOS).map(([k, r]) => `<option value="${k}">${r}</option>`).join('')}
        </select>
      </div>
    </div>
    <section class="card"><div id="hist-lista"></div></section>`;

  const pessoa = el.querySelector('#hist-pessoa'), tipo = el.querySelector('#hist-tipo');
  pessoa.value = filtros.usuarioId;
  tipo.value = filtros.entidade;
  const carregar = () => listaHistorico(el.querySelector('#hist-lista'), filtros, { links: true });
  pessoa.addEventListener('change', () => { filtros.usuarioId = pessoa.value; carregar(); });
  tipo.addEventListener('change', () => { filtros.entidade = tipo.value; carregar(); });
  await carregar();
}
