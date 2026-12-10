package com.adote_me.api.cadastro;

import com.adote_me.api.cadastro.documentation.CadastroApi;
import com.adote_me.api.cadastro.dto.CadastroRequest;
import com.adote_me.api.cadastro.dto.CadastroResponse;
import com.adote_me.api.cadastro.service.CadastroService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/ongs")
@RequiredArgsConstructor
public class CadastroController implements CadastroApi {

    private final CadastroService cadastroService;

    @Override
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CadastroResponse> cadastrarOng(@RequestBody @Valid CadastroRequest request){
        CadastroResponse response = cadastroService.cadastrar(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

}
