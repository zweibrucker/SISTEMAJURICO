-- V9: conteudo dos arquivos guardado no proprio banco (hospedagem sem disco, ex.: Render gratis).
-- So e usado com jura.arquivos.no-banco=true; no computador os arquivos continuam na pasta data/arquivos.
create table arquivo_conteudo (
    nome_armazenado varchar(64) not null,
    conteudo bytea not null,
    tamanho bigint not null,
    criado_em timestamp(6) not null,
    primary key (nome_armazenado)
);
