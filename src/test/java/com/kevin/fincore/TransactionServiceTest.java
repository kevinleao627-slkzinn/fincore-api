package com.kevin.fincore;

import com.kevin.fincore.account.entity.Account;
import com.kevin.fincore.account.entity.AccountStatus;
import com.kevin.fincore.account.exception.AccountNotFoundException;
import com.kevin.fincore.account.repository.AccountRepository;
import com.kevin.fincore.common.exception.BusinessRuleException;
import com.kevin.fincore.transaction.dto.TransactionRequest;
import com.kevin.fincore.transaction.dto.TransactionResponse;
import com.kevin.fincore.transaction.dto.TransactionType;
import com.kevin.fincore.transaction.entity.Transaction;
import com.kevin.fincore.transaction.entity.TransactionStatus;
import com.kevin.fincore.transaction.repository.TransactionRepository;
import com.kevin.fincore.transaction.service.TransactionService;
import com.kevin.fincore.user.entity.User;

import org.junit.jupiter.api.BeforeEach; // Responsavel por executar um método antes de cada teste, permitindo configurar o estado inicial necessário para os testes subsequentes.
import org.junit.jupiter.api.Test; // Responsavel por marcar um método como um caso de teste, permitindo que o framework de teste execute esse método durante a execução dos testes.
import org.junit.jupiter.api.extension.ExtendWith; // Responsavel por estender a funcionalidade de um teste, permitindo adicionar comportamentos adicionais, como injeção de dependências ou configuração de contexto, antes da execução dos testes.
import org.mockito.InjectMocks; // Responsavel por criar uma instância da classe de teste e injetar automaticamente os objetos simulados (mocks) nas dependências da classe, permitindo testar o comportamento da classe em isolamento.
import org.mockito.Mock; // Responsavel por criar objetos simulados (mocks) para as dependências da classe de teste, permitindo controlar o comportamento dessas dependências durante a execução dos testes.
import org.mockito.junit.jupiter.MockitoExtension; // Responsavel por integrar o Mockito com o JUnit 5, permitindo a utilização de anotações do Mockito, como @Mock e @InjectMocks, para criar e gerenciar objetos simulados durante a execução dos testes.
import org.springframework.test.util.ReflectionTestUtils; // Responsavel por fornecer utilitários para acessar e modificar campos privados de objetos durante os testes, permitindo testar o comportamento interno de uma classe sem a necessidade de expor métodos públicos adicionais.

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat; // Responsavel por asserções mais legíveis e poderosas
import static org.assertj.core.api.Assertions.assertThatThrownBy; // Responsavel por asserções de exceções, permitindo verificar se uma exceção específica foi lançada durante a execução de um bloco de código.
import static org.mockito.ArgumentMatchers.any; // Responsavel por criar correspondências de argumentos genéricas para métodos simulados, permitindo que qualquer valor seja aceito como argumento durante a verificação de chamadas de método.
import static org.mockito.Mockito.never; // Responsavel por verificar se um método simulado nunca foi chamado durante a execução do teste.
import static org.mockito.Mockito.verify; // Responsavel por verificar se um método simulado foi chamado com os argumentos esperados durante a execução do teste.
import static org.mockito.Mockito.when; // Responsavel por definir o comportamento esperado de métodos simulados, permitindo especificar o valor de retorno ou a ação a ser executada quando um método simulado for chamado com determinados argumentos.

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest { // Responsavel por testar a classe TransactionService, que é responsável por gerenciar transações financeiras entre contas.

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private TransactionService transactionService;

    private UUID userId;
    private Account source;
    private Account destination;

    @BeforeEach
    void setUp() { // Responsavel por configurar o estado inicial necessário para os testes, criando contas de origem e destino com saldos e status específicos.
        userId = UUID.randomUUID();
        source = createAccount(userId, "100.00", AccountStatus.ACTIVE);
        destination = createAccount(UUID.randomUUID(), "0.00", AccountStatus.ACTIVE);
    }

    // ---------- helpers ----------

    private Account createAccount(UUID ownerId, String balance, AccountStatus status) { // Responsavel por criar uma instância de Account com os valores fornecidos, incluindo o ID do proprietário, saldo e status da conta, utilizando ReflectionTestUtils para definir os campos privados da classe Account.
        User user = new User();
        ReflectionTestUtils.setField(user, "id", ownerId);

        Account account = new Account();
        ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(account, "user", user);
        ReflectionTestUtils.setField(account, "balance", new BigDecimal(balance));
        ReflectionTestUtils.setField(account, "status", status);
        return account;
    }
    
    private void mockLocks() { // Responsavel por simular o comportamento do repositório de contas, retornando as contas de origem e destino com bloqueio pessimista quando os métodos findByIdWithLock forem chamados, permitindo testar o serviço de transações sem acessar o banco de dados real.
        when(accountRepository.findByIdWithLock(source.getId()))
                .thenReturn(Optional.of(source));
        when(accountRepository.findByIdWithLock(destination.getId()))
                .thenReturn(Optional.of(destination));
    }

    private TransactionRequest request(String amount) { // Responsavel por criar uma instância de TransactionRequest com os IDs das contas de origem e destino, bem como o valor da transação fornecido, convertendo o valor para BigDecimal.
        return new TransactionRequest(
                source.getId(), destination.getId(), new BigDecimal(amount));
    }

    // ---------- caso de sucesso ----------

    @Test
    void deveTransferirEAtualizarSaldos() { // Responsavel por testar o cenário de sucesso da transferência de saldo entre contas, verificando se os saldos das contas de origem e destino foram atualizados corretamente após a execução do método createTransaction do serviço de transações.
        mockLocks();
        when(transactionRepository.save(any(Transaction.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        TransactionResponse response =
                transactionService.createTransaction(request("30.00"), userId);

        assertThat(source.getBalance()).isEqualByComparingTo("70.00");
        assertThat(destination.getBalance()).isEqualByComparingTo("30.00");
        assertThat(response.amount()).isEqualByComparingTo("30.00");
        assertThat(response.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(response.type()).isEqualTo(TransactionType.OUTGOING);
    }

    @Test
    void devePermitirTransferirTodoOSaldo() { // Responsavel por testar o cenário em que todo o saldo da conta de origem é transferido para a conta de destino, verificando se os saldos das contas foram atualizados corretamente após a execução do método createTransaction do serviço de transações.
        mockLocks();
        when(transactionRepository.save(any(Transaction.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        transactionService.createTransaction(request("100.00"), userId);

        assertThat(source.getBalance()).isEqualByComparingTo("0.00");
        assertThat(destination.getBalance()).isEqualByComparingTo("100.00");
    }

    // ---------- regras de negócio ----------

    @Test
    void deveRecusarSaldoInsuficiente() {
        mockLocks();

        assertThatThrownBy(() ->
                transactionService.createTransaction(request("100.01"), userId))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Saldo insuficiente");

        assertThat(source.getBalance()).isEqualByComparingTo("100.00");
        assertThat(destination.getBalance()).isEqualByComparingTo("0.00");
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void deveRecusarValorZero() {
        assertThatThrownBy(() ->
                transactionService.createTransaction(request("0.00"), userId))
                .isInstanceOf(BusinessRuleException.class);

        verify(transactionRepository, never()).save(any());
    }

    @Test
    void deveRecusarValorNegativo() {
        assertThatThrownBy(() ->
                transactionService.createTransaction(request("-5.00"), userId))
                .isInstanceOf(BusinessRuleException.class);

        verify(transactionRepository, never()).save(any());
    }

    @Test
    void deveRecusarTransferenciaParaMesmaConta() {
        TransactionRequest sameAccount = new TransactionRequest(
                source.getId(), source.getId(), new BigDecimal("10.00"));

        assertThatThrownBy(() ->
                transactionService.createTransaction(sameAccount, userId))
                .isInstanceOf(BusinessRuleException.class);

        verify(transactionRepository, never()).save(any());
    }

    @Test
    void deveRecusarContaDeOrigemBloqueada() {
        source = createAccount(userId, "100.00", AccountStatus.BLOCKED);
        mockLocks();

        assertThatThrownBy(() ->
                transactionService.createTransaction(request("10.00"), userId))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ativas");

        verify(transactionRepository, never()).save(any());
    }

    @Test
    void deveRecusarContaDeDestinoEncerrada() {
        destination = createAccount(UUID.randomUUID(), "0.00", AccountStatus.CLOSED);
        mockLocks();

        assertThatThrownBy(() ->
                transactionService.createTransaction(request("10.00"), userId))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ativas");

        verify(transactionRepository, never()).save(any());
    }

    // ---------- propriedade e existência ----------

    @Test
    void deveRetornarNaoEncontradaQuandoOrigemPertenceAOutroUsuario() {
        mockLocks();
        UUID outroUsuario = UUID.randomUUID();

        assertThatThrownBy(() ->
                transactionService.createTransaction(request("10.00"), outroUsuario))
                .isInstanceOf(AccountNotFoundException.class);

        assertThat(source.getBalance()).isEqualByComparingTo("100.00");
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void deveRetornarNaoEncontradaQuandoDestinoNaoExiste() {
        UUID destinoInexistente = UUID.randomUUID();
        when(accountRepository.findByIdWithLock(any(UUID.class)))
                .thenReturn(Optional.empty());

        TransactionRequest req = new TransactionRequest(
                source.getId(), destinoInexistente, new BigDecimal("10.00"));

        assertThatThrownBy(() ->
                transactionService.createTransaction(req, userId))
                .isInstanceOf(AccountNotFoundException.class);

        verify(transactionRepository, never()).save(any());
    }
}
