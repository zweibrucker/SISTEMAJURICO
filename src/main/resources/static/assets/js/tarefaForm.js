// Formulario (modal) de tarefa: modelos da advocacia, prazos (inicio, final, fatal), envolvidos, cliente e processo.
import { api } from './api.js';
import { esc, nome, hojeISO, fmtData } from './util.js';
import { usuarioAtual } from './app.js';
import { abrirModal, aoEnviar } from './modal.js';
import { campoCliente } from './buscaCliente.js';

const PRIORIDADES = ['BAIXA', 'MEDIA', 'ALTA'];
let cacheModelos = null;
let cacheColaboradores = null;

export async function carregarModelos() {
  cacheModelos ??= await api.get('/api/tarefas/modelos');
  return cacheModelos;
}

/**
 * @param tarefa        TarefaDto para editar (null = nova)
 * @param cliente       {id, nome} para ja vir preenchido (ex.: ficha do cliente)
 * @param processoFixo  {id, numero, clienteId, clienteNome} trava o processo (pagina do processo)
 * @param aoSalvar      recebe a tarefa salva
 */
export async function formularioTarefa({ tarefa = null, cliente = null, processoFixo = null, aoSalvar } = {}) {
  const [modelos, colaboradores, processos] = await Promise.all([
    carregarModelos(),
    cacheColaboradores ?? api.get('/api/colaboradores'),
    api.get('/api/processos/opcoes'),
  ]);
  cacheColaboradores = colaboradores;

  const t = tarefa;
  const respInicial = t?.atribuidoAId ?? usuarioAtual.id;
  const envolvidos = new Set((t?.participantes ?? []).map((p) => p.id));
  const clienteInicial = t?.clienteId ? { id: t.clienteId, nome: t.clienteNome }
    : processoFixo ? { id: processoFixo.clienteId, nome: processoFixo.clienteNome } : cliente;
  const categorias = [...new Set(modelos.map((m) => m.categoria))];

  const { el, fechar, erro } = abrirModal(`
    <h2>${t ? 'Editar tarefa' : 'Nova tarefa'}</h2>
    <p class="subtitulo">${t ? 'Altere os dados e salve.' : 'Escolha um modelo para preencher prazos e subtarefas, ou crie do zero.'}</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      ${t ? '' : `
      <label>Modelo
        <select name="modelo">
          <option value="">Tarefa livre (sem modelo)</option>
          ${categorias.map((c) => `<optgroup label="${esc(c)}">${modelos.filter((m) => m.categoria === c)
            .map((m) => `<option value="${m.id}">${esc(m.nome)}${m.diasFatal ? ` · ${m.diasFatal} dias úteis` : ''}</option>`).join('')}</optgroup>`).join('')}
        </select>
      </label>
      <p class="nota" data-fundamento hidden></p>`}
      <label>O que precisa ser feito <input type="text" name="titulo" maxlength="200" value="${esc(t?.titulo ?? '')}" placeholder="Ex.: Contestação — João x Transportes"></label>

      <div class="campo">
        <span>Cliente <span class="opcional">(opcional)</span></span>
        <div id="campo-cliente-tarefa"></div>
      </div>
      <label><span>Processo <span class="opcional">(opcional)</span></span><select name="processoId" ${processoFixo ? 'disabled' : ''}></select></label>

      <div class="linha-3-iguais">
        <label>Início <input type="date" name="dataInicio" value="${esc(t?.dataInicio ?? (t ? '' : hojeISO()))}"></label>
        <label><span>Prazo final <span class="opcional">(meta)</span></span><input type="date" name="prazo" value="${esc(t?.prazo ?? '')}"></label>
        <label class="rotulo-fatal"><span>Prazo fatal <span class="opcional">(limite)</span></span><input type="date" name="prazoFatal" value="${esc(t?.prazoFatal ?? '')}"></label>
      </div>
      <p class="nota">O prazo final é a meta interna; o <strong>prazo fatal</strong> é o limite que não pode ser ultrapassado. A sugestão dos modelos conta dias úteis, pulando feriados nacionais, o recesso forense (20/12 a 20/01) e os feriados locais cadastrados em Feriados — confira no caso concreto.</p>

      <div class="linha-2">
        <label>Responsável
          <select name="atribuidoAId">${colaboradores.map((c) => `<option value="${c.id}" ${c.id === respInicial ? 'selected' : ''}>${esc(c.nome)}${c.id === usuarioAtual.id ? ' (eu)' : ''}</option>`).join('')}</select>
        </label>
        <label>Prioridade
          <select name="prioridade">${PRIORIDADES.map((p) => `<option value="${p}" ${(t?.prioridade ?? 'MEDIA') === p ? 'selected' : ''}>${nome(p)}</option>`).join('')}</select>
        </label>
      </div>
      <div class="campo">
        <span>Envolvidos <span class="opcional">(participam e comentam)</span></span>
        <div class="chips" id="envolvidos">
          ${colaboradores.map((c) => `<label class="chip-check"><input type="checkbox" value="${c.id}" ${envolvidos.has(c.id) ? 'checked' : ''}><span>${esc(c.nome)}</span></label>`).join('')}
        </div>
      </div>
      <label><span>Descrição <span class="opcional">(opcional)</span></span><textarea name="descricao" rows="3" maxlength="4000">${esc(t?.descricao ?? '')}</textarea></label>
      ${t ? '' : `<label><span>Subtarefas <span class="opcional">(uma por linha)</span></span><textarea name="subtarefas" rows="4" placeholder="Ex.: Ler a inicial&#10;Redigir&#10;Protocolar"></textarea></label>`}

      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">${t ? 'Salvar alterações' : 'Criar tarefa'}</button>
      </div>
    </form>`);
  el.classList.add('modal-largo');

  const form = el.querySelector('form');
  const f = form.elements;

  // O responsavel nao precisa aparecer como envolvido
  const marcarResponsavel = () => {
    el.querySelectorAll('#envolvidos input').forEach((c) => {
      const eResp = c.value === f.atribuidoAId.value;
      c.closest('.chip-check').hidden = eResp;
      if (eResp) c.checked = false;
    });
  };
  f.atribuidoAId.addEventListener('change', marcarResponsavel);
  marcarResponsavel();

  // Processos: com cliente escolhido, so os dele
  const preencherProcessos = (clienteId, selecionado) => {
    if (processoFixo) {
      f.processoId.innerHTML = `<option value="${processoFixo.id}">${esc(processoFixo.numero)}</option>`;
      return;
    }
    const lista = clienteId ? processos.filter((p) => p.clienteId === clienteId) : processos;
    f.processoId.innerHTML = `<option value="">${lista.length ? 'Nenhum' : 'Nenhum processo'}</option>`
      + lista.map((p) => `<option value="${p.id}">${esc(p.numero)}${clienteId ? '' : ' · ' + esc(p.cliente)}</option>`).join('');
    f.processoId.value = lista.some((p) => p.id === selecionado) ? String(selecionado) : '';
  };
  const campo = campoCliente(el.querySelector('#campo-cliente-tarefa'), {
    inicial: clienteInicial,
    aoMudar: (c) => preencherProcessos(c?.id ?? null, Number(f.processoId.value) || null),
  });
  preencherProcessos(clienteInicial?.id ?? null, t?.processoId ?? null);
  f.processoId.addEventListener('change', () => {
    const p = processos.find((x) => x.id === Number(f.processoId.value));
    if (p && !campo.valor()) campo.definir({ id: p.clienteId, nome: p.cliente });
  });

  // Modelo: preenche titulo, descricao, prioridade, subtarefas e prazos sugeridos
  let tituloDoModelo = '';
  // Dias uteis contados pelo servidor: pula fins de semana, feriados, recesso (20/12 a 20/01) e feriados locais
  const somarDiasUteis = async (data, dias) => (await api.get(`/api/prazos/somar?data=${data}&dias=${dias}`)).data;
  const aplicarPrazosDoModelo = async (m) => {
    if (!m?.diasFatal || !f.dataInicio.value) return;
    f.prazoFatal.value = await somarDiasUteis(f.dataInicio.value, m.diasFatal);
    f.prazo.value = m.folga ? await somarDiasUteis(f.prazoFatal.value, -m.folga) : f.prazoFatal.value;
  };
  f.modelo?.addEventListener('change', async () => {
    const m = modelos.find((x) => x.id === f.modelo.value);
    const fundamento = el.querySelector('[data-fundamento]');
    if (!m) { fundamento.hidden = true; return; }
    if (!f.titulo.value.trim() || f.titulo.value === tituloDoModelo) {
      f.titulo.value = tituloDoModelo = m.nome;
    }
    if (!f.descricao.value.trim()) f.descricao.value = m.descricao;
    f.prioridade.value = m.prioridade;
    f.subtarefas.value = m.subtarefas.join('\n');
    await aplicarPrazosDoModelo(m);
    fundamento.hidden = !m.fundamento;
    fundamento.innerHTML = m.fundamento ? `<strong>Prazo legal:</strong> ${esc(m.fundamento)}${f.prazoFatal.value ? ` → fatal sugerido em ${fmtData(f.prazoFatal.value)}` : ''}` : '';
  });
  f.dataInicio.addEventListener('change', () => {
    const m = modelos.find((x) => x.id === f.modelo?.value);
    aplicarPrazosDoModelo(m);
  });

  f.titulo.focus();

  aoEnviar(form, erro, async () => {
    if (!f.titulo.value.trim()) return erro('Informe o que precisa ser feito.');
    if (campo.textoPendente()) return erro('Selecione o cliente na lista (ou a opção de cadastrar), ou apague o nome.');
    const di = f.dataInicio.value, pf = f.prazo.value, fat = f.prazoFatal.value;
    if (di && pf && pf < di) return erro('O prazo final não pode ser antes do início.');
    if (di && fat && fat < di) return erro('O prazo fatal não pode ser antes do início.');
    if (pf && fat && pf > fat) return erro('O prazo final não pode passar do prazo fatal.');

    const modelo = modelos.find((x) => x.id === f.modelo?.value);
    const corpo = {
      titulo: f.titulo.value,
      descricao: f.descricao.value,
      atribuidoAId: Number(f.atribuidoAId.value),
      participantesIds: [...el.querySelectorAll('#envolvidos input:checked')].map((c) => Number(c.value)),
      dataInicio: di || null, prazo: pf || null, prazoFatal: fat || null,
      prioridade: f.prioridade.value,
      modelo: t ? t.modelo : (modelo?.nome ?? null),
      clienteId: campo.valor()?.id ?? null,
      processoId: processoFixo ? processoFixo.id : (f.processoId.value ? Number(f.processoId.value) : null),
      subtarefas: t ? null : f.subtarefas.value.split('\n').map((s) => s.trim()).filter(Boolean),
    };
    const salvo = t ? await api.put(`/api/tarefas/${t.id}`, corpo) : await api.post('/api/tarefas', corpo);
    fechar();
    await aoSalvar?.(salvo.tarefa ?? salvo);
  });
}
