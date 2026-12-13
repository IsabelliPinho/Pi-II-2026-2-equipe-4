package com.gabicake.api.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.gabicake.api.dto.UsuarioCadastroRequestDTO;
import com.gabicake.api.dto.UsuarioResponseDTO;
import com.gabicake.api.service.UsuarioService;

@RestController
@RequestMapping("/usuarios")
public class UsuarioController {

    private final UsuarioService service;

    public UsuarioController(UsuarioService service) {
        this.service = service;
    }

    // POST /usuarios/cadastro
    // Só o gerente pode cadastrar usuários: a regra está em RegrasDeAcesso (checada pelo AuthInterceptor).
    @PostMapping("/cadastro")
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponseDTO cadastrar(@RequestBody UsuarioCadastroRequestDTO dto) {
        return service.cadastrar(dto);
    }
}