# Jura — Gestão Jurídica

Sistema interno do escritório **Júlia Raiane Lima · Advocacia** (5 advogados + recepção).
O nome **Jura** junta **Jú**lia + **Ra**iane e lembra o juramento da advocacia.

**Marca:** a logo original fica em `docs/marca/logo-original.png`. As versões usadas pelas telas, com fundo transparente, ficam em `assets/img/`:
`logo.png` (logo completa), `monograma.png` (azul), `monograma-claro.png` (para o fundo escuro) e `favicon.png`.
Cores: tinta #0c0636, creme #ececdd, névoa #d9d9db e ouro #d7bd88 (o traço da logo, usado só em detalhes).
Backend em **Java 21 + Spring Boot**, frontend em **JavaScript puro** servido pelo próprio Spring.

## Como rodar

```powershell
.\mvnw.cmd spring-boot:run
```

Abra http://localhost:8080. O Maven é baixado sozinho pelo wrapper, então só é preciso ter o Java 21 instalado.

- **Banco local:** H2 em arquivo, na pasta `./data`. Para zerar, pare o sistema e apague essa pasta.
- **Estrutura do banco:** controlada pelo Flyway. Cada mudança é um script numerado em `src/main/resources/db/migration/h2` (ex.: `V2__feriados.sql`); nunca altere um script que já rodou, crie o próximo. O Hibernate só confere se as entidades batem com o banco.

## Login e contas

- O cadastro pede dados diferentes para cada função:
  - **Advogado(a):** nome completo, OAB (estado e número), e-mail e telefone.
  - **Administrativo:** nome, CPF (com validação), estado, OAB (opcional), e-mail e telefone.
- A **primeira pessoa a criar conta** entra direto e vira **gestor**.
- As **contas seguintes** ficam "aguardando aprovação" até um gestor aprovar em **Colaboradores**.
- A página **Colaboradores** mostra os cartões dos advogados e do administrativo para todos. O gestor também vê o CPF e os cadastros pendentes, e pode:
  - **editar** os dados de qualquer pessoa (inclusive os próprios) e definir uma nova senha;
  - **excluir** um colaborador. Se ele já tiver processos, tarefas ou agenda vinculados, a exclusão é recusada e o sistema orienta a desativar a conta;
  - aprovar, desativar e definir gestores. O gestor não pode excluir, desativar ou mudar o acesso da própria conta.
- Quem for excluído, desativado ou tiver a função ou o acesso alterados **é desconectado na hora**.
- As senhas são guardadas com bcrypt e precisam ter no mínimo 8 caracteres. A sessão fica no cookie, com proteção CSRF.
- **Esqueci minha senha:** na tela de login, a pessoa informa o e-mail e recebe um link de uso único, válido por 30 minutos, para criar uma senha nova. A resposta é a mesma exista ou não a conta (não revela quem está cadastrado). Só o resumo (SHA-256) do código do link fica no banco.
  - **Conta de envio (Gmail):** rode o **`configurar-email.ps1`** (botão direito → "Executar com o PowerShell"). Ele explica como criar uma "senha de app" no Google (precisa da verificação em duas etapas), pergunta o e-mail e a senha de app e guarda tudo como variáveis de ambiente do usuário do Windows (`SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`), nunca no código. Depois, reinicie o sistema.
  - **Testar:** em **Colaboradores**, a gestora vê se o envio está configurado e tem o botão **Enviar e-mail de teste**, que manda uma mensagem para o próprio e-mail dela. Se o Gmail recusar o login, a tela explica que é preciso usar a senha de app.
  - O endereço do link vem de `jura.endereco`.
  - Sem conta de envio configurada, a tela avisa e orienta a pedir à gestora, que pode definir uma senha nova em Colaboradores.
- **Proteção do banco H2:** encerrar o sistema à força (processo finalizado, queda de energia) pode deixar o arquivo num estado em que o H2 volta para uma versão antiga ao ser aberto e fechado. A cada início, antes de abrir o banco, o sistema guarda uma cópia bruta em `data/recuperacao/antes-da-abertura.mv.db`, confere se o banco foi revertido e, se foi, o reconstrói com os dados mais novos (o arquivo anterior fica guardado na mesma pasta).
- **Console do banco (só no banco local):** http://localhost:8080/h2-console. Use a JDBC URL `jdbc:h2:file:./data/escritorio`, usuário `sa` e senha vazia.

## Banco de dados na nuvem (Neon)

O sistema continua abrindo no computador, mas os dados podem ficar num PostgreSQL gratuito na internet ([Neon](https://neon.tech), plano Free). Sem configuração, tudo fica no banco local (H2, pasta `./data`).

1. **Criar o banco:** crie a conta no Neon com o e-mail do escritório e um projeto "jura" (região São Paulo, se houver).
2. **Ligar o Jura:** rode o **`configurar-banco.ps1`** (botão direito → "Executar com o PowerShell") e cole o "Connection string" do painel do Neon (botão Connect). Ele guarda o endereço, o usuário e a senha como variáveis de ambiente do usuário do Windows (`JURA_PERFIL=nuvem`, `JURA_BANCO_URL`, `JURA_BANCO_USUARIO`, `JURA_BANCO_SENHA`), nunca no código.
3. **Copiar os dados do computador (uma vez só):** com o Jura parado, faça uma cópia de `data\escritorio.mv.db` (por exemplo `data\copia-para-nuvem.mv.db`) e rode:
   ```powershell
   java -jar target\escritorio-0.0.1-SNAPSHOT.jar --server.port=8097 --jura.tribunais.cron=- --jura.copiar-do-h2=data/copia-para-nuvem
   ```
   Na primeira vez, o sistema cria a estrutura no banco novo; depois copia todas as tabelas numa única operação, confere a quantidade de linhas de cada uma e só confirma se tudo bater (senão nada é gravado). A cópia só é aceita num banco vazio e com a mesma versão de estrutura.
4. Abra o Jura normalmente. O log mostra `The following 1 profile is active: "nuvem"`.

- **Voltar ao banco do computador:** rode `configurar-banco.ps1 -Local`. O banco local fica como estava no dia da cópia; o que foi feito depois fica só na nuvem.
- **Arquivos:** documentos da Biblioteca e anexos continuam em `./data/arquivos` no computador; faça cópia dessa pasta.
- **Plano gratuito:** o Neon desliga o banco depois de 5 minutos sem uso e religa sozinho na consulta seguinte (cerca de 1 segundo). Por isso o sistema não mantém conexões paradas abertas (`application-nuvem.properties`). O Neon permite voltar o banco a qualquer momento das últimas horas (restore) pelo painel.
- **Estrutura:** no PostgreSQL ela começa direto na versão 8 (`db/migration/postgresql/V8__estrutura_completa.sql`, equivalente às versões 1 a 8 do H2). Toda mudança nova (V9 em diante) precisa de um script em cada pasta, `h2` e `postgresql`.

## Hospedagem na internet (Render, plano gratuito)

O sistema pode ficar na internet, com endereço próprio e HTTPS, sem cartão de crédito: [Render](https://render.com), plano Free, servidor na Virgínia (EUA), ao lado de um banco do Neon na mesma região (`aws-us-east-1`).

- **Como publicar:** no Render, *New → Blueprint* e escolha este repositório. A receita está em `render.yaml` (empacotamento em `Dockerfile`). O único valor secreto é o **`DATABASE_URL`**: cole o "Connection string" do painel do Neon quando o Render pedir. O sistema converte esse endereço sozinho (`hospedagem/BancoDaUrl`) e não sobe sem ele (nunca cai num banco temporário).
- **Cada envio ao GitHub publica a versão nova** (o Render compila de novo, o que leva alguns minutos).
- **Perfil `render`** (`application-render.properties`):
  - os documentos da Biblioteca e os anexos ficam **dentro do banco** (tabela `arquivo_conteudo`, `jura.arquivos.no-banco=true`), porque o plano grátis não tem disco;
  - o sistema **se visita a cada 10 minutos** (`/api/saude`) para o Render não desligá-lo; as 750 horas grátis por mês cobrem o mês inteiro, e as consultas das 7h e 13h continuam rodando;
  - cookie de sessão só por HTTPS, sem logs de depuração e horário de Brasília (`TZ` no `Dockerfile`).
- **Freio de tentativas** (vale em qualquer lugar): 5 senhas erradas para o mesmo e-mail a partir do mesmo endereço bloqueiam o login por 15 minutos; cadastro e "Esqueci minha senha" aceitam até 10 pedidos a cada 15 minutos por endereço.
- **Limites do plano grátis:** 512 MB de memória; a primeira publicação e cada reinício levam alguns minutos. O espaço do banco grátis (0,5 a 1 GB) é dividido entre dados e arquivos.
- **E-mail:** o Render grátis bloqueia o envio por SMTP (Gmail). Na internet, o "Esqueci minha senha" não envia o link: a gestora define a senha nova em Colaboradores.
- **Levar os dados de um banco para outro** (ex.: do Neon de São Paulo para o da Virgínia, com os arquivos do computador), com o banco de destino configurado (`JURA_BANCO_*`) e o de origem em `JURA_ORIGEM_DATABASE_URL`:
  ```powershell
  java -jar target\escritorio-0.0.1-SNAPSHOT.jar --server.port=8097 --jura.tribunais.cron=- --jura.copiar-de-postgres=true --jura.importar-arquivos=data/arquivos
  ```
  As mesmas travas da cópia do H2 valem aqui (banco vazio, mesma versão, tudo ou nada, contagem conferida). A importação de arquivos leva só os que têm registro no sistema e pode ser repetida sem duplicar.

## Agenda

- À esquerda fica a **agenda do dia**, em forma de checklist: marque o círculo para concluir uma atividade.
- À direita fica o **calendário mensal**, e no topo um resumo do mês: planejadas, concluídas (%), pendentes de dias passados, audiências e prazos.
- **Mês ou Semana:** o botão no topo alterna as visões (a escolha fica lembrada). Na semana, as atividades aparecem na grade de horários (07:00 às 20:00, ampliada se houver algo fora disso); os prazos de tarefas ficam na faixa "Prazos" acima da grade; clicar num horário vazio abre uma nova atividade naquele dia e hora; a linha vermelha marca a hora atual.
- Feriados e o recesso forense aparecem marcados (dourado listrado) no mês e na semana.
- **Clicar num dia** abre um resumo das atividades daquele dia, com os botões **Abrir atividade** e **Ver processo**.
- Tipos de atividade: Audiência, Prazo, Reunião, Diligência, Tarefa e Outro. Cada tipo tem uma cor.
- O filtro de responsável permite ver todas as atividades, só as suas ou as de um colaborador.
- **Sem choque de horário:** a mesma pessoa não pode ter duas atividades no mesmo horário. Pessoas diferentes podem.
  - Uma atividade sem horário de término ocupa 1 hora.
  - Atividades do tipo **Prazo** não ocupam horário, porque são só marcação de vencimento.
  - No formulário, um painel mostra os horários **ocupados** do responsável naquele dia, os horários **livres** (das 07:00 às 20:00, a cada 30 min; clique para escolher) e avisa na hora quando há choque. O servidor também recusa o choque.
- **Tarefas na agenda:** o **prazo fatal** (em vermelho) e o **prazo final** (em dourado) de cada tarefa aparecem no dia correspondente, no topo da lista do dia, sem horário.
  - Clicar abre a tarefa. O círculo conclui a tarefa.
  - Com o filtro de responsável, aparecem as tarefas em que a pessoa é responsável ou envolvida.
  - Os prazos fatais das tarefas entram na contagem de "Prazos" do mês.
- **Dashboard:** o quadro "Agenda de hoje" mostra só as atividades do dia e as tarefas que vencem hoje.
- **Cliente na atividade:** digite o nome e o sistema sugere os clientes cadastrados (a busca ignora acentos). Se o cliente não existir, escolha **"Cadastrar 'Nome'"** para criar um cadastro rápido, que poderá ser completado depois.
  - Com um cliente escolhido, o campo Processo mostra só os processos dele.
  - Ao escolher um processo, o cliente é preenchido automaticamente.

## Clientes

- **Lista** (`#/clientes`): busca por nome, CPF/CNPJ, telefone ou e-mail. Clientes sem documento ou sem contato aparecem como "Cadastro incompleto". Clique no nome (ou na linha) para abrir a ficha.
- **Cadastro** (botão "Novo cliente" ou "Editar cadastro"): pessoa física ou jurídica. Só o nome é obrigatório.
  - PF: CPF, RG e órgão emissor, nascimento, estado civil, nacionalidade, profissão, nome da mãe.
  - PJ: CNPJ, nome fantasia, inscrição estadual, representante legal.
  - Contato, endereço (o CEP preenche rua, bairro, cidade e UF pelo serviço público ViaCEP) e dados bancários para repasses.
  - CPF e CNPJ são validados e não podem se repetir.
- **Ficha do cliente** (`#/clientes/{id}/{aba}`), com as abas:
  - **Visão geral:** todos os dados, números do cliente e próximas atividades da agenda.
  - **Agenda:** atividades do cliente, as próximas e as anteriores, incluindo as vinculadas a processos dele. "Nova atividade" abre a agenda com o cliente já preenchido.
  - **Processos e serviços:** lista e cadastro. Ao cadastrar, escolha o tipo: **Processo judicial** (número CNJ, vara, posição, valor da causa), **Análise jurídica**, **Revisão** (contrato ou documento), **Processo administrativo** (INSS, Procon, prefeitura; protocolo e órgão opcionais) ou **Consultoria / extrajudicial**. Os serviços têm título, área, responsável, parte envolvida, prazo de entrega e status próprios (Em andamento, Aguardando cliente, Concluído, Cancelado). O número (ou o título) abre a página.
  - **Atendimentos:** histórico de reuniões, ligações, WhatsApp, e-mails e anotações internas.
  - **Tarefas:** o que precisa ser feito, para quem, com prazo, prioridade e status.
  - **Arquivos:** envio por clique ou arrastando (até 25 MB por arquivo). PDF e imagens abrem no navegador; os demais são baixados. Os arquivos ficam em `./data/arquivos` com nome aleatório.
  - **Cálculos:** atualização de valores (correção acumulada, juros simples ou compostos ao mês, multa e honorários). O resultado aparece enquanto você digita e pode ser salvo no cliente.
  - **Financeiro:** entradas e saídas (honorários, acordos, custas, repasses…), por processo ou gerais. Mostra recebido, a receber, atrasado, saídas pagas e a pagar, saldo, e a conta bancária do cliente.
    - **Contratos de honorários:** valor fixo (à vista ou parcelado; os centavos que sobram vão na última parcela), mensal (assessoria) ou só êxito, cada um com % de êxito opcional. Ao criar, as parcelas entram sozinhas no financeiro, com vencimento mês a mês. O card mostra quanto já foi recebido.
    - **Lançar êxito:** informe o valor obtido no processo; o sistema calcula a porcentagem do contrato e cria o lançamento.
    - **Excluir contrato:** tira as parcelas ainda não pagas; as já recebidas ficam no financeiro.
    - **Recibo:** em um lançamento de entrada já pago, o botão de recibo gera o documento a partir de um modelo da categoria "Recibo" da Biblioteca.
- **Página do processo ou serviço** (`#/processos/{id}`): dados, próximo prazo (ou prazo de entrega), financeiro, tarefas e atividades da agenda vinculadas. É para ela que o botão "Abrir" da agenda leva. Tarefas, agenda, financeiro, contratos, arquivos e cálculos podem ser vinculados a um serviço do mesmo jeito que a um processo.
- **Excluir** cliente ou processo é só para gestores, e só é permitido quando não há nada vinculado. Para processos encerrados, use o status Arquivado ou Encerrado; para serviços, Concluído ou Cancelado.

> **Backup:** além do banco (`./data/escritorio.mv.db`), copie a pasta `./data/arquivos`.

## Tarefas

- **Quadro** (`#/tarefas`): três colunas, **Pendentes**, **Em processo** e **Concluídas**. Arraste o cartão para mudar o status.
  - Visões: *Minhas* (sou responsável ou envolvido), *Que enviei* (criadas por mim) e *Todas*. A busca procura por tarefa, cliente, processo ou pessoa.
  - Os cartões vêm ordenados pelo prazo fatal (depois o prazo final). Mostram o modelo, a prioridade, o alerta de prazo, o cliente e o processo, o progresso das subtarefas, os comentários, os arquivos e os envolvidos.
  - As concluídas ficam no quadro por 30 dias. Marque "Mostrar concluídas há mais de 30 dias" para ver o histórico.
- **Modelos da advocacia** (18):
  - Petições: inicial, contestação, réplica, manifestação.
  - Trabalhista: defesa, recurso ordinário.
  - Recursos: apelação, agravo, embargos de declaração, contrarrazões.
  - Audiências e execução: preparação de audiência, cumprimento de sentença, cálculos.
  - Escritório: atendimento inicial, contrato, notificação, parecer, diligência.

  Escolher um modelo preenche o título, a descrição, a prioridade, as subtarefas e os prazos sugeridos.
- **Prazos:**
  - *Data de início*.
  - *Prazo final*: a meta interna.
  - *Prazo fatal*: o limite. O sistema não aceita um prazo final depois do fatal. O cartão fica vermelho quando faltam 3 dias ou menos para o fatal.
  - A sugestão dos modelos conta dias úteis sem feriados. Confira sempre no caso concreto.
- **Detalhe da tarefa** (clique no cartão):
  - Status, descrição e subtarefas com barra de progresso.
  - Arquivos anexados, até 25 MB cada, guardados em `./data/arquivos`.
  - **Comentários em formato de chat**: Enter envia, e as mensagens novas dos colegas aparecem sozinhas a cada 10 s.
- **Quem pode excluir:**
  - A tarefa: quem criou, o responsável ou um gestor.
  - Um comentário: o autor ou um gestor.
- A mesma tarefa aparece na aba Tarefas do cliente e na página do processo.

## Alertas

- A página **Alertas** reúne tudo o que vence:
  - **Processos e serviços em andamento:** o próximo prazo do processo ou o prazo de entrega do serviço (também quando está "Aguardando cliente").
  - **Tarefas em aberto:** o prazo fatal, que é o prazo principal. O prazo final entra quando chega o dia dele, ou quando a tarefa não tem prazo fatal.
  - **Agenda:** prazos, audiências e atividades que já passaram sem ser marcadas como concluídas (até 30 dias para trás).
  - **Financeiro:** lançamentos a receber e a pagar ainda não pagos.
  - **Tribunais:** intimações do DJEN e movimentações do DataJud ainda não lidas (ficam em "hoje" até alguém ler).
- Os alertas aparecem em três grupos:
  - **Vencidos**;
  - **Vencem hoje**;
  - **Próximos**, numa janela de 3, 7, 15 ou 30 dias.
- **Meus alertas** mostra só o que é seu (responsável ou participante). **Todo o escritório** mostra tudo.
  - Itens sem responsável, como lançamentos financeiros, contam para gestores e para a administração.
- O número ao lado de "Alertas" no menu conta os seus alertas vencidos ou de hoje.
- O Dashboard mostra os alertas dos próximos 7 dias.
- **Clique num alerta para abrir o item:**
  - uma tarefa abre o detalhe da tarefa;
  - um item da agenda abre a agenda no dia;
  - uma intimação abre a tela Intimações;
  - os demais abrem o processo ou o cliente.

## Biblioteca de documentos

- A página **Biblioteca** guarda os documentos do escritório: papel timbrado, contratos, petições, procurações, declarações, recibos e notificações.
- **Gerar um documento:**
  - Clique em **Gerar**, escolha o cliente e, se quiser, o processo e a cidade.
  - O sistema devolve um arquivo Word (.docx) já preenchido, para revisar antes de imprimir ou assinar.
  - A opção "Salvar uma cópia nos arquivos do cliente" guarda o documento gerado na aba Arquivos do cliente.
  - Na ficha do cliente, aba Arquivos, o botão **Gerar documento** faz o mesmo sem sair da ficha.
- **Seus próprios modelos:**
  - Escreva no Word os campos entre chaves duplas, por exemplo `{{cliente_nome}}`, `{{cliente_qualificacao}}`, `{{processo_numero}}`, `{{servico_titulo}}`, `{{servico_tipo}}`, `{{advogado_oab}}` e `{{data_extenso}}`.
  - A lista completa está no botão **Campos automáticos**.
  - Um campo que não é automático, como `{{valor_honorarios}}`, vira uma pergunta na hora de gerar.
  - Um campo sem informação sai como "____________________".
  - **Campos de recibo** (preenchidos quando o documento é gerado pelo botão de recibo do financeiro): `{{recibo_valor}}` (R$ 1.500,00), `{{recibo_valor_extenso}}` (mil e quinhentos reais), `{{recibo_referente}}` (descrição do lançamento), `{{recibo_data}}` e `{{recibo_data_extenso}}` (data do pagamento).
- **Gerar em PDF:** na janela Gerar, escolha o formato **PDF**: o documento abre já preenchido e o sistema chama a impressão; escolha "Salvar como PDF" (folha A4 em pé). O formato escolhido fica lembrado.
- **Assinatura digital:** fica fora do sistema. Assine o PDF no PJe ou no assinador gov.br.
- **Papel timbrado:** fica guardado na categoria "Papel timbrado" para baixar e usar. Para um modelo sair no papel do escritório, monte o modelo já sobre o timbrado no Word.
- **Editar sem baixar:** o botão **Editar** (só em .docx) abre o documento num editor dentro do sistema, com barra de formatação parecida com a do Word.
  - **Salvar** (ou Ctrl+S) grava uma nova versão; cabeçalho, logo, rodapé, tabelas, listas e campos `{{...}}` são mantidos.
  - Ao fechar com alterações não salvas, o sistema pergunta antes de descartar.
  - **Salvar em PDF** (ou Ctrl+P), no topo do editor, imprime o documento em A4 com cabeçalho e rodapé em todas as páginas; na janela de impressão, escolha "Salvar como PDF".
  - O editor é o SuperDoc 2.39.0 (licença AGPL), carregado pela internet (cdn.jsdelivr.net) com versão fixa e verificação de integridade, e com a telemetria desligada. Sem internet, o botão Editar mostra "Não abriu" e o resto da biblioteca segue normal.
  - O SuperDoc baixa em tempo de uso um motor de leitura de .docx de licença própria (não aberta); ele não fica guardado neste repositório.
- **Versões:** cada nova versão (pelo editor ou por "Enviar nova versão do arquivo", no menu ⋯) guarda a versão anterior. No menu ⋯, "Voltar para a versão anterior" desfaz a última troca. Só a última versão anterior fica guardada.
- A biblioteca começa vazia: o sistema não traz modelos próprios, só os que o escritório enviar.
- **Outros arquivos:** PDF e outros formatos podem ser guardados para consulta, mas só arquivos .docx são preenchidos automaticamente.
- **Quem pode excluir um documento:** quem o enviou ou um gestor.

## Feriados e contagem de prazos

- A sugestão de prazo dos modelos de tarefa conta **dias úteis no servidor** (`/api/prazos/somar`), pulando:
  - sábados e domingos;
  - feriados nacionais fixos e os móveis calculados pela Páscoa (Carnaval, Sexta-feira Santa, Corpus Christi);
  - o **recesso forense de 20/12 a 20/01** (CPC, art. 220);
  - os feriados locais e suspensões de expediente cadastrados em **Feriados**.
- O Carnaval conta como dia sem expediente por padrão; o gestor pode desligar na tela Feriados.
- Só o gestor cadastra e exclui feriados locais; todos consultam. A agenda mostra os feriados e o recesso.

## Histórico de alterações

- Toda criação, alteração e exclusão de cliente, processo, tarefa, atividade da agenda, atendimento, arquivo, cálculo, lançamento financeiro, documento da biblioteca, colaborador e feriado é registrada automaticamente: **quem**, **quando** e **o que mudou** (ex.: `telefone: (11) 9999-0000 → (11) 98888-0000`).
- A senha nunca aparece: só "senha alterada". Textos longos aparecem como "alterado".
- Onde ver: aba **Histórico** na ficha do cliente (inclui processos, tarefas etc. do cliente), cartão no fim da página do processo e tela **Histórico** (somente gestor, com filtro por pessoa e tipo).
- O registro continua mesmo depois que o cliente, o processo ou a pessoa são excluídos.

## Busca geral

- **Ctrl+K** (ou o botão **Buscar** no topo de qualquer tela) abre a busca de clientes, processos e tarefas.
- Ignora acentos e maiúsculas; CPF/CNPJ, telefone e número do processo podem ser digitados com ou sem pontuação. Também encontra o processo pela parte contrária ou pelo nome do cliente.
- Setas ↑ ↓ escolhem, **Enter** abre, **Esc** fecha.

## Relatórios

- Menu **Relatórios**, com três relatórios e escolha de período (este mês, mês passado, últimos 3 meses, este ano, ano passado ou datas livres):
  - **Financeiro:** recebido, a receber, em atraso, saídas pagas e saldo; tabela por cliente (com total) e lista dos lançamentos do período.
  - **Tarefas:** em aberto e atrasadas (hoje), concluídas no período e % concluídas no prazo (vale o prazo fatal; sem ele, o final); tabela por pessoa e lista das atrasadas.
  - **Processos e serviços:** ativos/em andamento, suspensos, arquivados/encerrados/concluídos, novos no período e valor das causas; por situação, por tipo, por área, por responsável e lista dos em andamento.
- **Excel:** arquivo .xlsx gerado pelo próprio sistema (sem biblioteca externa), com uma aba de resumo e uma por tabela; valores e datas saem como número/data (dá para somar e filtrar).
- **PDF:** o botão **PDF / Imprimir** abre a impressão do navegador já com layout próprio (logo, título, período, fundo branco); escolha "Salvar como PDF".

## Intimações e movimentações (tribunais)

- **Intimações (DJEN):** o sistema busca no Diário de Justiça Eletrônico Nacional tudo o que saiu em nome da OAB de cada advogado(a) ativo(a) cadastrado(a) em Colaboradores (número da OAB + UF). Não precisa de chave.
  - Menu **Intimações**: lista das não lidas (ou todas), com o texto da publicação, o processo (link, se já cadastrado) e o botão **Abrir no tribunal**.
  - Publicação de um processo cadastrado depois também fica vinculada a ele na próxima consulta.
  - **Criar prazo:** em cada intimação, abre a contagem pronta: informe os dias (atalhos 5, 8, 10, 15 e 30) e o sistema mostra a disponibilização, a publicação (1º dia útil seguinte), o início da contagem (1º dia útil após a publicação) e o vencimento em dias úteis, com os feriados e o recesso do caminho (Lei 11.419/2006, art. 4º). O prazo final interno sugerido é 2 dias úteis antes do vencimento. Ao confirmar, vira uma tarefa de prioridade alta para o responsável (vinculada ao processo, se cadastrado), a intimação é marcada como lida e passa a mostrar "Prazo criado · vence dd/mm". Excluir a tarefa desfaz o vínculo.
- **Movimentações (DataJud – CNJ):** andamentos de cada processo **judicial ativo** (serviços como análise e revisão não são consultados), pelo número CNJ (o tribunal sai do próprio número: 8.26 = TJSP, 5.02 = TRT2, 4.03 = TRF3…).
  - Aparecem no card **Movimentações nos tribunais** da página do processo, com o botão **Consultar agora**.
  - Na primeira consulta de um processo o histórico entra como já lido; depois, só o que é novo vira alerta.
  - Processos em segredo de justiça não estão na base pública do CNJ.
  - Precisa da **chave pública do CNJ** (datajud-wiki.cnj.jus.br/api-publica/acesso), que o CNJ troca de tempos em tempos. Quando a chave é recusada, o sistema busca sozinho a chave publicada na wiki do CNJ e tenta de novo. Se o CNJ informar a chave por outro meio, a gestora pode colá-la em **Intimações → Chave de acesso**.
- **Quando consulta:** sozinho às **7h e às 13h** (`jura.tribunais.cron` no application.properties) e pelo botão **Atualizar agora** da tela Intimações.

## Testes automáticos

```powershell
.\mvnw.cmd test
```

- Rodam sempre num banco **em memória** (`src/test/resources/config/application.properties`): nunca tocam no banco real, nem no da nuvem, mesmo com ele configurado no Windows.
- **No PostgreSQL:** `.\mvnw.cmd test -Dbanco=postgres` roda os mesmos testes num PostgreSQL 18 temporário (baixado pelo Maven na primeira vez e apagado ao terminar), igual ao da nuvem. Nesse modo também roda o teste da cópia H2 → PostgreSQL. Para ensaiar a cópia com uma cópia de um banco real, sem nada sair do computador: acrescente `-Dtest=CopiaParaNuvemTest -Dcopia.origem=C:/caminho/copia-do-banco` (sem o `.mv.db`).
- `TesteApi` é a base dos testes da API: sobe o sistema e cria uma gestora e uma colaboradora de teste.
- Cobrem: login/cadastro/aprovação (com sessão e CSRF de verdade), agenda e choque de horário, tarefas (prazos, subtarefas, chat, quem exclui), clientes e processos (validações, exclusão), financeiro e contratos de honorários (parcelas, êxito, recibo), valor por extenso, biblioteca (modelo .docx preenchido), e-mail de teste, feriados e prazos, histórico, busca e relatórios (inclusive o .xlsx) e tribunais (DJEN e DataJud simulados, prazo a partir da intimação: os testes nunca acessam a internet). Nenhum teste envia e-mail de verdade, mesmo com o Gmail configurado.

## Estrutura

```
src/main/java/br/com/projetoadv/
  model/        entidades: Usuario, Cliente, Processo, Evento (agenda), Tarefa, Atendimento, Anexo, Calculo, Lancamento, ContratoHonorarios, Documento,
                Publicacao (DJEN), Movimentacao (DataJud)
                (getters/setters gerados pelo Lombok: @Getter e @Setter)
  repository/   acesso ao banco (Spring Data JPA)
                Controllers e serviços recebem as dependências pelo construtor gerado com @RequiredArgsConstructor (Lombok).
  auth/         Spring Security, login/cadastro (/api/auth), esqueci minha senha (/api/auth/senha), colaboradores (/api/colaboradores, /api/usuarios), e-mail de teste (/api/usuarios/email-teste)
  agenda/       API /api/agenda (atividades) e /api/processos/opcoes
  cliente/      API /api/clientes (lista, ficha, cadastro, busca), atendimentos e arquivos do cliente
  processo/     API /api/processos (cadastro e ficha do processo)
  tarefa/       API /api/tarefas (quadro, modelos, subtarefas, comentários, anexos)
  arquivo/      Armazenamento: grava/serve arquivos enviados (clientes e tarefas)
  calculo/      API /api/calculos/simular e cálculos salvos do cliente
  financeiro/   API /api/clientes/{id}/financeiro, lançamentos e contratos de honorários (/api/clientes/{id}/contratos)
  dashboard/    API /api/dashboard
  alerta/       API /api/alertas (prazos de processos, tarefas, agenda e financeiro)
  biblioteca/   API /api/biblioteca (documentos do escritório, preenchimento de .docx com {{campos}})
  prazo/        CalendarioForense (dias úteis, feriados, recesso) e API /api/feriados, /api/prazos/somar
  historico/    Auditoria (grava o histórico ouvindo o Hibernate) e API /api/historico
  busca/        API /api/busca (busca geral do Ctrl+K)
  relatorio/    RelatorioService (financeiro, tarefas, processos), Planilha (gera o .xlsx) e API /api/relatorios
  tribunal/     Djen e Datajud (clientes das APIs públicas), Tribunais (consulta e agendamento 7h/13h) e API /api/tribunais
  config/       Erro (atalhos de erro 400/403/404/409), UsuarioLogado (injeta o usuário logado nos controllers),
                GravacaoH2 (proteção contra reversão do H2 e gravação automática no disco),
                CopiaParaNuvem (cópia única dos dados e dos arquivos para o banco da nuvem)
  hospedagem/   BancoDaUrl (lê o DATABASE_URL do Neon) e Saude (/api/saude e "manter acordado" no Render)
src/main/resources/db/migration/postgresql/   estrutura para o PostgreSQL da nuvem (V8 = estrutura completa, V9 = conteúdo dos arquivos no banco)
src/main/resources/db/migration/h2/   scripts do Flyway (V1 = estrutura inicial, V2 = feriados, V3 = histórico, V4 = intimações e movimentações, V5 = links de nova senha, V6 = versões de documento, V7 = prazo da intimação, V8 = contratos de honorários, V9 = conteúdo dos arquivos no banco)
src/main/resources/static/
  login.html, index.html
  assets/css/style.css      visual (paleta #0c0636 · #ececdd · #d9d9db, cartões com efeito de vidro)
  assets/fonts/             fonte Manrope (hospedada no próprio sistema)
  assets/js/modal.js        janelas: abrirModal, confirmar, aviso, excluir (confirma + exclui) e aoEnviar (envio de formulário)
  assets/js/icones.js       ícones SVG usados nas telas
  assets/js/buscaCliente.js campo de busca de cliente reutilizável (sugestões + cadastro rápido)
  assets/js/historico.js    lista do histórico de alterações (ficha do cliente, processo e tela geral)
  assets/js/buscaGeral.js   busca geral (Ctrl+K)
  assets/js/app.js          rotas; assets/js/pages/*.js = uma página por módulo
```

> Os arquivos de frontend ficam em `/assets/`. Se um navegador mostrar uma versão antiga, limpe o cache uma vez (Ctrl+Shift+Del → "Imagens e arquivos em cache").

## Roteiro

1. ✅ Base do projeto + Dashboard
2. ✅ Login, cadastro e aprovação de contas
3. ✅ Agenda (agenda do dia + calendário mensal)
4. ✅ Clientes (cadastro completo, ficha com processos, atendimentos, tarefas, arquivos, cálculos e financeiro) e página do processo
5. ✅ Tarefas (quadro Kanban, modelos jurídicos, prazo final e fatal, subtarefas, chat de comentários e anexos)
6. ✅ Alertas (processos, tarefas, agenda e financeiro)
   - ✅ Intimações do DJEN e movimentações do DataJud
7. ✅ Biblioteca de documentos (papel timbrado e modelos do escritório preenchidos com os dados do cliente)
8. Hospedagem

> A aba Produtividade foi retirada do projeto.
