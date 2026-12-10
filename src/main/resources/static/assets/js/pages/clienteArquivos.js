// Aba "Arquivos" da ficha do cliente: envio (clique ou arrastar), lista, abrir/baixar e excluir.
import { api, MAX_MB } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, fmtData, fmtTamanho } from '../util.js';
import { excluir } from '../modal.js';
import { recarregarCliente, opcoesProcessos } from './cliente.js';
import { escolherEGerar } from './biblioteca.js';


export async function renderArquivos(painel, ctx) {
  const lista = await api.get(`/api/clientes/${ctx.id}/anexos`);
  const base = `/api/clientes/${ctx.id}/anexos`;

  painel.innerHTML = `
    <div class="aba-barra">
      <p class="muted">Documentos do cliente. Gere procurações, contratos e declarações já preenchidos a partir da Biblioteca.</p>
      <button class="btn btn-primario" data-gerar-doc>${ICONE.mais}Gerar documento</button>
    </div>
    <section class="card envio">
      <label class="zona-envio" tabindex="0">
        <input type="file" multiple hidden>
        ${ICONE.nuvem}
        <span><strong>Clique para escolher</strong> ou arraste arquivos aqui</span>
        <span class="muted pequeno">Documentos pessoais, procurações, contratos, provas… até ${MAX_MB} MB por arquivo</span>
      </label>
      <div class="envio-opcoes form">
        <label><span>Descrição <span class="opcional">(opcional, vale para os próximos envios)</span></span><input type="text" name="descricao" maxlength="250" placeholder="Ex.: Procuração assinada"></label>
        <label><span>Processo <span class="opcional">(opcional)</span></span><select name="processoId">${opcoesProcessos(null)}</select></label>
      </div>
      <div id="envio-status"></div>
    </section>
    <section class="card">
      ${lista.length ? `<ul class="lista arquivos">${lista.map((a) => `
        <li>
          <span class="arquivo-ext">${esc(extensao(a.nome))}</span>
          <div class="arquivo-info">
            <a class="principal" href="${base}/${a.id}/arquivo" target="_blank" rel="noopener">${esc(a.nome)}</a>
            <div class="sub">${[a.descricao && esc(a.descricao), fmtTamanho(a.tamanho), fmtData(a.enviadoEm.slice(0, 10)),
              a.enviadoPorNome && 'por ' + esc(a.enviadoPorNome),
              a.processoNumero && `Proc. <a href="#/processos/${a.processoId}">${esc(a.processoNumero)}</a>`].filter(Boolean).join(' · ')}</div>
          </div>
          <span class="direita lt-acoes visivel">
            ${a.visualizavel ? `<a class="btn btn-icone" href="${base}/${a.id}/arquivo" target="_blank" rel="noopener" title="Abrir" aria-label="Abrir">${ICONE.abrir}</a>` : ''}
            <a class="btn btn-icone" href="${base}/${a.id}/arquivo?baixar=true" title="Baixar" aria-label="Baixar">${ICONE.baixar}</a>
            <button class="btn btn-icone btn-perigo" data-excluir="${a.id}" title="Excluir" aria-label="Excluir">${ICONE.lixo}</button>
          </span>
        </li>`).join('')}</ul>`
        : '<p class="vazio">Nenhum arquivo enviado para este cliente.</p>'}
    </section>`;

  const zona = painel.querySelector('.zona-envio');
  const input = zona.querySelector('input[type=file]');
  const status = painel.querySelector('#envio-status');
  const recarregar = async () => { await recarregarCliente(); await renderArquivos(painel, ctx); };
  painel.querySelector('[data-gerar-doc]').addEventListener('click', () =>
    escolherEGerar({ cliente: { id: ctx.cliente.id, nome: ctx.cliente.nome }, aoGerar: recarregar }));

  async function enviar(arquivos) {
    if (!arquivos.length) return;
    const campos = {
      descricao: painel.querySelector('[name=descricao]').value.trim(),
      processoId: painel.querySelector('[name=processoId]').value,
    };
    const erros = [];
    for (const [i, arq] of arquivos.entries()) {
      status.innerHTML = `<p class="muted pequeno">Enviando ${i + 1} de ${arquivos.length}: ${esc(arq.name)}…</p>`;
      try { await api.enviarArquivo(base, arq, campos); } catch (e) { erros.push(`${arq.name}: ${e.message}`); }
    }
    await recarregar();
    if (erros.length) painel.querySelector('#envio-status').innerHTML = `<div class="erro">${erros.map(esc).join('<br>')}</div>`;
  }

  input.addEventListener('change', () => enviar([...input.files]));
  zona.addEventListener('keydown', (ev) => { if (ev.key === 'Enter' || ev.key === ' ') { ev.preventDefault(); input.click(); } });
  zona.addEventListener('dragover', (ev) => { ev.preventDefault(); zona.classList.add('arrastando'); });
  zona.addEventListener('dragleave', () => zona.classList.remove('arrastando'));
  zona.addEventListener('drop', (ev) => {
    ev.preventDefault();
    zona.classList.remove('arrastando');
    enviar([...ev.dataTransfer.files]);
  });

  painel.querySelectorAll('[data-excluir]').forEach((b) => b.addEventListener('click', () => {
    const a = lista.find((x) => x.id === Number(b.dataset.excluir));
    excluir({ titulo: 'Excluir arquivo', texto: `Excluir <strong>${esc(a.nome)}</strong>? O arquivo será apagado do servidor.`,
      url: `${base}/${a.id}`, depois: recarregar });
  }));
}

function extensao(nome) {
  const i = nome.lastIndexOf('.');
  return i > 0 && nome.length - i <= 6 ? nome.slice(i + 1).toUpperCase() : 'ARQ';
}
