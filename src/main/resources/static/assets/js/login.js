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

function trocarAba(aba) {
  document.querySelectorAll('.aba').forEach((b) => b.classList.toggle('ativa', b.dataset.aba === aba));
  formEntrar.hidden = aba !== 'entrar';
  formCadastro.hidden = aba !== 'cadastro';
  document.getElementById('login-titulo').textContent = aba === 'entrar' ? 'Bem-vindo' : 'Criar conta';
  document.getElementById('login-subtitulo').textContent = aba === 'entrar'
    ? 'Entre com seu e-mail e senha.'
    : 'Preencha seus dados para solicitar acesso.';
  mostrar('');
}
document.querySelectorAll('.aba').forEach((b) => b.addEventListener('click', () => trocarAba(b.dataset.aba)));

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
