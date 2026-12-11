package com.kevin.fincore;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "security.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "spring.datasource.password=test"
})
@AutoConfigureMockMvc
@Testcontainers
class ConcorrenciaIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MockMvc mockMvc;

    // ---------- helpers ----------

    private int registerStatus(String email) throws Exception {
    return mockMvc.perform(post("/api/users")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"name":"Usuario Teste","email":"%s","password":"SenhaForte123"}
                            """.formatted(email)))
            .andReturn().getResponse().getStatus();
}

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

        // Se você já corrigiu para accessToken na API, troque aqui também.
        return JsonPath.read(body, "$.acessToken");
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

    private int transferStatus(String token, String from, String to, String amount)
            throws Exception {
        return mockMvc.perform(post("/api/transactions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceAccountId":"%s","destinationAccountId":"%s","amount":%s}
                                """.formatted(from, to, amount)))
                .andReturn().getResponse().getStatus();
    }

    private BigDecimal balance(String token, String accountId) throws Exception {
        String body = mockMvc.perform(get("/api/accounts/" + accountId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        Object value = JsonPath.read(body, "$.balance");
        return new BigDecimal(value.toString());
    }

    // Dispara todas as tarefas ao mesmo tempo e devolve os status HTTP.
    private List<Integer> runInParallel(List<Callable<Integer>> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return task.call();
                }));
            }

            ready.await();
            start.countDown();

            List<Integer> results = new ArrayList<>();
            for (Future<Integer> future : futures) {
                // Se houver deadlock, estoura o tempo e o teste falha.
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    // ---------- cenários ----------

    @Test
    void cadastrosSimultaneosComMesmoEmail_geramUmSucessoENoveConflitos() throws Exception {
        String email = "duplicado-" + UUID.randomUUID() + "@teste.com";

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> registerStatus(email));
    }

        List<Integer> statuses = runInParallel(tasks);

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(9);
        assertThat(statuses).doesNotContain(500);
}

    @Test
    void transferenciasSimultaneas_naoGastamMaisQueOSaldo() throws Exception {
        String token = registerAndLogin();
        String contaA = createAccount(token);
        String contaB = createAccount(token);
        deposit(token, contaA, "100.00");

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> transferStatus(token, contaA, contaB, "10.00"));
        }

        List<Integer> statuses = runInParallel(tasks);

        long sucessos = statuses.stream().filter(s -> s == 201).count();
        long recusadas = statuses.stream().filter(s -> s == 422).count();

        assertThat(sucessos).isEqualTo(10);
        assertThat(recusadas).isEqualTo(10);

        assertThat(balance(token, contaA)).isEqualByComparingTo("0.00");
        assertThat(balance(token, contaB)).isEqualByComparingTo("100.00");
    }

    @Test
    void transferenciasCruzadas_naoCausamDeadlockEPreservamOTotal() throws Exception {
        String token = registerAndLogin();
        String contaA = createAccount(token);
        String contaB = createAccount(token);
        deposit(token, contaA, "100.00");
        deposit(token, contaB, "100.00");

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> transferStatus(token, contaA, contaB, "10.00"));
            tasks.add(() -> transferStatus(token, contaB, contaA, "10.00"));
        }

        List<Integer> statuses = runInParallel(tasks);

        // Cada conta envia no máximo 100,00 e começa com 100,00: todas passam.
        assertThat(statuses).allMatch(s -> s == 201);

        BigDecimal total = balance(token, contaA).add(balance(token, contaB));
        assertThat(total).isEqualByComparingTo("200.00");
        assertThat(balance(token, contaA)).isEqualByComparingTo("100.00");
        assertThat(balance(token, contaB)).isEqualByComparingTo("100.00");
    }
}