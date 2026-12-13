package com.gabicake.api.repository;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.gabicake.api.entity.ClienteEntity;

public interface ClienteRepository extends JpaRepository<ClienteEntity, Integer> {

    @Override
    @EntityGraph(attributePaths = "telefonesAdicionais")
    List<ClienteEntity> findAll(Sort sort);

    // O filtro usa uma subconsulta para preservar a lista completa no resultado.
    @EntityGraph(attributePaths = "telefonesAdicionais")
    @Query("""
        select c from ClienteEntity c
        where upper(c.nome) like upper(:nome) escape '!'
           or (:digitos is not null and (
               replace(replace(replace(c.telefone, '(', ''), ') ', ''), '-', '') like :digitos
               or exists (select 1 from c.telefonesAdicionais t
                          where replace(replace(replace(t, '(', ''), ') ', ''), '-', '') like :digitos)
           ))
        """)
    List<ClienteEntity> buscar(@Param("nome") String nome, @Param("digitos") String digitos, Sort sort);
}
