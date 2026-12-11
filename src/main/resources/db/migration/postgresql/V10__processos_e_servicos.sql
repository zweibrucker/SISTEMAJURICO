-- V10: "Processos e servicos" - alem do processo judicial, o cliente pode ter analise juridica,
-- revisao, processo administrativo e consultoria/extrajudicial. Os registros existentes viram JUDICIAL.
alter table processo add column tipo varchar(30) default 'JUDICIAL' not null;
alter table processo add column titulo varchar(200);
-- Servicos sem numero (o unique continua valendo para quem tem numero; varios NULL sao permitidos)
alter table processo alter column numero drop not null;
