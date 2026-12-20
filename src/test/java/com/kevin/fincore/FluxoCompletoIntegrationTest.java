package com.kevin.fincore;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "security.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "spring.datasource.password=test"
})
@AutoConfigureMockMvc
@Testcontainers
class FluxoCompletoIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MockMvc mockMvc;

    // ---------- helpers ----------

    private String registerAndLogin() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@teste.com";

        mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Usuario Teste","email":"%s","password":"SenhaForte123"}
                                """.formatted(email)))
                .andExpect(status().isCreated());

        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"SenhaForte123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

               return JsonPath.read(body, "$.accessToken");
    }

    private String createAccount(String token) throws Exception {
        String body = mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        return JsonPath.read(body, "$.id");
    }

    private void deposit(String token, String accountId, String amount) throws Exception {
        mockMvc.perform(post("/api/accounts/" + accountId + "/deposit")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":" + amount + "}"))
                .andExpect(status().isOk());
    }

    private ResultActions transfer(String token, String from, String to, String amount)
            throws Exception {
        return mockMvc.perform(post("/api/transactions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"sourceAccountId":"%s","destinationAccountId":"%s","amount":%s}
                        """.formatted(from, to, amount)));
    }

    // ---------- cenários ----------

    @Test
    void fluxoCompleto_transferenciaEExtrato() throws Exception {
        String token = registerAndLogin();
        String contaA = createAccount(token);
        String contaB = createAccount(token);

        deposit(token, contaA, "100.00");

        transfer(token, contaA, contaB, "30.00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("OUTGOING"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/api/accounts/" + contaA)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(70.0));

        mockMvc.perform(get("/api/accounts/" + contaB)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(30.0));

        // Extrato da origem: saída
        mockMvc.perform(get("/api/accounts/" + contaA + "/transactions")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].type").value("OUTGOING"));

        // Extrato do destino: entrada
        mockMvc.perform(get("/api/accounts/" + contaB + "/transactions")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("INCOMING"));
    }

    @Test
    void semToken_retorna401() throws Exception {
        mockMvc.perform(get("/api/accounts"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void saldoInsuficiente_retorna422() throws Exception {
        String token = registerAndLogin();
        String contaA = createAccount(token);
        String contaB = createAccount(token);

        deposit(token, contaA, "10.00");

        transfer(token, contaA, contaB, "50.00")
            .andExpect(status().isUnprocessableContent());

        mockMvc.perform(get("/api/accounts/" + contaA)
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.balance").value(10.0));
    }

    @Test
    void contaDeOutroUsuario_retorna404() throws Exception {
        String tokenDono = registerAndLogin();
        String tokenOutro = registerAndLogin();

        String contaDono = createAccount(tokenDono);
        String contaOutro = createAccount(tokenOutro);

        deposit(tokenDono, contaDono, "100.00");

        // Ver a conta
        mockMvc.perform(get("/api/accounts/" + contaDono)
                        .header("Authorization", "Bearer " + tokenOutro))
                .andExpect(status().isNotFound());

        // Ver o extrato
        mockMvc.perform(get("/api/accounts/" + contaDono + "/transactions")
                        .header("Authorization", "Bearer " + tokenOutro))
                .andExpect(status().isNotFound());

        // Depositar
        mockMvc.perform(post("/api/accounts/" + contaDono + "/deposit")
                        .header("Authorization", "Bearer " + tokenOutro)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10.00}"))
                .andExpect(status().isNotFound());

        // Transferir a partir da conta alheia
        transfer(tokenOutro, contaDono, contaOutro, "10.00")
                .andExpect(status().isNotFound());
    }

    @Test
    void periodoInvertidoEDataInvalida_retornam400() throws Exception {
        String token = registerAndLogin();
        String conta = createAccount(token);

        mockMvc.perform(get("/api/accounts/" + conta + "/transactions")
                        .param("startDate", "2026-12-31")
                        .param("endDate", "2026-12-01")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/accounts/" + conta + "/transactions")
                        .param("startDate", "abc")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }
    @Test
        void documentacaoOpenApi_estaDisponivelSemToken() throws Exception {
                mockMvc.perform(get("/v3/api-docs"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.info.title").value("FinCore API"));
}
}
