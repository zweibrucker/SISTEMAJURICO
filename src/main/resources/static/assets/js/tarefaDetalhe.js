// Detalhe da tarefa (modal): status, descricao, subtarefas, arquivos, chat de comentarios e dados laterais.
import { api } from './api.js';
import { ICONE } from './icones.js';
import { esc, nome, fmtData, fmtHora, fmtTamanho, iniciais, tagPrazoTarefa, diasAte, hojeISO } from './util.js';
import { abrirModal, aviso, excluir } from './modal.js';
import { formularioTarefa } from './tarefaForm.js';

const STATUS = [['PENDENTE', 'Pendente'], ['EM_ANDAMENTO', 'Em processo'], ['CONCLUIDA', 'Concluída']];

/**
 * Abre a tarefa. `aoMudar` e chamado ao fechar, se algo mudou (para atualizar quadro/listas).
 */
export async function abrirTarefa(id, { aoMudar } = {}) {
  let d = await api.get(`/api/tarefas/${id}`);
  let mudou = false;
  let intervalo = null;

  const { el, fechar } = abrirModal('<div id="tarefa-det"></div>', {
    aoFechar: () => { clearInterval(intervalo); if (mudou) aoMudar?.(); },
  });
  el.classList.add('modal-tarefa');
  const raiz = el.querySelector('#tarefa-det');

  const recarregar = async () => { d = await api.get(`/api/tarefas/${id}`); mudou = true; desenhar(); };

  function desenhar() {
    const t = d.tarefa;
    const feitas = d.subtarefas.filter((s) => s.concluida).length;
    const pct = d.subtarefas.length ? Math.round((feitas / d.subtarefas.length) * 100) : 0;
    const datas = [
      ['Início', t.dataInicio && fmtData(t.dataInicio)],
      ['Prazo final', t.prazo && `${fmtData(t.prazo)}${t.status !== 'CONCLUIDA' ? ` <span class="muted">· ${rel(t.prazo)}</span>` : ''}`],
      ['Prazo fatal', t.prazoFatal && `<strong class="texto-fatal">${fmtData(t.prazoFatal)}</strong>${t.status !== 'CONCLUIDA' ? ` <span class="muted">· ${rel(t.prazoFatal)}</span>` : ''}`],
    ];

    raiz.innerHTML = `
      <div class="td-topo">
        <div class="ficha-tags">
          ${t.modelo ? `<span class="tag">${esc(t.modelo)}</span>` : ''}
          <span class="tag prio-${t.prioridade}">Prioridade ${nome(t.prioridade).toLowerCase()}</span>
          ${tagPrazoTarefa(t)}
        </div>
        <button type="button" class="btn btn-icone" data-fechar-det title="Fechar" aria-label="Fechar">${ICONE.x}</button>
      </div>
      <h2 class="td-titulo">${esc(t.titulo)}</h2>
      <div class="segmentos" role="group" aria-label="Status">
        ${STATUS.map(([s, r]) => `<button type="button" class="segmento ${t.status === s ? 'ativo' : ''} seg-${s}" data-status="${s}">${r}</button>`).join('')}
      </div>

      <div class="td-grid">
        <div class="td-principal">
          <section>
            <h3 class="secao-titulo">Descrição</h3>
            ${t.descricao ? `<div class="detalhe-desc sem-margem">${esc(t.descricao)}</div>` : '<p class="vazio">Sem descrição.</p>'}
          </section>

          <section>
            <h3 class="secao-titulo">Subtarefas ${d.subtarefas.length ? `<span class="muted">${feitas}/${d.subtarefas.length}</span>` : ''}</h3>
            ${d.subtarefas.length ? `<div class="barra td-barra"><div class="feito" style="width:${pct}%"></div></div>` : ''}
            <ul class="subtarefas">
              ${d.subtarefas.map((s) => `
                <li class="${s.concluida ? 'feita' : ''}">
                  <label class="check"><input type="checkbox" data-sub="${s.id}" ${s.concluida ? 'checked' : ''}><span></span></label>
                  <span class="sub-titulo">${esc(s.titulo)}</span>
                  <button type="button" class="btn-x" data-sub-excluir="${s.id}" title="Remover" aria-label="Remover subtarefa">${ICONE.x}</button>
                </li>`).join('')}
            </ul>
            <form class="sub-nova" data-sub-nova>
              <input type="text" maxlength="200" placeholder="+ Adicionar subtarefa" aria-label="Nova subtarefa">
            </form>
          </section>

          <section>
            <h3 class="secao-titulo">Arquivos</h3>
            ${d.anexos.length ? `<ul class="td-arquivos">${d.anexos.map((a) => `
              <li>
                ${ICONE.clipe}
                <a href="/api/tarefas/${id}/anexos/${a.id}/arquivo${a.visualizavel ? '' : '?baixar=true'}" ${a.visualizavel ? 'target="_blank" rel="noopener"' : ''}>${esc(a.nome)}</a>
                <span class="muted pequeno">${fmtTamanho(a.tamanho)}${a.enviadoPorNome ? ' · ' + esc(a.enviadoPorNome) : ''}</span>
                <button type="button" class="btn-x" data-anexo-excluir="${a.id}" title="Excluir" aria-label="Excluir arquivo">${ICONE.x}</button>
              </li>`).join('')}</ul>` : ''}
            <label class="btn btn-peq td-enviar">${ICONE.clipe}Anexar arquivo<input type="file" multiple hidden data-anexo></label>
            <span class="muted pequeno" data-anexo-status></span>
          </section>

          <section>
            <h3 class="secao-titulo">Comentários</h3>
            <div class="chat" data-chat></div>
            <form class="chat-envio" data-chat-form>
              <textarea rows="2" maxlength="4000" placeholder="Escreva para os envolvidos… (Enter envia, Shift+Enter quebra linha)" aria-label="Mensagem"></textarea>
              <button type="submit" class="btn btn-primario btn-icone" title="Enviar" aria-label="Enviar">${ICONE.enviar}</button>
            </form>
          </section>
        </div>

        <aside class="td-lado">
          <dl class="dados dados-compacto td-dados">
            <dt>Responsável</dt><dd>${pessoa(t.atribuidoANome)}</dd>
            <dt>Envolvidos</dt><dd>${t.participantes.length ? t.participantes.map((p) => pessoa(p.nome)).join('') : '<span class="muted">—</span>'}</dd>
            <dt>Cliente</dt><dd>${t.clienteId ? `<a href="#/clientes/${t.clienteId}/tarefas" data-link>${esc(t.clienteNome)}</a>` : '<span class="muted">—</span>'}</dd>
            <dt>Processo / serviço</dt><dd>${t.processoId ? `<a href="#/processos/${t.processoId}" data-link>${esc(t.processoNumero)}</a>` : '<span class="muted">—</span>'}</dd>
            ${datas.map(([k, v]) => `<dt>${k}</dt><dd>${v || '<span class="muted">—</span>'}</dd>`).join('')}
            <dt>Criada</dt><dd>${fmtData(t.criadaEm.slice(0, 10))}${t.criadoPorNome ? ` por ${esc(t.criadoPorNome)}` : ''}</dd>
            ${t.concluidaEm ? `<dt>Concluída</dt><dd>${fmtData(t.concluidaEm.slice(0, 10))}</dd>` : ''}
          </dl>
          <div class="td-acoes">
            <button type="button" class="btn" data-editar>Editar</button>
            ${d.podeExcluir ? '<button type="button" class="btn btn-perigo" data-excluir>Excluir</button>' : ''}
          </div>
        </aside>
      </div>`;

    desenharChat(true);
    ligar();
  }

  function desenharChat(rolar) {
    const chat = raiz.querySelector('[data-chat]');
    const noFim = chat.scrollTop + chat.clientHeight >= chat.scrollHeight - 30;
    chat.innerHTML = d.comentarios.length ? d.comentarios.map((c, i) => {
      const anterior = d.comentarios[i - 1];
      const mesmoAutor = anterior && anterior.autorId === c.autorId && anterior.criadoEm.slice(0, 10) === c.criadoEm.slice(0, 10);
      const novoDia = !anterior || anterior.criadoEm.slice(0, 10) !== c.criadoEm.slice(0, 10);
      return `${novoDia ? `<div class="chat-dia">${c.criadoEm.slice(0, 10) === hojeISO() ? 'Hoje' : fmtData(c.criadoEm.slice(0, 10))}</div>` : ''}
        <div class="msg ${c.meu ? 'minha' : ''} ${mesmoAutor && !novoDia ? 'seguida' : ''}">
          ${c.meu ? '' : `<span class="msg-avatar">${esc(iniciais(c.autorNome))}</span>`}
          <div class="msg-balao">
            ${c.meu || (mesmoAutor && !novoDia) ? '' : `<span class="msg-autor">${esc(c.autorNome)}</span>`}
            <span class="msg-texto">${esc(c.texto)}</span>
            <span class="msg-hora">${fmtHora(c.criadoEm)}${c.meu ? ` · <button type="button" class="link-apagar" data-msg-excluir="${c.id}">apagar</button>` : ''}</span>
          </div>
        </div>`;
    }).join('') : '<p class="vazio chat-vazio">Nenhum comentário ainda. Use este espaço para combinar o andamento com os envolvidos.</p>';
    if (rolar || noFim) chat.scrollTop = chat.scrollHeight;
    chat.querySelectorAll('[data-msg-excluir]').forEach((b) => b.addEventListener('click', async () => {
      await api.del(`/api/tarefas/${id}/comentarios/${b.dataset.msgExcluir}`);
      d.comentarios = d.comentarios.filter((c) => c.id !== Number(b.dataset.msgExcluir));
      mudou = true;
      desenharChat(false);
    }));
  }

  function ligar() {
    const t = d.tarefa;
    raiz.querySelector('[data-fechar-det]').addEventListener('click', fechar);
    raiz.querySelectorAll('[data-link]').forEach((a) => a.addEventListener('click', () => fechar()));

    raiz.querySelectorAll('[data-status]').forEach((b) => b.addEventListener('click', async () => {
      if (b.dataset.status === t.status) return;
      await api.patch(`/api/tarefas/${id}/status`, { status: b.dataset.status });
      await recarregar();
    }));

    // Subtarefas
    raiz.querySelectorAll('[data-sub]').forEach((c) => c.addEventListener('change', async () => {
      await api.patch(`/api/tarefas/${id}/subtarefas/${c.dataset.sub}`, { concluida: c.checked });
      await recarregar();
    }));
    raiz.querySelectorAll('[data-sub-excluir]').forEach((b) => b.addEventListener('click', async () => {
      await api.del(`/api/tarefas/${id}/subtarefas/${b.dataset.subExcluir}`);
      await recarregar();
    }));
    const subForm = raiz.querySelector('[data-sub-nova]');
    subForm.addEventListener('submit', async (ev) => {
      ev.preventDefault();
      const input = subForm.querySelector('input');
      if (!input.value.trim()) return;
      await api.post(`/api/tarefas/${id}/subtarefas`, { titulo: input.value });
      await recarregar();
      raiz.querySelector('[data-sub-nova] input').focus();
    });

    // Arquivos
    const inputArq = raiz.querySelector('[data-anexo]');
    inputArq.addEventListener('change', async () => {
      const status = raiz.querySelector('[data-anexo-status]');
      const arquivos = [...inputArq.files];
      const erros = [];
      for (const [i, arq] of arquivos.entries()) {
        status.textContent = `Enviando ${i + 1} de ${arquivos.length}…`;
        try { await api.enviarArquivo(`/api/tarefas/${id}/anexos`, arq); } catch (e) { erros.push(`${arq.name}: ${e.message}`); }
      }
      await recarregar();
      if (erros.length) raiz.querySelector('[data-anexo-status]').textContent = erros.join(' · ');
    });
    raiz.querySelectorAll('[data-anexo-excluir]').forEach((b) => b.addEventListener('click', () => {
      const a = d.anexos.find((x) => x.id === Number(b.dataset.anexoExcluir));
      excluir({ titulo: 'Excluir arquivo', texto: `Excluir <strong>${esc(a.nome)}</strong>?`,
        url: `/api/tarefas/${id}/anexos/${a.id}`, depois: recarregar });
    }));

    // Chat: Enter envia, Shift+Enter quebra linha
    const chatForm = raiz.querySelector('[data-chat-form]');
    const caixa = chatForm.querySelector('textarea');
    const enviar = async () => {
      const texto = caixa.value.trim();
      if (!texto) return;
      caixa.disabled = true;
      try {
        const nova = await api.post(`/api/tarefas/${id}/comentarios`, { texto });
        d.comentarios.push(nova);
        caixa.value = '';
        mudou = true;
        desenharChat(true);
      } catch (e) { aviso('Mensagem não enviada', e.message); }
      caixa.disabled = false;
      caixa.focus();
    };
    chatForm.addEventListener('submit', (ev) => { ev.preventDefault(); enviar(); });
    caixa.addEventListener('keydown', (ev) => { if (ev.key === 'Enter' && !ev.shiftKey) { ev.preventDefault(); enviar(); } });

    raiz.querySelector('[data-editar]').addEventListener('click', () => formularioTarefa({
      tarefa: t, aoSalvar: async () => { await recarregar(); },
    }));
    raiz.querySelector('[data-excluir]')?.addEventListener('click', () => excluir({
      titulo: 'Excluir tarefa', url: `/api/tarefas/${id}`, depois: () => { mudou = true; fechar(); },
      texto: `Excluir <strong>${esc(t.titulo)}</strong> com suas subtarefas, comentários e arquivos?`,
    }));
  }

  desenhar();

  // Novas mensagens de outros colaboradores aparecem sozinhas (a cada 10 s)
  intervalo = setInterval(async () => {
    if (!el.isConnected) { clearInterval(intervalo); return; }
    if (raiz.querySelector('[data-chat-form] textarea') === document.activeElement && raiz.querySelector('[data-chat-form] textarea').value) return;
    try {
      const lista = await api.get(`/api/tarefas/${id}/comentarios`);
      if (lista.length !== d.comentarios.length || lista.at(-1)?.id !== d.comentarios.at(-1)?.id) {
        d.comentarios = lista;
        desenharChat(false);
      }
    } catch { /* sem conexao: tenta de novo no proximo ciclo */ }
  }, 10000);
}

function pessoa(n) {
  return `<span class="pessoa"><span class="msg-avatar mini">${esc(iniciais(n))}</span>${esc(n)}</span>`;
}

function rel(iso) {
  const dias = diasAte(iso);
  if (dias === 0) return 'hoje';
  if (dias === 1) return 'amanhã';
  if (dias === -1) return 'ontem';
  return dias > 0 ? `em ${dias} dias` : `há ${-dias} dias`;
}
