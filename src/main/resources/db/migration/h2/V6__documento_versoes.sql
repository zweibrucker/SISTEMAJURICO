-- V6: versoes dos documentos da biblioteca (edicao pelo navegador).
-- Cada arquivo novo (edicao ou envio de nova versao) aumenta a versao; o arquivo anterior fica guardado
-- para poder voltar atras uma vez.

alter table documento add column versao integer default 1 not null;
alter table documento add column anterior_nome_original varchar(255);
alter table documento add column anterior_nome_armazenado varchar(255);
alter table documento add column anterior_tipo_conteudo varchar(255);
alter table documento add column anterior_tamanho bigint;
alter table documento add column anterior_em timestamp(6);
