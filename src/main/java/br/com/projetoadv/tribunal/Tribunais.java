package br.com.projetoadv.tribunal;

import br.com.projetoadv.auth.Documentos;
import br.com.projetoadv.model.*;
import br.com.projetoadv.repository.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Acompanhamento automatico nos tribunais:
 * intimacoes do DJEN pela OAB de cada advogado(a) ativo(a) e movimentacoes dos processos ativos no DataJud.
 * Roda sozinho (jura.tribunais.cron, padrao 7h e 13h) e pelo botao "Atualizar agora".
 */
@RequiredArgsConstructor
@Service
public class Tribunais {

    private static final Logger log = LoggerFactory.getLogger(Tribunais.class);

    static final String CHAVE_DATAJUD = "datajud.chave";
    static final String DJEN_ULTIMA = "tribunais.djen.ultima";
    static final String DJEN_ERRO = "tribunais.djen.erro";
    static final String DJEN_DESDE = "tribunais.djen.desde";
    static final String DATAJUD_ULTIMA = "tribunais.datajud.ultima";
    static final String DATAJUD_ERRO = "tribunais.datajud.erro";

    /** Na primeira consulta do DJEN, quantos dias para tras buscar. */
    static final int DIAS_PRIMEIRA_BUSCA = 7;
    /** Publicacoes podem aparecer com atraso: cada consulta repete os ultimos dias. */
    static final int DIAS_REPETIR = 3;

    public record Status(LocalDateTime djenUltima, String djenErro, LocalDateTime datajudUltima, String datajudErro,
                         boolean chaveConfigurada, List<String> advogados, boolean atualizando) {}

    public record Resultado(int novasIntimacoes, int novasMovimentacoes, Status status) {}

    private final Djen djen;
    private final Datajud datajud;
    private final PublicacaoRepository publicacoes;
    private final MovimentacaoRepository movimentacoes;
    private final ProcessoRepository processos;
    private final UsuarioRepository usuarios;
    private final ConfiguracaoRepository configuracoes;

    @Value("${jura.datajud.chave:}")
    private String chavePadrao;
    @Value("${jura.tribunais.pausa-ms:300}")
    private long pausaMs;

    private final AtomicBoolean atualizando = new AtomicBoolean();

    @Scheduled(cron = "${jura.tribunais.cron:0 0 7,13 * * *}", zone = "America/Sao_Paulo")
    public void automatico() {
        try {
            var r = atualizar();
            log.info("Tribunais: {} intimações e {} movimentações novas", r.novasIntimacoes(), r.novasMovimentacoes());
        } catch (JaAtualizando e) {
            log.info("Tribunais: consulta automática ignorada, já havia uma em andamento");
        }
    }

    public static class JaAtualizando extends RuntimeException {}

    /** Consulta DJEN e DataJud. Uma consulta por vez. */
    public Resultado atualizar() {
        if (!atualizando.compareAndSet(false, true)) throw new JaAtualizando();
        try {
            int i = atualizarIntimacoes();
            int m = atualizarMovimentacoes(processos.findAll().stream()
                    .filter(p -> p.isJudicial() && p.getStatus() == Processo.Status.ATIVO).toList(), true);
            return new Resultado(i, m, status());
        } finally {
            atualizando.set(false);
        }
    }

    /** Consulta so um processo no DataJud (botao na pagina do processo). */
    public int atualizarProcesso(Processo p) {
        if (!atualizando.compareAndSet(false, true)) throw new JaAtualizando();
        try {
            return atualizarMovimentacoes(List.of(p), false);
        } finally {
            atualizando.set(false);
        }
    }

    public Status status() {
        var adv = advogadosComOab().stream().map(u -> u.getNome() + " · " + u.getOabFormatada()).toList();
        return new Status(dataHora(ler(DJEN_ULTIMA)), ler(DJEN_ERRO), dataHora(ler(DATAJUD_ULTIMA)), ler(DATAJUD_ERRO),
                chave() != null, adv, atualizando.get());
    }

    public void definirChave(String chave) {
        gravar(CHAVE_DATAJUD, chave == null || chave.isBlank() ? null : chave.trim().replaceFirst("(?i)^APIKey\\s+", ""));
        gravar(DATAJUD_ERRO, null);
    }

    // ---------------------------------------------------------------- DJEN

    int atualizarIntimacoes() {
        LocalDate hoje = LocalDate.now();
        LocalDate desde = Optional.ofNullable(ler(DJEN_DESDE)).map(LocalDate::parse)
                .map(d -> d.minusDays(DIAS_REPETIR)).orElse(hoje.minusDays(DIAS_PRIMEIRA_BUSCA));
        var porNumero = processosPorNumero();
        var erros = new ArrayList<String>();
        int novas = 0;

        for (Usuario adv : advogadosComOab()) {
            try {
                for (var c : djen.buscar(Documentos.digitos(adv.getOabNumero()), adv.getUf().toUpperCase(), desde, hoje)) {
                    if (publicacoes.existsByDjenId(c.id())) continue;
                    var p = new Publicacao();
                    p.setDjenId(c.id());
                    p.setData(c.data());
                    p.setTribunal(corta(c.tribunal(), 20));
                    p.setTipo(corta(c.tipo(), 100));
                    p.setOrgao(corta(c.orgao(), 300));
                    p.setNumeroProcesso(corta(c.numeroProcesso(), 30));
                    p.setProcesso(porNumero.get(Documentos.digitos(c.numeroProcesso())));
                    p.setAdvogado(adv);
                    p.setTexto(c.texto());
                    p.setLink(c.link() != null && c.link().startsWith("https://") && c.link().length() <= 1000 ? c.link() : null);
                    publicacoes.save(p);
                    novas++;
                }
            } catch (Json.Falha e) {
                erros.add(adv.getNome() + ": " + e.getMessage());
            }
            pausa();
        }

        // Processos cadastrados depois da publicacao passam a ficar vinculados a ela
        for (Publicacao p : publicacoes.findByProcessoIsNullAndNumeroProcessoIsNotNull()) {
            var proc = porNumero.get(Documentos.digitos(p.getNumeroProcesso()));
            if (proc != null) {
                p.setProcesso(proc);
                publicacoes.save(p);
            }
        }

        gravar(DJEN_ULTIMA, LocalDateTime.now().withNano(0).toString());
        gravar(DJEN_ERRO, erros.isEmpty() ? null : corta(String.join(" | ", erros), 500));
        if (erros.isEmpty()) gravar(DJEN_DESDE, hoje.toString());
        return novas;
    }

    // ---------------------------------------------------------------- DataJud

    int atualizarMovimentacoes(List<Processo> lista, boolean gravarStatus) {
        String chave = chave();
        if (chave == null) chave = chaveNovaDaWiki(null);
        if (chave == null) {
            if (gravarStatus) gravarDatajud("Chave de acesso do DataJud não configurada.");
            return 0;
        }
        int novas = 0, falhas = 0;
        String erro = null;
        boolean buscouNaWiki = false;
        for (int i = 0; i < lista.size(); i++) {
            Processo proc = lista.get(i);
            String digitos = Documentos.digitos(proc.getNumero());
            if (!proc.isJudicial() || Datajud.tribunal(digitos) == null) continue;
            try {
                novas += gravarMovimentos(proc, datajud.movimentos(digitos, chave));
            } catch (Datajud.ChaveRecusada e) {
                // O CNJ troca a chave de tempos em tempos: busca a publicada na wiki e tenta de novo uma vez
                String nova = buscouNaWiki ? null : chaveNovaDaWiki(chave);
                buscouNaWiki = true;
                if (nova != null) {
                    chave = nova;
                    i--;
                    continue;
                }
                erro = e.getMessage() + " O sistema confere a chave publicada na wiki do CNJ a cada consulta "
                        + "e passa a usar a nova assim que ela for trocada.";
                break;
            } catch (Json.Falha e) {
                falhas++;
                if (!gravarStatus) erro = e.getMessage();
            }
            if (lista.size() > 1) pausa();
        }
        if (erro == null && falhas > 0) erro = falhas + (falhas == 1 ? " processo não pôde" : " processos não puderam") + " ser consultado(s) agora; nova tentativa na próxima atualização.";
        if (gravarStatus || erro != null) gravarDatajud(erro);
        if (!gravarStatus && erro != null) throw new Json.Falha(0, erro);
        return novas;
    }

    /**
     * Grava os movimentos ainda nao conhecidos. Na primeira consulta de um processo o historico
     * inteiro entra como ja lido (senao cada processo antigo geraria dezenas de alertas).
     */
    private int gravarMovimentos(Processo proc, List<Datajud.Movimento> movimentos) {
        boolean primeira = !movimentacoes.existsByProcessoId(proc.getId());
        var conhecidos = movimentacoes.findByProcessoIdOrderByDataHoraDescIdDesc(proc.getId()).stream()
                .map(m -> chaveMov(m.getDataHora(), m.getCodigo(), m.getNome())).collect(Collectors.toSet());
        int novas = 0;
        for (var mv : movimentos) {
            String nome = corta(mv.nome(), 300);
            if (!conhecidos.add(chaveMov(mv.dataHora(), mv.codigo(), nome))) continue;
            var m = new Movimentacao();
            m.setProcesso(proc);
            m.setDataHora(mv.dataHora());
            m.setCodigo(mv.codigo());
            m.setNome(nome);
            m.setComplemento(corta(mv.complemento(), 1000));
            m.setLida(primeira);
            movimentacoes.save(m);
            if (!primeira) novas++;
        }
        return novas;
    }

    private static String chaveMov(LocalDateTime quando, Integer codigo, String nome) {
        return quando.withNano(0) + "|" + codigo + "|" + nome;
    }

    /** Chave publicada na wiki do CNJ, se for diferente da atual (e entao ja fica gravada). */
    private String chaveNovaDaWiki(String atual) {
        try {
            String publicada = datajud.chavePublicada();
            if (publicada == null || publicada.equals(atual)) return null;
            gravar(CHAVE_DATAJUD, publicada);
            log.info("DataJud: usando a chave nova publicada pelo CNJ na wiki");
            return publicada;
        } catch (Json.Falha e) {
            log.warn("DataJud: não foi possível ler a chave na wiki do CNJ: {}", e.getMessage());
            return null;
        }
    }

    private void gravarDatajud(String erro) {
        gravar(DATAJUD_ULTIMA, LocalDateTime.now().withNano(0).toString());
        gravar(DATAJUD_ERRO, corta(erro, 500));
    }

    // ---------------------------------------------------------------- apoio

    private List<Usuario> advogadosComOab() {
        return usuarios.findByAtivoTrueOrderByNome().stream()
                .filter(u -> Documentos.digitos(u.getOabNumero()) != null && u.getUf() != null && !u.getUf().isBlank())
                .toList();
    }

    private Map<String, Processo> processosPorNumero() {
        return processos.findAll().stream().filter(p -> p.isJudicial() && Documentos.digitos(p.getNumero()) != null)
                .collect(Collectors.toMap(p -> Documentos.digitos(p.getNumero()), Function.identity(), (a, b) -> a));
    }

    private String chave() {
        String c = ler(CHAVE_DATAJUD);
        if (c == null) c = chavePadrao;
        return c == null || c.isBlank() ? null : c.trim();
    }

    private String ler(String chave) {
        return configuracoes.findById(chave).map(Configuracao::getValor).filter(v -> !v.isBlank()).orElse(null);
    }

    private void gravar(String chave, String valor) {
        if (valor == null) configuracoes.deleteById(chave);
        else configuracoes.save(new Configuracao(chave, valor));
    }

    private static LocalDateTime dataHora(String s) {
        return s == null ? null : LocalDateTime.parse(s);
    }

    private static String corta(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private void pausa() {
        if (pausaMs <= 0) return;
        try {
            Thread.sleep(pausaMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
