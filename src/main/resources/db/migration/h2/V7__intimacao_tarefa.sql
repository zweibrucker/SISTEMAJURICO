-- V7: tarefa de prazo criada a partir de uma intimacao ("Criar prazo" na tela Intimacoes).
alter table publicacao add column tarefa_id bigint;
alter table publicacao add constraint fk_publicacao_tarefa foreign key (tarefa_id) references tarefa;
