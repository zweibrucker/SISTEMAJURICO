package br.com.projetoadv.auth;

import br.com.projetoadv.model.Usuario;

/** Dados de um colaborador (nunca expoe a senha). O CPF so e enviado a gestores. */
public record UsuarioDto(Long id, String nome, String email, String telefone, String perfil,
                         String uf, String oabNumero, String oab, String cpf,
                         boolean ativo, boolean gestor) {

    public static UsuarioDto de(Usuario u, boolean incluirCpf) {
        return new UsuarioDto(u.getId(), u.getNome(), u.getEmail(), u.getTelefone(), u.getPerfil().name(),
                u.getUf(), u.getOabNumero(), u.getOabFormatada(), incluirCpf ? u.getCpf() : null,
                u.isAtivo(), u.isGestor());
    }
}
