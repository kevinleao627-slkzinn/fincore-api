package com.kevin.fincore.user.controller;

import com.kevin.fincore.config.OpenApiConfig;
import com.kevin.fincore.user.dto.CreateUserRequest;
import com.kevin.fincore.user.dto.UserResponse;
import com.kevin.fincore.user.service.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Usuários", description = "Cadastro e perfil do usuário")
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // Cadastra um novo usuário (rota pública).
    @Operation(
        summary = "Cadastrar usuário",
        description = "Cria um usuário. O e-mail deve ser único e a senha é armazenada como hash BCrypt.")
    @ApiResponse(responseCode = "201", description = "Usuário criado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "409", description = "E-mail já cadastrado")
    @PostMapping
    public ResponseEntity<UserResponse> createUser(
            @Valid @RequestBody CreateUserRequest request) {

        UserResponse userResponse = userService.createUser(request);

        return new ResponseEntity<>(userResponse, HttpStatus.CREATED);
    }

    // Retorna o perfil do usuário autenticado.
    @Operation(summary = "Consultar meu perfil")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @ApiResponse(responseCode = "200", description = "Perfil retornado")
    @ApiResponse(responseCode = "401", description = "Token ausente ou inválido")
    @ApiResponse(responseCode = "404", description = "Usuário não encontrado")
    @GetMapping("/me")
    public ResponseEntity<UserResponse> getMyProfile(
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());

        UserResponse response = userService.getMyProfile(userId);

        return ResponseEntity.ok(response);
    }
}
