import { api } from '../api.js';
import { ICONE } from '../icones.js';
import { esc, iniciais, mascaraCpf, mascaraTelefone, UFS } from '../util.js';
import { usuarioAtual, atualizarPendentes } from '../app.js';
import { abrirModal, aoEnviar, aviso, confirmar, excluir } from '../modal.js';

/**
 * Colaboradores do escritorio.
 * Todos veem os colaboradores ativos; o gestor tambem ve os cadastros pendentes, o CPF
 * e pode aprovar, editar, excluir, desativar e definir gestores.
 */
export async function renderColaboradores(el) {
  const gestor = usuarioAtual.gestor;
  const [lista, email] = await Promise.all([
    api.get(gestor ? '/api/usuarios' : '/api/colaboradores'),
    gestor ? api.get('/api/usuarios/email-teste').catch(() => null) : null,
  ]);

  const inativos = lista.filter((u) => !u.ativo);
  const advogados = lista.filter((u) => u.ativo && u.perfil === 'ADVOGADO');
  const administrativo = lista.filter((u) => u.ativo && u.perfil === 'ADMIN');

  el.innerHTML = `
    <div id="colab-erro"></div>
    ${email ? faixaEmail(email) : ''}
    ${gestor && inativos.length ? secao('Aguardando aprovação ou desativados', inativos) : ''}
    ${secao('Advogados', advogados, 'Nenhum advogado cadastrado.')}
    ${secao('Administrativo', administrativo, 'Nenhum colaborador administrativo cadastrado.')}`;

  const recarregar = async () => { await renderColaboradores(el); atualizarPendentes(); };
  const mostrarErro = (msg) => { el.querySelector('#colab-erro').innerHTML = `<div class="erro">${esc(msg)}</div>`; };

  el.querySelector('[data-email-teste]')?.addEventListener('click', async (ev) => {
    const btn = ev.currentTarget;
    btn.disabled = true;
    btn.textContent = 'Enviando…';
    try {
      const r = await api.post('/api/usuarios/email-teste', {});
      aviso('E-mail enviado', r.mensagem);
    } catch (e) {
      aviso('O e-mail não foi enviado', e.message);
    } finally {
      btn.disabled = false;
      btn.textContent = 'Enviar e-mail de teste';
    }
  });

  el.querySelectorAll('button[data-acao]').forEach((btn) => btn.addEventListener('click', async () => {
    const u = lista.find((x) => x.id === Number(btn.dataset.id));
    try {
      switch (btn.dataset.acao) {
        case 'editar': editar(u, recarregar); return;
        case 'excluir':
          excluir({ titulo: 'Excluir colaborador', url: `/api/usuarios/${u.id}`, depois: recarregar,
            texto: `Tem certeza que deseja excluir <strong>${esc(u.nome)}</strong>? Esta ação não pode ser desfeita.` });
          return;
        case 'aprovar': await api.put(`/api/usuarios/${u.id}`, { ativo: true }); break;
        case 'dar-gestor': await api.put(`/api/usuarios/${u.id}`, { gestor: true }); break;
        case 'tirar-gestor': await api.put(`/api/usuarios/${u.id}`, { gestor: false }); break;
        case 'desativar':
          if (!await confirmar({
            titulo: 'Desativar colaborador',
            texto: `${esc(u.nome)} perderá o acesso ao sistema, mas o histórico será mantido.`,
            botao: 'Desativar', perigo: true,
          })) return;
          await api.put(`/api/usuarios/${u.id}`, { ativo: false });
          break;
      }
      await recarregar();
    } catch (e) {
      mostrarErro(e.message);
    }
  }));
}

/** Situacao do envio de e-mails (so gestor): usado pelo "Esqueci minha senha". */
function faixaEmail({ configurado, remetente }) {
  const texto = configurado
    ? `Envio de e-mails configurado${remetente ? ` · remetente <strong>${esc(remetente)}</strong>` : ''}.`
    : 'Envio de e-mails ainda não configurado: rode o <strong>configurar-email.ps1</strong> na pasta do sistema e reinicie.';
  return `<section class="secao faixa-email">
    <p class="muted">${texto}</p>
    ${configurado ? '<button class="btn btn-peq" data-email-teste>Enviar e-mail de teste</button>' : ''}
  </section>`;
}

function secao(titulo, lista, vazio = '') {
  return `<section class="secao">
    <h3 class="secao-titulo">${esc(titulo)} · ${lista.length}</h3>
    ${lista.length ? `<div class="colabs">${lista.map(cartao).join('')}</div>` : `<p class="vazio">${esc(vazio)}</p>`}
  </section>`;
}

function cartao(u) {
  const funcao = (u.perfil === 'ADVOGADO' ? 'Advogado(a)' : 'Administrativo') + (u.gestor ? ' · Gestor' : '');
  const linhas = [
    u.oab ? ['OAB', esc(u.oab)] : null,
    u.perfil === 'ADMIN' && u.uf ? ['Estado', esc(u.uf)] : null,
    u.cpf ? ['CPF', esc(mascaraCpf(u.cpf))] : null,
    ['E-mail', `<a href="mailto:${esc(u.email)}">${esc(u.email)}</a>`],
    u.telefone ? ['Telefone', `<a href="tel:+55${esc(u.telefone)}">${esc(mascaraTelefone(u.telefone))}</a>`] : null,
  ].filter(Boolean);

  return `<article class="colab ${u.ativo ? '' : 'pendente'}">
    <div class="colab-topo">
      <div class="avatar">${esc(iniciais(u.nome))}</div>
      <div>
        <div class="colab-nome">${esc(u.nome)}</div>
        <div class="colab-funcao">${funcao}</div>
      </div>
    </div>
    <dl>${linhas.map(([k, v]) => `<dt>${k}</dt><dd>${v}</dd>`).join('')}</dl>
    ${acoes(u)}
  </article>`;
}

function acoes(u) {
  if (!usuarioAtual.gestor) return '';
  const eu = u.id === usuarioAtual.id;
  const btn = (acao, conteudo, classe = '', titulo = '') =>
    `<button class="btn btn-peq ${classe}" data-id="${u.id}" data-acao="${acao}" ${titulo ? `title="${titulo}" aria-label="${titulo}"` : ''}>${conteudo}</button>`;

  // Editar e excluir ficam sempre a direita; a propria conta pode ser editada, mas nao excluida
  const direita = `<span class="direita">
    ${btn('editar', ICONE.editar, 'btn-icone', 'Editar')}
    ${eu ? '' : btn('excluir', ICONE.lixo, 'btn-icone btn-perigo', 'Excluir')}
  </span>`;

  let esquerda;
  if (eu) esquerda = '<span class="muted pequeno">Você</span>';
  else if (!u.ativo) esquerda = btn('aprovar', 'Aprovar acesso', 'btn-primario');
  else esquerda = btn(u.gestor ? 'tirar-gestor' : 'dar-gestor', u.gestor ? 'Remover gestor' : 'Tornar gestor')
    + btn('desativar', 'Desativar', 'btn-perigo');

  return `<div class="colab-acoes">${esquerda}${direita}</div>`;
}

// ---------- Editar ----------
function editar(u, recarregar) {
  const eu = u.id === usuarioAtual.id;
  const { el, fechar, erro } = abrirModal(`
    <h2>Editar colaborador</h2>
    <p class="subtitulo">${esc(u.nome)}</p>
    <div id="modal-erro"></div>
    <form class="form" novalidate>
      <div class="funcoes">
        <label class="funcao"><input type="radio" name="perfil" value="ADVOGADO" ${u.perfil === 'ADVOGADO' ? 'checked' : ''}>Advogado(a)</label>
        <label class="funcao"><input type="radio" name="perfil" value="ADMIN" ${u.perfil === 'ADMIN' ? 'checked' : ''}>Administrativo</label>
      </div>
      <label>Nome completo <input type="text" name="nome" value="${esc(u.nome)}"></label>
      <label data-so="ADMIN">CPF <input type="text" name="cpf" inputmode="numeric" maxlength="14" value="${esc(mascaraCpf(u.cpf ?? ''))}"></label>
      <div class="linha-uf">
        <label><span data-rotulo="uf"></span>
          <select name="uf"><option value="" disabled>UF</option>
            ${UFS.map((uf) => `<option ${uf === u.uf ? 'selected' : ''}>${uf}</option>`).join('')}
          </select>
        </label>
        <label><span data-rotulo="oab"></span><input type="text" name="oabNumero" maxlength="15" value="${esc(u.oabNumero ?? '')}"></label>
      </div>
      <div class="linha-2">
        <label>E-mail <input type="email" name="email" value="${esc(u.email)}"></label>
        <label>Telefone <input type="tel" name="telefone" maxlength="15" value="${esc(mascaraTelefone(u.telefone ?? ''))}"></label>
      </div>
      <label><span>Nova senha <span class="opcional">(deixe em branco para manter)</span></span>
        <input type="password" name="novaSenha" autocomplete="new-password" minlength="8">
      </label>
      <div class="modal-rodape">
        <button type="button" class="btn" data-fechar>Cancelar</button>
        <button type="submit" class="btn btn-primario">Salvar alterações</button>
      </div>
    </form>`);

  const form = el.querySelector('form');
  const f = form.elements;

  const aplicarPerfil = () => {
    const advogado = f.perfil.value === 'ADVOGADO';
    form.querySelectorAll('[data-so]').forEach((x) => { x.hidden = x.dataset.so !== f.perfil.value; });
    form.querySelector('[data-rotulo=uf]').textContent = advogado ? 'OAB · Estado' : 'Estado';
    form.querySelector('[data-rotulo=oab]').innerHTML = advogado ? 'OAB · Número' : 'OAB <span class="opcional">(se for advogado)</span>';
  };
  form.querySelectorAll('input[name=perfil]').forEach((r) => r.addEventListener('change', aplicarPerfil));
  aplicarPerfil();
  f.cpf.addEventListener('input', () => { f.cpf.value = mascaraCpf(f.cpf.value); });
  f.telefone.addEventListener('input', () => { f.telefone.value = mascaraTelefone(f.telefone.value); });

  aoEnviar(form, erro, async () => {
    const dados = {
      perfil: f.perfil.value,
      nome: f.nome.value,
      cpf: f.perfil.value === 'ADMIN' ? f.cpf.value : null,
      uf: f.uf.value,
      oabNumero: f.oabNumero.value || null,
      email: f.email.value,
      telefone: f.telefone.value,
      novaSenha: f.novaSenha.value || null,
    };
    await api.put(`/api/usuarios/${u.id}/dados`, dados);
    fechar();
    // Mudar o proprio e-mail ou funcao encerra a sessao (por seguranca): avisa e volta ao login
    if (eu && (dados.email.trim().toLowerCase() !== u.email || dados.perfil !== u.perfil)) {
      alert('Seus dados de acesso mudaram. Entre novamente.');
      location.href = '/login.html';
      return;
    }
    if (eu) { location.reload(); return; } // atualiza o nome no menu lateral
    await recarregar();
  });
}
