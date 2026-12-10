package br.com.projetoadv.auth;

import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.UsuarioRepository;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.config.Erro.*;

/** Regras de dados dos colaboradores, usadas no cadastro e na edicao pelo gestor. */
@RequiredArgsConstructor
@Service
public class ColaboradorService {

    /** Dados editaveis de um colaborador. */
    public record Dados(String nome, String email, Usuario.Perfil perfil, String telefone,
                        String uf, String oabNumero, String cpf) {}

    private final UsuarioRepository usuarios;

    /**
     * Valida e copia os dados para o usuario.
     * Advogado: OAB obrigatoria. Administrativo: CPF obrigatorio e valido.
     */
    public void aplicar(Usuario u, Dados d) {
        if (vazio(d.nome())) throw invalido("Informe o nome completo.");
        if (vazio(d.email()) || !d.email().trim().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw invalido("E-mail inválido.");
        if (d.perfil() == null) throw invalido("Informe a função.");

        String email = d.email().trim().toLowerCase();
        String telefone = Documentos.digitos(d.telefone());
        String uf = vazio(d.uf()) ? null : d.uf().trim().toUpperCase();
        String oab = vazio(d.oabNumero()) ? null : d.oabNumero().trim().toUpperCase();
        String cpf = Documentos.digitos(d.cpf());

        if (!Documentos.telefoneValido(telefone)) throw invalido("Telefone inválido. Informe DDD + número.");
        if (uf == null || !Documentos.UFS.contains(uf)) throw invalido("Selecione o estado.");
        if (oab != null && !oab.matches("[0-9.\\-A-Z]{1,15}")) throw invalido("Número da OAB inválido.");

        if (d.perfil() == Usuario.Perfil.ADVOGADO) {
            if (oab == null) throw invalido("Informe o número da OAB.");
            cpf = null; // nao solicitado para advogados
        } else if (!Documentos.cpfValido(cpf)) {
            throw invalido("CPF inválido.");
        }

        boolean emailEmUso = usuarios.findByEmail(email)
                .filter(outro -> !outro.getId().equals(u.getId()))
                .isPresent();
        if (emailEmUso) throw conflito("Já existe uma conta com este e-mail.");

        u.setNome(d.nome().trim());
        u.setEmail(email);
        u.setPerfil(d.perfil());
        u.setTelefone(telefone);
        u.setUf(uf);
        u.setOabNumero(oab);
        u.setCpf(cpf);
    }

    /** Papeis de seguranca do usuario (ex.: ADVOGADO, GESTOR). */
    public static Set<String> papeis(Usuario u) {
        var papeis = new TreeSet<String>();
        papeis.add(u.getPerfil().name());
        if (u.isGestor()) papeis.add("GESTOR");
        return papeis;
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }
}
