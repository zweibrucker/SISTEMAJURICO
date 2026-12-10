// Intimacoes: o que saiu no DJEN em nome dos advogados do escritorio (busca pela OAB) e
// situacao do acompanhamento automatico (DJEN + movimentacoes do DataJud).
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, fmtData, fmtDataHora } from '../util.js';
import { usuarioAtual, atualizarBadgeAlertas } from '../app.js';
import { abrirModal, aoEnviar, aviso } from '../modal.js';

const estado = { todas: false, abertas: new Set() };

export async function renderIntimacoes(el) {
  const [status, lista] = await Promise.all([
    api.get('/api/tribunais/status'),
    api.get(`/api/tribunais/intimacoes?todas=${estado.todas}`),
  ]);
  const naoLidas = lista.filter((i) => !i.lida).length;

  el.innerHTML = `
    <div class="pagina-barra">
      <div class="segmentos" role="group" aria-label="Quais intimações">
        <button type="button" class="segmento ${estado.todas ? '' : 'ativo'}" data-todas="0">Não lidas</button>
        <button type="button" class="segmento ${estado.todas ? 'ativo' : ''}" data-todas="1">Todas</button>
      </div>
      <div class="barra-acoes">
        ${naoLidas ? `<button class="btn" id="btn-todas-lidas">${ICONE.check}Marcar todas como lidas</button>` : ''}
        <button class="btn btn-primario" id="btn-atualizar" ${status.atualizando ? 'disabled' : ''}>${ICONE.nuvem}${status.atualizando ? 'Consultando…' : 'Atualizar agora'}</button>
      </div>
    </div>

    <section class="card trib-status">
      ${linhaStatus('Intimações · DJEN', status.djenUltima, status.djenErro,
        status.advogados.length ? `Buscando pela OAB de ${status.advogados.map(esc).join(', ')}.`
          : 'Nenhum advogado ativo com OAB cadastrada: informe a OAB e a UF em Colaboradores.')}
      ${linhaStatus('Movimentações · DataJud (CNJ)', status.datajudUltima, status.datajudErro,
        'Andamentos dos processos ativos, consultados pelo número CNJ. Aparecem na página de cada processo.',
        usuarioAtual.gestor ? `<button class="btn btn-peq" id="btn-chave">${ICONE.chaves}Chave de acesso</button>` : '')}
      <p class="nota sem-margem">Consulta automática todos os dias às 7h e às 13h. O que chega e ainda não foi lido aparece em Alertas.</p>
    </section>

    <section class="card espaco-topo">
      ${lista.length ? `<ul class="intimacoes">${lista.map(itemIntimacao).join('')}</ul>`
        : `<p class="vazio">${estado.todas ? 'Nenhuma intimação recebida ainda.' : 'Nenhuma intimação nova. Tudo lido.'}</p>`}
    </section>`;

  const recarregar = () => renderIntimacoes(el);
  el.querySelectorAll('[data-todas]').forEach((b) => b.addEventListener('click', () => {
    estado.todas = b.dataset.todas === '1';
    recarregar();
  }));
  el.querySelector('#btn-atualizar').addEventListener('click', (ev) => atualizar(ev.currentTarget, recarregar));
  el.querySelector('#btn-chave')?.addEventListener('click', () => formularioChave(recarregar));
  el.querySelector('#btn-todas-lidas')?.addEventListener('click', async () => {
    await api.post('/api/tribunais/intimacoes/lidas');
    atualizarBadgeAlertas();
    recarregar();
  });

  el.querySelectorAll('[data-intimacao]').forEach((li) => {
    const id = Number(li.dataset.intimacao);
    li.querySelector('[data-expandir]').addEventListener('click', () => {
      if (estado.abertas.has(id)) estado.abertas.delete(id); else estado.abertas.add(id);
      li.classList.toggle('aberta', estado.abertas.has(id));
    });
    li.querySelector('[data-lida]').addEventListener('click', async (ev) => {
      ev.stopPropagation();
      await api.patch(`/api/tribunais/intimacoes/${id}`, { lida: li.dataset.lida !== 'true' });
      atualizarBadgeAlertas();
      recarregar();
    });
  });
}

function linhaStatus(titulo, ultima, erro, texto, acao = '') {
  return `<div class="trib-linha">
    <div>
      <div class="principal">${titulo}</div>
      <div class="sub">${texto}</div>
      ${erro ? `<div class="trib-erro">${esc(erro)}</div>` : ''}
    </div>
    <div class="trib-quando">
      <span class="tag ${erro ? 'warn' : ultima ? 'ok' : ''}">${ultima ? `Consultado em ${fmtDataHora(ultima)}` : 'Ainda não consultado'}</span>
      ${acao}
    </div>
  </div>`;
}

function itemIntimacao(i) {
  const processo = i.processoId
    ? `<a href="#/processos/${i.processoId}">Proc. ${esc(i.numeroProcesso)}</a>${i.clienteNome ? ' · ' + esc(i.clienteNome) : ''}`
    : `${i.numeroProcesso ? `Proc. ${esc(i.numeroProcesso)} · <span class="muted">não cadastrado no sistema</span>` : ''}`;
  const aberta = estado.abertas.has(i.id);
  return `<li class="intimacao ${i.lida ? 'lida' : ''} ${aberta ? 'aberta' : ''}" data-intimacao="${i.id}" data-lida="${i.lida}">
    <button type="button" class="intimacao-cabeca" data-expandir aria-label="Mostrar o texto">
      <span class="intimacao-data">${fmtData(i.data)}</span>
      <span class="intimacao-corpo">
        <span class="principal">${esc(i.tipo || 'Publicação')}${i.lida ? '' : ' <span class="tag warn">Nova</span>'}</span>
        <span class="sub">${[esc(i.tribunal), esc(i.orgao), i.advogadoNome ? 'em nome de ' + esc(i.advogadoNome) : ''].filter(Boolean).join(' · ')}</span>
      </span>
    </button>
    <div class="intimacao-processo sub">${processo}</div>
    <div class="intimacao-texto">${esc(i.texto || 'O diário não trouxe o texto desta comunicação.')}</div>
    <div class="intimacao-acoes">
      ${i.link ? `<a class="btn btn-peq" href="${esc(i.link)}" target="_blank" rel="noopener noreferrer">${ICONE.abrir}Abrir no tribunal</a>` : ''}
      <button type="button" class="btn btn-peq" data-lida>${i.lida ? 'Marcar como não lida' : `${ICONE.check}Marcar como lida`}</button>
    </div>
  </li>`;
}

/** Botao "Atualizar agora": consulta DJEN e DataJud (pode demorar com muitos processos). */
async function atualizar(botao, depois) {
  botao.disabled = true;
  botao.innerHTML = `${ICONE.nuvem}Consultando os tribunais…`;
  try {
    const r = await api.post('/api/tribunais/atualizar');
    const partes = [];
    partes.push(r.novasIntimacoes === 1 ? '1 intimação nova' : `${r.novasIntimacoes} intimações novas`);
    partes.push(r.novasMovimentacoes === 1 ? '1 movimentação nova' : `${r.novasMovimentacoes} movimentações novas`);
    aviso('Consulta concluída', partes.join(' e ') + '.');
  } catch (e) {
    aviso('Não foi possível consultar', e.message);
  }
  atualizarBadgeAlertas();
  await depois();
}

function formularioChave(depois) {
  const { el, fechar, erro } = abrirModal(`
    <h2>Chave de acesso do DataJud</h2>
    <p class="subtitulo">O sistema já busca sozinho a chave pública que o CNJ divulga em datajud-wiki.cnj.jus.br/api-publica/acesso
      sempre que a atual é recusada. Use este campo só se o CNJ informar uma chave por outro meio.
      Copie o texto que vem depois de "APIKey".</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <label>Chave <input type="text" name="chave" maxlength="400" autocomplete="off" spellcheck="false"></label>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">Salvar</button>
      </div>
    </form>`);
  const form = el.querySelector('form');
  form.elements.chave.focus();
  aoEnviar(form, erro, async () => {
    if (!form.elements.chave.value.trim()) return erro('Cole a chave pública do CNJ.');
    await api.put('/api/tribunais/chave', { chave: form.elements.chave.value });
    fechar();
    await depois();
  });
}
