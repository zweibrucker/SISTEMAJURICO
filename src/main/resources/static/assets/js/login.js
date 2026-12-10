import { api } from './api.js';
import { UFS, mascaraCpf, mascaraTelefone } from './util.js';

const formEntrar = document.getElementById('form-entrar');
const formCadastro = document.getElementById('form-cadastro');
const msg = document.getElementById('mensagem');
const f = formCadastro.elements;

function mostrar(texto, tipo = 'erro') {
  msg.textContent = texto;
  msg.className = 'mensagem ' + tipo;
  msg.hidden = !texto;
}

const formEsqueci = document.getElementById('form-esqueci');
const formRedefinir = document.getElementById('form-redefinir');
const TELAS = {
  entrar: ['Bem-vindo', 'Entre com seu e-mail e senha.'],
  cadastro: ['Criar conta', 'Preencha seus dados para solicitar acesso.'],
  esqueci: ['Esqueci minha senha', 'Informe seu e-mail. Enviaremos um link para você criar uma senha nova.'],
  redefinir: ['Senha nova', 'Crie uma senha com pelo menos 8 caracteres.'],
};

function trocarAba(aba) {
  document.querySelectorAll('.aba').forEach((b) => b.classList.toggle('ativa', b.dataset.aba === aba));
  document.querySelector('.abas').hidden = aba === 'esqueci' || aba === 'redefinir';
  formEntrar.hidden = aba !== 'entrar';
  formCadastro.hidden = aba !== 'cadastro';
  formEsqueci.hidden = aba !== 'esqueci';
  formRedefinir.hidden = aba !== 'redefinir';
  document.getElementById('login-titulo').textContent = TELAS[aba][0];
  document.getElementById('login-subtitulo').textContent = TELAS[aba][1];
  mostrar('');
}
document.querySelectorAll('.aba').forEach((b) => b.addEventListener('click', () => trocarAba(b.dataset.aba)));

// ----- Esqueci minha senha -----
const codigoRedefinir = new URLSearchParams(location.search).get('redefinir');

function voltarParaEntrar() {
  if (codigoRedefinir) history.replaceState(null, '', '/login.html');
  trocarAba('entrar');
}
document.querySelectorAll('[data-voltar]').forEach((b) => b.addEventListener('click', voltarParaEntrar));
document.getElementById('btn-esqueci').addEventListener('click', () => {
  trocarAba('esqueci');
  formEsqueci.elements.email.value = formEntrar.elements.email.value;
  formEsqueci.elements.email.focus();
});

formEsqueci.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  const email = formEsqueci.elements.email;
  if (!email.value || !email.checkValidity()) { mostrar('Informe um e-mail válido.'); return; }
  const botao = formEsqueci.querySelector('[type=submit]');
  botao.disabled = true;
  try {
    const r = await api.post('/api/auth/senha/esqueci', { email: email.value });
    mostrar(r.mensagem, 'sucesso');
  } catch (e) {
    mostrar(e.message);
  } finally {
    botao.disabled = false;
  }
});

formRedefinir.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  const r = formRedefinir.elements;
  if (r.senha.value.length < 8) { mostrar('A senha precisa ter pelo menos 8 caracteres.'); return; }
  if (r.senha.value !== r.confirmar.value) { mostrar('As senhas não conferem.'); return; }
  const botao = formRedefinir.querySelector('[type=submit]');
  botao.disabled = true;
  try {
    const resp = await api.post('/api/auth/senha/redefinir', { codigo: codigoRedefinir, senha: r.senha.value });
    formRedefinir.reset();
    voltarParaEntrar();
    formEntrar.elements.email.value = resp.email;
    formEntrar.elements.senha.focus();
    mostrar(resp.mensagem, 'sucesso');
  } catch (e) {
    mostrar(e.message);
  } finally {
    botao.disabled = false;
  }
});

if (codigoRedefinir) {
  trocarAba('redefinir');
  api.get(`/api/auth/senha/link/${encodeURIComponent(codigoRedefinir)}`).then((r) => {
    if (r.valido) {
      document.getElementById('login-subtitulo').textContent = `Crie uma senha nova para ${r.email} (pelo menos 8 caracteres).`;
      formRedefinir.elements.senha.focus();
    } else {
      formRedefinir.querySelector('[type=submit]').disabled = true;
      mostrar('Este link não vale mais (já foi usado ou passou de 30 minutos). Peça um novo em "Esqueci minha senha".');
    }
  }).catch((e) => mostrar(e.message));
}

// ----- Campos que mudam conforme a funcao -----
f.uf.innerHTML = '<option value="" disabled selected>UF</option>' + UFS.map((uf) => `<option>${uf}</option>`).join('');

function aplicarPerfil() {
  const perfil = f.perfil.value;
  const advogado = perfil === 'ADVOGADO';
  formCadastro.querySelectorAll('[data-so]').forEach((el) => { el.hidden = el.dataset.so !== perfil; });
  document.getElementById('rotulo-uf').textContent = advogado ? 'OAB · Estado' : 'Estado';
  document.getElementById('rotulo-oab').innerHTML = advogado
    ? 'OAB · Número'
    : 'OAB <span class="opcional">(se for advogado)</span>';
}
formCadastro.querySelectorAll('input[name=perfil]').forEach((r) => r.addEventListener('change', aplicarPerfil));
aplicarPerfil();

f.cpf.addEventListener('input', () => { f.cpf.value = mascaraCpf(f.cpf.value); });
f.telefone.addEventListener('input', () => { f.telefone.value = mascaraTelefone(f.telefone.value); });

// ----- Envio -----
async function entrar(email, senha) {
  await api.postForm('/api/auth/login', { email, senha });
  location.href = '/';
}

formEntrar.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  const botao = formEntrar.querySelector('button');
  botao.disabled = true;
  try {
    await entrar(formEntrar.elements.email.value, formEntrar.elements.senha.value);
  } catch (e) {
    mostrar(e.message);
    botao.disabled = false;
  }
});

function validar() {
  const advogado = f.perfil.value === 'ADVOGADO';
  if (!f.nome.value.trim()) return 'Informe o nome completo.';
  if (!advogado && f.cpf.value.replace(/\D/g, '').length !== 11) return 'Informe o CPF completo.';
  if (!f.uf.value) return advogado ? 'Selecione o estado da OAB.' : 'Selecione o estado.';
  if (advogado && !f.oabNumero.value.trim()) return 'Informe o número da OAB.';
  if (!f.email.checkValidity() || !f.email.value) return 'Informe um e-mail válido.';
  const tel = f.telefone.value.replace(/\D/g, '');
  if (tel.length < 10) return 'Informe o telefone com DDD.';
  if (f.senha.value.length < 8) return 'A senha precisa ter pelo menos 8 caracteres.';
  if (f.senha.value !== f.confirmar.value) return 'As senhas não conferem.';
  return null;
}

formCadastro.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  const problema = validar();
  if (problema) { mostrar(problema); return; }

  const advogado = f.perfil.value === 'ADVOGADO';
  const botao = formCadastro.querySelector('button[type=submit]');
  botao.disabled = true;
  try {
    const r = await api.post('/api/auth/cadastro', {
      perfil: f.perfil.value,
      nome: f.nome.value,
      cpf: advogado ? null : f.cpf.value,
      uf: f.uf.value,
      oabNumero: f.oabNumero.value || null,
      email: f.email.value,
      telefone: f.telefone.value,
      senha: f.senha.value,
    });
    if (r.aprovado) {
      await entrar(f.email.value, f.senha.value); // primeira conta: entra direto
    } else {
      formCadastro.reset();
      aplicarPerfil();
      trocarAba('entrar');
      mostrar(r.mensagem, 'sucesso');
    }
  } catch (e) {
    mostrar(e.message);
  } finally {
    botao.disabled = false;
  }
});
