// Funcoes auxiliares de formatacao.

/** Evita que texto digitado pelo usuario vire HTML. */
export function esc(valor) {
  return String(valor ?? '').replace(/[&<>"']/g, (c) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
  }[c]));
}

/** Converte "2026-12-07" ou "2026-12-07T09:30:00" em Date local. */
export function toDate(iso) {
  if (!iso) return null;
  return iso.length === 10 ? new Date(iso + 'T00:00:00') : new Date(iso);
}

/** Date -> "2026-12-07" no fuso local (toISOString usaria UTC e erraria a data a noite). */
export function isoData(d) {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** Data de hoje no fuso local, formato "2026-12-07". */
export const hojeISO = () => isoData(new Date());

/** "2026-12-07" -> "Segunda-feira, 7 de dezembro" */
export function dataPorExtenso(iso, comAno = false) {
  const txt = toDate(iso).toLocaleDateString('pt-BR', {
    weekday: 'long', day: 'numeric', month: 'long', ...(comAno ? { year: 'numeric' } : {}),
  });
  return txt.charAt(0).toUpperCase() + txt.slice(1);
}

export const fmtData =(iso) => iso ? toDate(iso).toLocaleDateString('pt-BR') : '—';
export const fmtHora = (iso) => toDate(iso).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' });

/** "Hoje", "Amanhã" ou "Qua, 09/12". */
export function rotuloDia(iso) {
  const d = toDate(iso);
  const hoje = new Date(); hoje.setHours(0, 0, 0, 0);
  const diff = Math.round((new Date(d).setHours(0, 0, 0, 0) - hoje) / 86400000);
  if (diff === 0) return 'Hoje';
  if (diff === 1) return 'Amanhã';
  const txt = d.toLocaleDateString('pt-BR', { weekday: 'short', day: '2-digit', month: '2-digit' });
  return txt.charAt(0).toUpperCase() + txt.slice(1);
}

/** Etiqueta colorida de prazo a partir dos dias restantes. */
export function tagPrazo(dias) {
  if (dias < 0) return `<span class="tag danger">Vencido há ${-dias} dia${dias === -1 ? '' : 's'}</span>`;
  if (dias === 0) return '<span class="tag danger">Vence hoje</span>';
  if (dias <= 3) return `<span class="tag warn">Em ${dias} dia${dias === 1 ? '' : 's'}</span>`;
  return `<span class="tag">Em ${dias} dias</span>`;
}

export const UFS = ['AC', 'AL', 'AP', 'AM', 'BA', 'CE', 'DF', 'ES', 'GO', 'MA', 'MT', 'MS', 'MG', 'PA',
  'PB', 'PR', 'PE', 'PI', 'RJ', 'RN', 'RS', 'RO', 'RR', 'SC', 'SP', 'SE', 'TO'];

/** 12345678901 -> 123.456.789-01 (aplicada enquanto digita). */
export function mascaraCpf(v) {
  return String(v ?? '').replace(/\D/g, '').slice(0, 11)
    .replace(/(\d{3})(\d)/, '$1.$2')
    .replace(/(\d{3})(\d)/, '$1.$2')
    .replace(/(\d{3})(\d{1,2})$/, '$1-$2');
}

/** 11987654321 -> (11) 98765-4321 ; 1133334444 -> (11) 3333-4444 */
export function mascaraTelefone(v) {
  const d = String(v ?? '').replace(/\D/g, '').slice(0, 11);
  if (d.length <= 2) return d.length ? `(${d}` : '';
  const meio = d.length === 11 ? 5 : 4;
  const corpo = d.slice(2);
  return `(${d.slice(0, 2)}) ${corpo.slice(0, meio)}${corpo.length > meio ? '-' + corpo.slice(meio) : ''}`;
}

/** 12345678000190 -> 12.345.678/0001-90 */
export function mascaraCnpj(v) {
  return String(v ?? '').replace(/\D/g, '').slice(0, 14)
    .replace(/^(\d{2})(\d)/, '$1.$2')
    .replace(/^(\d{2})\.(\d{3})(\d)/, '$1.$2.$3')
    .replace(/\.(\d{3})(\d)/, '.$1/$2')
    .replace(/(\d{4})(\d)/, '$1-$2');
}

/** CPF (PF) ou CNPJ (PJ) formatado. */
export const mascaraDoc = (v, tipo) => (tipo === 'PJ' ? mascaraCnpj(v) : mascaraCpf(v));

/** 01310100 -> 01310-100 */
export function mascaraCep(v) {
  return String(v ?? '').replace(/\D/g, '').slice(0, 8).replace(/(\d{5})(\d)/, '$1-$2');
}

const MOEDA = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
/** 1234.5 -> "R$ 1.234,50" */
export const fmtMoeda = (v) => (v == null || v === '' ? '—' : MOEDA.format(Number(v)));

/** 1234.5 -> "1.234,50" (para preencher campos de valor) */
export const fmtNumero = (v, casas = 2) => (v == null || v === '' ? ''
  : Number(v).toLocaleString('pt-BR', { minimumFractionDigits: casas, maximumFractionDigits: casas }));

/**
 * Le valores digitados no formato brasileiro: "1.234,56", "1234,56", "R$ 10" ou "1234.56".
 * Retorna null se vazio e NaN se invalido.
 */
export function parseMoeda(texto) {
  let s = String(texto ?? '').replace(/R\$|\s|%/g, '');
  if (!s) return null;
  if (s.includes(',')) s = s.replace(/\./g, '').replace(',', '.');
  else if (/^\d{1,3}(\.\d{3})+$/.test(s)) s = s.replace(/\./g, ''); // "1.234" = mil duzentos e trinta e quatro
  return /^-?\d+(\.\d+)?$/.test(s) ? Number(s) : NaN;
}

/** "2026-12-07T14:30:00" -> "07/12/2026 às 14:30" */
export const fmtDataHora = (iso) => (iso ? `${fmtData(iso.slice(0, 10))} às ${fmtHora(iso)}` : '—');

/** 2048 -> "2 KB" */
export function fmtTamanho(bytes) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(1).replace('.', ',')} MB`;
}

/** Dias de hoje ate a data (negativo = passou). */
export function diasAte(iso) {
  const hoje = new Date(); hoje.setHours(0, 0, 0, 0);
  return Math.round((toDate(iso) - hoje) / 86400000);
}

/**
 * Etiqueta do prazo mais critico de uma tarefa (fatal tem prioridade sobre o prazo final).
 * Retorna '' se concluida ou sem prazos.
 */
export function tagPrazoTarefa(t) {
  if (t.status === 'CONCLUIDA') return '';
  if (t.prazoFatal) {
    const d = diasAte(t.prazoFatal);
    if (d < 0) return `<span class="tag fatal">Prazo fatal vencido</span>`;
    if (d === 0) return `<span class="tag fatal">Fatal hoje</span>`;
    if (d <= 3) return `<span class="tag fatal">Fatal em ${d} dia${d > 1 ? 's' : ''}</span>`;
  }
  if (t.prazo) {
    const d = diasAte(t.prazo);
    if (d < 0) return `<span class="tag danger">Atrasada ${-d} dia${d === -1 ? '' : 's'}</span>`;
    if (d === 0) return '<span class="tag warn">Vence hoje</span>';
    if (d <= 2) return `<span class="tag warn">Vence em ${d} dia${d > 1 ? 's' : ''}</span>`;
  }
  return '';
}

/** "Ana Paula Ribeiro" -> "AR" */
export function iniciais(nomeCompleto) {
  const partes = String(nomeCompleto ?? '').trim().split(/\s+/);
  return ((partes[0]?.[0] ?? '') + (partes.length > 1 ? partes.at(-1)[0] : '')).toUpperCase();
}

const NOMES = {
  AUDIENCIA: 'Audiência', REUNIAO: 'Reunião', PRAZO: 'Prazo', DILIGENCIA: 'Diligência', TAREFA: 'Tarefa', OUTRO: 'Outro',
  PENDENTE: 'Pendente', EM_ANDAMENTO: 'Em processo', CONCLUIDA: 'Concluída',
  ALTA: 'Alta', MEDIA: 'Média', BAIXA: 'Baixa',
  ADVOGADO: 'Advogado(a)', ADMIN: 'Administrativo',
  PF: 'Pessoa física', PJ: 'Pessoa jurídica',
  // Processos
  ATIVO: 'Ativo', SUSPENSO: 'Suspenso', ARQUIVADO: 'Arquivado', ENCERRADO: 'Encerrado',
  AGUARDANDO_CLIENTE: 'Aguardando cliente', CONCLUIDO: 'Concluído', CANCELADO: 'Cancelado',
  // Atendimentos
  PRESENCIAL: 'Presencial', TELEFONE: 'Telefone', WHATSAPP: 'WhatsApp', EMAIL: 'E-mail', VIDEO: 'Videochamada', ANOTACAO: 'Anotação interna',
  // Financeiro
  ENTRADA: 'Entrada', SAIDA: 'Saída',
  HONORARIOS: 'Honorários', ACORDO: 'Acordo', SUCUMBENCIA: 'Sucumbência', CUSTAS: 'Custas processuais',
  PERICIA: 'Perícia', REEMBOLSO: 'Reembolso', REPASSE: 'Repasse ao cliente', OUTROS: 'Outros',
  PAGO: 'Pago', ATRASADO: 'Atrasado',
  // Calculos
  SIMPLES: 'Simples', COMPOSTO: 'Compostos',
};
export const nome = (codigo) => NOMES[codigo] ?? codigo;

// ---------- Processos e servicos ----------
/** Tipos de processo/servico do cliente (mesmos nomes do backend, Processo.Tipo). */
export const TIPOS_SERVICO = {
  JUDICIAL: 'Processo judicial',
  ANALISE: 'Análise jurídica',
  REVISAO: 'Revisão',
  ADMINISTRATIVO: 'Processo administrativo',
  CONSULTORIA: 'Consultoria / extrajudicial',
};
export const STATUS_JUDICIAL = ['ATIVO', 'SUSPENSO', 'ARQUIVADO', 'ENCERRADO'];
export const STATUS_SERVICO = ['ATIVO', 'AGUARDANDO_CLIENTE', 'CONCLUIDO', 'CANCELADO'];
/** Situacoes que ainda pedem trabalho (prazo fica destacado). */
export const emAndamento = (status) => status === 'ATIVO' || status === 'AGUARDANDO_CLIENTE';
/** "Ativo" no processo judicial, "Em andamento" nos servicos. */
export const rotuloStatus = (status, tipo) => (status === 'ATIVO' && tipo && tipo !== 'JUDICIAL' ? 'Em andamento' : nome(status));
