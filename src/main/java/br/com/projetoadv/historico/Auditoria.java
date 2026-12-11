package br.com.projetoadv.historico;

import br.com.projetoadv.model.*;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManagerFactory;
import lombok.RequiredArgsConstructor;
import org.hibernate.collection.spi.PersistentCollection;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.*;
import org.hibernate.persister.entity.EntityPersister;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Grava no historico toda criacao, alteracao e exclusao dos registros importantes.
 *
 * Fica "escutando" o Hibernate: nao e preciso lembrar de registrar nada nos controllers.
 * A gravacao usa a mesma transacao da alteracao (se a alteracao for desfeita, o registro tambem e).
 */
@RequiredArgsConstructor
@Component
public class Auditoria implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener {

    /** O que registrar de cada tipo de registro. clienteId/processoId permitem ver o historico na ficha. */
    record Alvo(String entidade, String descricao, Long clienteId, Long processoId) {}

    /** Campos que mudam sozinhos ou nao interessam no historico. */
    private static final Set<String> IGNORADOS = Set.of("criadoEm", "criadaEm", "atualizadoEm", "enviadoEm",
            "concluidaEm", "nomeArmazenado", "tamanho", "tipoConteudo", "criadoPor", "enviadoPor", "autor",
            "anteriorNomeOriginal", "anteriorNomeArmazenado", "anteriorTipoConteudo", "anteriorTamanho", "anteriorEm", "contrato");

    /** Nomes dos campos como aparecem para o usuario (o resto e gerado a partir do nome do campo). */
    private static final Map<String, String> ROTULOS = Map.ofEntries(
            Map.entry("descricao", "descrição"), Map.entry("observacoes", "observações"), Map.entry("numero", "número"),
            Map.entry("valorCausa", "valor da causa"), Map.entry("parteContraria", "parte contrária"),
            Map.entry("posicao", "posição"), Map.entry("atribuidoA", "responsável"), Map.entry("responsavel", "responsável"),
            Map.entry("dataInicio", "data de início"), Map.entry("prazoFatal", "prazo fatal"), Map.entry("prazo", "prazo final"),
            Map.entry("proximoPrazo", "próximo prazo"), Map.entry("descricaoPrazo", "descrição do prazo"),
            Map.entry("dataNascimento", "data de nascimento"), Map.entry("nomeMae", "nome da mãe"),
            Map.entry("estadoCivil", "estado civil"), Map.entry("profissao", "profissão"), Map.entry("rgOrgao", "órgão do RG"),
            Map.entry("inscricaoEstadual", "inscrição estadual"), Map.entry("representanteLegal", "representante legal"),
            Map.entry("tipoConta", "tipo de conta"), Map.entry("agencia", "agência"), Map.entry("pagoEm", "pago em"),
            Map.entry("concluido", "concluída"), Map.entry("inicio", "início"), Map.entry("fim", "término"),
            Map.entry("oabNumero", "OAB"), Map.entry("senhaHash", "senha"), Map.entry("nomeOriginal", "nome do arquivo"),
            Map.entry("processo", "processo vinculado"), Map.entry("cliente", "cliente vinculado"), Map.entry("uf", "UF"),
            Map.entry("cpf", "CPF"), Map.entry("rg", "RG"), Map.entry("cep", "CEP"), Map.entry("pix", "PIX"),
            Map.entry("ate", "até"), Map.entry("situacao", "situação"), Map.entry("versao", "versão"),
            Map.entry("percentualExito", "% de êxito"), Map.entry("primeiroVencimento", "1º vencimento"));

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final int MAX_VALOR = 80; // textos maiores aparecem so como "alterado"

    private final EntityManagerFactory emf;
    private final JdbcTemplate jdbc;

    @PostConstruct
    void registrar() {
        var registro = emf.unwrap(SessionFactoryImplementor.class).getServiceRegistry().requireService(EventListenerRegistry.class);
        registro.appendListeners(EventType.POST_INSERT, this);
        registro.appendListeners(EventType.POST_UPDATE, this);
        registro.appendListeners(EventType.POST_DELETE, this);
    }

    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }

    @Override
    public void onPostInsert(PostInsertEvent e) {
        gravar("CRIOU", e.getEntity(), e.getId(), null);
    }

    @Override
    public void onPostDelete(PostDeleteEvent e) {
        gravar("EXCLUIU", e.getEntity(), e.getId(), null);
    }

    @Override
    public void onPostUpdate(PostUpdateEvent e) {
        if (alvo(e.getEntity()) == null) return;
        String detalhes = diferencas(e.getPersister().getPropertyNames(), e.getOldState(), e.getState());
        if (detalhes != null && detalhes.isEmpty()) return; // so mudou campo ignorado
        gravar("ALTEROU", e.getEntity(), e.getId(), detalhes);
    }

    // ---------- O que registrar ----------

    static Alvo alvo(Object o) {
        return switch (o) {
            case Cliente c -> new Alvo("CLIENTE", "Cliente " + c.getNome(), c.getId(), null);
            case Processo p -> new Alvo("PROCESSO", (p.isJudicial() ? "Processo " : p.getTipo().rotulo + " ") + p.referencia(), id(p.getCliente()), p.getId());
            case Tarefa t -> new Alvo("TAREFA", "Tarefa " + t.getTitulo(), id(t.getCliente()), id(t.getProcesso()));
            case ContratoHonorarios h -> new Alvo("CONTRATO", "Contrato de honorários " + h.getDescricao(), id(h.getCliente()), id(h.getProcesso()));
            case Lancamento l -> new Alvo("LANCAMENTO", "Lançamento " + l.getDescricao(), id(l.getCliente()), id(l.getProcesso()));
            case Atendimento a -> new Alvo("ATENDIMENTO", "Atendimento " + a.getAssunto(), id(a.getCliente()), id(a.getProcesso()));
            case Anexo a -> new Alvo("ARQUIVO", "Arquivo " + a.getNomeOriginal(), id(a.getCliente()), id(a.getProcesso()));
            case Calculo c -> new Alvo("CALCULO", "Cálculo " + c.getTitulo(), id(c.getCliente()), id(c.getProcesso()));
            case Evento ev -> new Alvo("ATIVIDADE", "Atividade " + ev.getTitulo(), id(ev.getCliente()), id(ev.getProcesso()));
            case Documento d -> new Alvo("DOCUMENTO", "Documento " + d.getNome(), null, null);
            case Usuario u -> new Alvo("COLABORADOR", "Colaborador " + u.getNome(), null, null);
            case Feriado f -> new Alvo("FERIADO", "Feriado " + f.getDescricao(), null, null);
            default -> null;
        };
    }

    /** Id de um registro vinculado sem carregar o registro (proxies do Hibernate devolvem o id direto). */
    private static Long id(Object entidade) {
        return switch (entidade) {
            case null -> null;
            case Cliente c -> c.getId();
            case Processo p -> p.getId();
            case Usuario u -> u.getId();
            default -> null;
        };
    }

    // ---------- Gravacao ----------

    private void gravar(String acao, Object entidade, Object id, String detalhes) {
        Alvo alvo = alvo(entidade);
        if (alvo == null) return;
        Long usuarioId = null;
        String usuarioNome = null;
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()) {
            var u = jdbc.queryForList("select id, nome from usuario where email = ?", auth.getName());
            if (!u.isEmpty()) {
                usuarioId = ((Number) u.get(0).get("ID")).longValue();
                usuarioNome = (String) u.get(0).get("NOME");
            }
        }
        jdbc.update("""
                insert into historico (quando, usuario_id, usuario_nome, acao, entidade, entidade_id, descricao, detalhes, cliente_id, processo_id)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                LocalDateTime.now(), usuarioId, usuarioNome, acao, alvo.entidade(), id instanceof Long l ? l : null,
                cortar(alvo.descricao(), 500), detalhes == null ? null : cortar(detalhes, 4000),
                alvo.clienteId(), alvo.processoId());
    }

    /** Uma linha por campo alterado. null = sem o estado anterior (nao da para comparar); "" = nada relevante mudou. */
    static String diferencas(String[] campos, Object[] antes, Object[] depois) {
        if (antes == null) return null;
        var linhas = new ArrayList<String>();
        for (int i = 0; i < campos.length; i++) {
            String campo = campos[i];
            Object a = antes[i], d = depois[i];
            if (IGNORADOS.contains(campo) || d instanceof PersistentCollection<?> || a instanceof Collection<?>) continue;
            if (Objects.equals(chave(a), chave(d))) continue;
            String rotulo = rotulo(campo);
            if (campo.equals("senhaHash")) { linhas.add("senha alterada"); continue; }
            String va = valor(a), vd = valor(d);
            if (va == null || vd == null) linhas.add(rotulo + " alterado");
            else linhas.add(rotulo + ": " + va + " → " + vd);
        }
        return String.join("\n", linhas);
    }

    /** Valor usado na comparacao: registros vinculados comparam pelo id; numeros ignoram zeros a direita. */
    private static Object chave(Object v) {
        if (v instanceof BigDecimal b) return b.stripTrailingZeros();
        if (v instanceof String s && s.isBlank()) return null;
        Long id = id(v);
        return id != null || v instanceof Cliente || v instanceof Processo || v instanceof Usuario ? "id:" + id : v;
    }

    /** Texto do valor para o historico, ou null se nao der para mostrar (registro vinculado, texto longo). */
    private static String valor(Object v) {
        return switch (v) {
            case null -> "vazio";
            case String s when s.isBlank() -> "vazio";
            case String s -> s.length() > MAX_VALOR ? null : s;
            case LocalDate d -> d.format(DATA);
            case LocalDateTime d -> d.format(DATA_HORA);
            case Boolean b -> b ? "sim" : "não";
            case BigDecimal b -> b.stripTrailingZeros().toPlainString().replace('.', ',');
            case Enum<?> en -> en.name().toLowerCase().replace('_', ' ');
            case Number n -> n.toString();
            default -> null;
        };
    }

    static String rotulo(String campo) {
        return ROTULOS.getOrDefault(campo, campo.replaceAll("([A-Z])", " $1").toLowerCase());
    }

    private static String cortar(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
