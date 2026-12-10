// Feriados: nacionais e recesso forense (calculados) + feriados locais e suspensoes (cadastrados pelo gestor).
// Sao os dias que a contagem de prazos em dias uteis pula.
import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, fmtData } from '../util.js';
import { usuarioAtual } from '../app.js';
import { abrirModal, aoEnviar, aviso, excluir } from '../modal.js';

let anoAtual = new Date().getFullYear();

const SEMANA = ['dom', 'seg', 'ter', 'qua', 'qui', 'sex', 'sáb'];
const diaSemana = (iso) => SEMANA[new Date(`${iso}T00:00:00`).getDay()];
const periodo = (i) => (i.ate ? `${fmtData(i.data)} a ${fmtData(i.ate)}` : `${fmtData(i.data)} <span class="muted">· ${diaSemana(i.data)}</span>`);

export async function renderFeriados(el) {
  const gestor = usuarioAtual.gestor;
  const dados = await api.get(`/api/feriados?ano=${anoAtual}`);

  el.innerHTML = `
    <div class="pagina-barra">
      <div class="agenda-nav">
        <button class="btn btn-icone" data-ano="-1" title="Ano anterior" aria-label="Ano anterior">${ICONE.voltar}</button>
        <h2>${dados.ano}</h2>
        <button class="btn btn-icone" data-ano="1" title="Próximo ano" aria-label="Próximo ano">${ICONE.seta}</button>
      </div>
      ${gestor ? `<button class="btn btn-primario" id="btn-novo">${ICONE.mais}Feriado local ou suspensão</button>` : ''}
    </div>
    <p class="nota">Estes dias não contam como úteis na sugestão de prazos das tarefas (além de sábados e domingos).
      Cadastre os feriados do seu estado e município e as suspensões de expediente do tribunal.</p>
    <div class="grid-2">
      <section class="card">
        <div class="card-header"><h2>Nacionais e recesso</h2><span class="muted pequeno">calculados pelo sistema</span></div>
        <table><tbody>${dados.automaticos.map((i) => `
          <tr><td class="nowrap">${periodo(i)}</td><td>${esc(i.descricao)}</td></tr>`).join('')}
        </tbody></table>
        <label class="opcao-linha" title="${gestor ? '' : 'Somente o gestor altera'}">
          <input type="checkbox" id="carnaval" ${dados.carnaval ? 'checked' : ''} ${gestor ? '' : 'disabled'}>
          Contar o Carnaval (segunda e terça) como dia sem expediente
        </label>
      </section>
      <section class="card">
        <div class="card-header"><h2>Locais e suspensões</h2><span class="muted pequeno">${dados.locais.length}</span></div>
        ${dados.locais.length ? `<table><tbody>${dados.locais.map((i) => `
          <tr><td class="nowrap">${periodo(i)}</td><td>${esc(i.descricao)}</td>
            <td class="direita-celula">${gestor ? `<button class="btn btn-icone" data-excluir="${i.id}" title="Excluir" aria-label="Excluir">${ICONE.lixo}</button>` : ''}</td></tr>`).join('')}
        </tbody></table>`
          : `<p class="vazio">Nenhum feriado local cadastrado para ${dados.ano}.${gestor ? ' Ex.: aniversário da cidade, padroeiro, data magna do estado, suspensão por falha do sistema do tribunal.' : ''}</p>`}
      </section>
    </div>`;

  const recarregar = () => renderFeriados(el);
  el.querySelectorAll('[data-ano]').forEach((b) => b.addEventListener('click', () => { anoAtual += Number(b.dataset.ano); recarregar(); }));
  el.querySelector('#btn-novo')?.addEventListener('click', () => formulario(recarregar));
  el.querySelector('#carnaval').addEventListener('change', async (ev) => {
    try { await api.put('/api/feriados/carnaval', { contar: ev.target.checked }); await recarregar(); }
    catch (e) { ev.target.checked = !ev.target.checked; aviso('Não foi possível alterar', e.message); }
  });
  el.querySelectorAll('[data-excluir]').forEach((b) => b.addEventListener('click', () => {
    const f = dados.locais.find((x) => x.id === Number(b.dataset.excluir));
    excluir({ titulo: 'Excluir feriado', url: `/api/feriados/${f.id}`, depois: recarregar,
      texto: `Excluir <strong>${esc(f.descricao)}</strong>? Os prazos passam a contar este dia como útil.` });
  }));
}

function formulario(depois) {
  const { el, fechar, erro } = abrirModal(`
    <h2>Feriado local ou suspensão</h2>
    <p class="subtitulo">Para um dia só, deixe "até" em branco.</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <label>Descrição <input type="text" name="descricao" maxlength="200" placeholder="Ex.: Aniversário da cidade · Suspensão do PJe (Portaria 12/2026)"></label>
      <div class="linha-2">
        <label>Data <input type="date" name="data"></label>
        <label><span>Até <span class="opcional">(opcional)</span></span><input type="date" name="ate"></label>
      </div>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">Adicionar</button>
      </div>
    </form>`);
  const form = el.querySelector('form');
  const f = form.elements;
  f.descricao.focus();
  aoEnviar(form, erro, async () => {
    await api.post('/api/feriados', { descricao: f.descricao.value, data: f.data.value || null, ate: f.ate.value || null });
    if (f.data.value) anoAtual = Number(f.data.value.slice(0, 4));
    fechar();
    await depois();
  });
}
