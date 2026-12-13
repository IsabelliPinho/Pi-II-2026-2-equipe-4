
package com.gabicake.api.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "cliente")
public class ClienteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 20)
    private String telefone;

    @ElementCollection
    @CollectionTable(name = "cliente_telefone", joinColumns = @JoinColumn(name = "cliente_id"))
    @OrderColumn(name = "ordem")
    @Column(name = "telefone", nullable = false, length = 20)
    private List<String> telefonesAdicionais = new ArrayList<>();

    @Column(nullable = false, length = 120)
    private String rua;

    @Column(name = "num_casa", nullable = false, length = 10)
    private String numCasa;

    @Column(nullable = false, length = 80)
    private String bairro;

    @Column(nullable = false, length = 9)
    private String cep;

    public ClienteEntity() {
    }

    public Integer getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getTelefone() {
        return telefone;
    }

    public void setTelefone(String telefone) {
        this.telefone = telefone;
    }

    public List<String> getTelefones() {
        List<String> numeros = new ArrayList<>();
        numeros.add(telefone);
        numeros.addAll(telefonesAdicionais);
        return List.copyOf(numeros);
    }

    public void setTelefones(List<String> numeros) {
        telefone = numeros.getFirst();
        telefonesAdicionais.clear();
        telefonesAdicionais.addAll(numeros.subList(1, numeros.size()));
    }

    public String getRua() {
        return rua;
    }

    public void setRua(String rua) {
        this.rua = rua;
    }

    public String getNumCasa() {
        return numCasa;
    }

    public void setNumCasa(String numCasa) {
        this.numCasa = numCasa;
    }

    public String getBairro() {
        return bairro;
    }

    public void setBairro(String bairro) {
        this.bairro = bairro;
    }

    public String getCep() {
        return cep;
    }

    public void setCep(String cep) {
        this.cep = cep;
    }
}
