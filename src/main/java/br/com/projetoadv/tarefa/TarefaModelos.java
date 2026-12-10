package br.com.projetoadv.tarefa;

import java.util.List;

/**
 * Modelos de tarefa da advocacia: preenchem titulo, descricao, prioridade, subtarefas e sugerem o prazo fatal
 * (em dias uteis a partir da data de inicio). Os prazos sao referencias; confira sempre a contagem no caso concreto
 * (feriados, suspensoes, prazo em dobro etc.).
 */
public final class TarefaModelos {

    /**
     * @param diasFatal  dias uteis para o prazo fatal (null = sem prazo legal padrao)
     * @param folga      dias uteis antes do fatal para o prazo final interno
     */
    public record Modelo(String id, String nome, String categoria, String descricao, Integer diasFatal, int folga,
                         String prioridade, String fundamento, List<String> subtarefas) {}

    public static final List<Modelo> TODOS = List.of(
            // ----- Peticoes e defesas -----
            new Modelo("peticao-inicial", "Petição inicial", "Petições",
                    "Elaborar e protocolar a petição inicial.", null, 0, "MEDIA", null,
                    List.of("Reunir documentos e provas com o cliente", "Procuração e declaração de hipossuficiência (se for o caso)",
                            "Redigir a petição inicial", "Calcular o valor da causa", "Revisão", "Recolher custas iniciais", "Protocolar")),
            new Modelo("contestacao", "Contestação", "Petições",
                    "Apresentar contestação no processo.", 15, 2, "ALTA", "CPC, art. 335 — 15 dias úteis",
                    List.of("Ler a inicial e os documentos", "Reunião com o cliente para levantar fatos e provas",
                            "Redigir a contestação", "Juntar documentos", "Revisão", "Protocolar")),
            new Modelo("replica", "Réplica", "Petições",
                    "Manifestar-se sobre a contestação.", 15, 2, "MEDIA", "CPC, arts. 350 e 351 — 15 dias úteis",
                    List.of("Ler a contestação e os documentos", "Redigir a réplica", "Revisão", "Protocolar")),
            new Modelo("manifestacao", "Manifestação / petição simples", "Petições",
                    "Atender a intimação com manifestação nos autos.", 5, 1, "MEDIA", "CPC, art. 218, §3º — 5 dias úteis (se o juiz não fixar outro)",
                    List.of("Ler a intimação", "Redigir a manifestação", "Protocolar")),
            new Modelo("contestacao-trabalhista", "Defesa trabalhista", "Trabalhista",
                    "Preparar a defesa para a audiência trabalhista.", null, 0, "ALTA", "CLT, art. 847 — defesa até a audiência",
                    List.of("Ler a reclamação", "Levantar documentos com a empresa (ponto, holerites, contrato)",
                            "Redigir a defesa", "Juntar documentos no PJe", "Revisão")),

            // ----- Recursos -----
            new Modelo("apelacao", "Apelação", "Recursos",
                    "Interpor recurso de apelação contra a sentença.", 15, 3, "ALTA", "CPC, art. 1.003, §5º — 15 dias úteis",
                    List.of("Analisar a sentença", "Definir teses com o responsável", "Redigir a apelação",
                            "Recolher o preparo", "Revisão", "Protocolar")),
            new Modelo("agravo-instrumento", "Agravo de instrumento", "Recursos",
                    "Interpor agravo de instrumento contra decisão interlocutória.", 15, 3, "ALTA", "CPC, arts. 1.003, §5º e 1.015 — 15 dias úteis",
                    List.of("Analisar a decisão", "Separar as peças obrigatórias", "Redigir o agravo",
                            "Recolher o preparo", "Protocolar", "Comunicar o juízo de origem (art. 1.018)")),
            new Modelo("embargos-declaracao", "Embargos de declaração", "Recursos",
                    "Opor embargos de declaração (omissão, contradição, obscuridade ou erro material).", 5, 1, "ALTA",
                    "CPC, art. 1.023 — 5 dias úteis",
                    List.of("Identificar o vício da decisão", "Redigir os embargos", "Protocolar")),
            new Modelo("recurso-ordinario", "Recurso ordinário (trabalhista)", "Recursos",
                    "Interpor recurso ordinário contra a sentença trabalhista.", 8, 2, "ALTA", "CLT, art. 895 — 8 dias úteis",
                    List.of("Analisar a sentença", "Redigir o recurso", "Depósito recursal e custas (se for o caso)", "Revisão", "Protocolar")),
            new Modelo("contrarrazoes", "Contrarrazões", "Recursos",
                    "Apresentar contrarrazões ao recurso da parte contrária.", 15, 2, "MEDIA", "CPC, art. 1.010, §1º — 15 dias úteis",
                    List.of("Ler o recurso", "Redigir as contrarrazões", "Revisão", "Protocolar")),

            // ----- Audiencias e execucao -----
            new Modelo("audiencia", "Preparação para audiência", "Audiências",
                    "Preparar o cliente e o material para a audiência.", null, 0, "ALTA", null,
                    List.of("Confirmar data, horário e local/link", "Orientar o cliente", "Confirmar testemunhas",
                            "Preparar perguntas e roteiro", "Separar documentos e cálculos", "Registrar o resultado da audiência")),
            new Modelo("cumprimento-sentenca", "Cumprimento de sentença", "Execução",
                    "Iniciar o cumprimento de sentença.", null, 0, "MEDIA", null,
                    List.of("Atualizar o cálculo do débito", "Redigir o requerimento", "Protocolar", "Acompanhar a intimação do devedor")),
            new Modelo("calculo", "Cálculo de liquidação", "Execução",
                    "Elaborar ou conferir cálculo de liquidação.", null, 0, "MEDIA", null,
                    List.of("Separar sentença/acórdão e documentos", "Elaborar o cálculo", "Conferência", "Salvar o cálculo na ficha do cliente")),

            // ----- Escritorio -----
            new Modelo("atendimento-inicial", "Atendimento inicial (triagem)", "Escritório",
                    "Primeiro atendimento do cliente e análise do caso.", null, 0, "MEDIA", null,
                    List.of("Agendar a reunião", "Ouvir o relato e registrar o atendimento", "Solicitar documentos",
                            "Analisar viabilidade", "Enviar proposta de honorários")),
            new Modelo("contrato-honorarios", "Contrato de honorários", "Escritório",
                    "Formalizar a contratação do escritório.", null, 0, "MEDIA", null,
                    List.of("Definir valores e forma de pagamento", "Redigir o contrato", "Colher assinatura",
                            "Lançar os honorários no financeiro do cliente")),
            new Modelo("notificacao", "Notificação extrajudicial", "Escritório",
                    "Elaborar e enviar notificação extrajudicial.", null, 0, "MEDIA", null,
                    List.of("Levantar fatos e documentos", "Redigir a notificação", "Enviar (cartório, AR ou e-mail)", "Acompanhar a resposta")),
            new Modelo("parecer", "Parecer jurídico", "Escritório",
                    "Elaborar parecer sobre a questão apresentada.", null, 0, "MEDIA", null,
                    List.of("Pesquisa de legislação e jurisprudência", "Redigir o parecer", "Revisão", "Enviar ao cliente")),
            new Modelo("diligencia", "Diligência / protocolo", "Escritório",
                    "Diligência em fórum, cartório ou órgão público.", null, 0, "MEDIA", null,
                    List.of("Separar documentos e guias", "Realizar a diligência", "Anexar o comprovante na tarefa"))
    );

    private TarefaModelos() {}
}
