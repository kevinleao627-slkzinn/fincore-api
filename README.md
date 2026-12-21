<div align="center">

# 🏦 FinCore API

**Núcleo de uma aplicação bancária simulada, construído com foco em segurança, consistência de dados e concorrência.**

![CI](https://github.com/kevinleao627-slkzinn/fincore-api/actions/workflows/ci.yml/badge.svg)
![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-336791?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![OpenAPI](https://img.shields.io/badge/OpenAPI-Swagger-85EA2D?logo=swagger&logoColor=black)

</div>

---

## 📌 Sobre o projeto

O **FinCore API** é uma API REST que simula o núcleo de um backend bancário: cadastro de usuários, autenticação, contas, depósitos, transferências entre contas e extrato com paginação e filtro por período.

O objetivo não é apenas "fazer funcionar", e sim tratar os problemas que sistemas financeiros realmente enfrentam:

- **Duas transferências ao mesmo tempo** a partir da mesma conta não podem gastar o mesmo saldo duas vezes.
- **Transferências cruzadas** (A→B e B→A simultâneas) não podem travar o sistema (deadlock).
- **Cadastros simultâneos com o mesmo e-mail** devem resultar em um único usuário, com erro limpo (`409`) para os demais.
- **Um usuário nunca pode enxergar ou movimentar contas de outro.**

Cada uma dessas garantias é validada por **testes automatizados com PostgreSQL real** (Testcontainers), que rodam a cada push no GitHub Actions.

> ⚠️ **Aviso:** projeto com finalidade exclusivamente educacional e de portfólio. Não é um banco real e não deve ser usado para movimentar dinheiro nem armazenar dados financeiros reais.

---

## 🖼️ Demonstração

Documentação interativa gerada com OpenAPI (Swagger UI), disponível em `http://localhost:8080/swagger-ui.html`:

![Swagger UI do FinCore API](docs/swagger.png)

---

## ✨ Funcionalidades

| Área | O que está implementado |
|---|---|
| **Usuários** | Cadastro com validação, e-mail único e normalizado, senha com hash **BCrypt**, consulta do próprio perfil |
| **Autenticação** | Login por e-mail e senha, token **JWT** (HS256), sessões *stateless* |
| **Contas** | Criação e listagem de contas do usuário logado, consulta individual com verificação de propriedade, status (`ACTIVE`, `BLOCKED`, `CLOSED`) |
| **Depósitos** | Depósito com bloqueio da conta e validação de valor e status |
| **Transferências** | Débito e crédito atômicos, validação de saldo, valor e status das contas, bloqueio pessimista ordenado |
| **Extrato** | Entradas e saídas (`INCOMING` / `OUTGOING`), paginação, filtro por período, ordenação da mais recente para a mais antiga |
| **Erros** | Tratamento global com respostas padronizadas (`400`, `401`, `404`, `409`, `422`) |
| **Banco de dados** | Migrações versionadas com **Flyway**, índices e `CHECK` constraints |
| **Documentação** | OpenAPI / Swagger UI com autenticação Bearer integrada |

---

## 🧠 Decisões técnicas

Esta é a parte mais importante do projeto: os problemas encontrados e como foram resolvidos.

### 1. Concorrência: bloqueio pessimista

Ler o saldo, conferir e gravar o novo valor são passos separados. Com várias requisições simultâneas, todas poderiam ler `100,00` ao mesmo tempo e todas seriam aprovadas.

**Solução:** as contas envolvidas são carregadas com `SELECT ... FOR UPDATE` (`@Lock(PESSIMISTIC_WRITE)`) dentro de uma transação. As operações sobre a mesma conta passam a ser executadas em fila, e como o bloqueio acontece no banco, a garantia vale mesmo com várias instâncias da aplicação.

### 2. Deadlock: ordem fixa de bloqueio

Se a transferência A→B bloqueasse A e depois B, enquanto B→A bloqueasse B e depois A, as duas ficariam esperando uma pela outra.

**Solução:** as contas são sempre bloqueadas **na mesma ordem** (pelo menor UUID primeiro), independentemente de quem é origem ou destino.

### 3. Integridade em camadas

A regra de saldo não depende de um único ponto:

1. **Bean Validation** barra valores inválidos na entrada.
2. **Service** aplica as regras de negócio (saldo, status, propriedade).
3. **Banco de dados** é a última barreira: `CHECK (balance >= 0)`, `CHECK (amount > 0)` e `CHECK (source_account_id <> destination_account_id)`.

### 4. Autorização por propriedade (sem vazar informação)

O `userId` vem sempre do `sub` do JWT, nunca da requisição. Acessar uma conta de outro usuário retorna `404`, o mesmo que uma conta inexistente, para não revelar quais contas existem.

### 5. Condição de corrida no cadastro

`existsByEmail` seguido de `save` deixa uma janela entre a verificação e a gravação. A constraint `UNIQUE` do banco impede a duplicata, e a violação é capturada (`saveAndFlush` + `DataIntegrityViolationException`) e convertida em `409 Conflict` em vez de `500`.

### 6. Outras decisões

- **`BigDecimal`** para dinheiro, nunca `double`.
- **UUID** como identificador técnico.
- **DTOs** em todas as respostas; entidades JPA nunca são expostas.
- **Segredos** (senha do banco, chave JWT) fora do código, em variáveis de ambiente.
- **`ddl-auto=validate`**: o schema é controlado pelo Flyway, e o Hibernate apenas confere se as entidades estão alinhadas.

---

## 🧪 Testes

O projeto tem **19 testes automatizados**:

| Tipo | Quantidade | O que cobre |
|---|---|---|
| **Unitários** (JUnit 5 + Mockito) | 10 | Regras de negócio das transferências: saldo insuficiente, valor zero ou negativo, mesma conta, conta bloqueada ou encerrada, conta de outro usuário, conta inexistente |
| **Integração** (Testcontainers + MockMvc) | 6 | Fluxo completo (cadastro → login → conta → depósito → transferência → extrato), `401` sem token, `404` ao acessar conta alheia, `422` por saldo insuficiente, `400` em parâmetros inválidos, disponibilidade da documentação OpenAPI |
| **Concorrência** (Testcontainers) | 3 | 20 transferências simultâneas da mesma conta (só 10 passam, saldo nunca negativo), transferências cruzadas sem deadlock com total preservado, 10 cadastros simultâneos com o mesmo e-mail (1 `201` e 9 `409`) |

Os testes de integração sobem um **PostgreSQL descartável em Docker**, executam as migrações Flyway e chamam os endpoints reais com JWT. Não dependem do seu banco local.

---

## 🛠️ Tecnologias

| Tecnologia | Uso |
|---|---|
| **Java 21** | Linguagem |
| **Spring Boot 4.1** | Framework da aplicação |
| **Spring Web MVC** | API REST |
| **Spring Data JPA / Hibernate** | Persistência |
| **Spring Security + OAuth2 Resource Server** | Proteção dos endpoints e validação de JWT |
| **PostgreSQL 18** | Banco de dados relacional |
| **Flyway** | Migrações versionadas |
| **springdoc-openapi** | Documentação OpenAPI / Swagger UI |
| **JUnit 5, Mockito, AssertJ** | Testes unitários |
| **Testcontainers** | Testes de integração com PostgreSQL real |
| **Docker Compose** | Banco de dados local |
| **GitHub Actions** | Integração contínua |
| **Maven Wrapper** | Build sem instalação global do Maven |

---

## 🏗️ Arquitetura

Monólito modular organizado **por funcionalidade** (*package by feature*), com separação de responsabilidades em camadas.

```text
com.kevin.fincore/
├── auth/          # login e geração de token
├── user/          # cadastro e perfil
├── account/       # contas, depósitos
├── transaction/   # transferências e extrato
├── security/      # configuração e geração de JWT
├── config/        # SecurityConfig, OpenApiConfig
└── common/
    └── exception/ # exceções e GlobalExceptionHandler
```

Cada módulo segue o padrão `controller → service → repository → entity`, com DTOs na borda da API.

### Modelo de dados

```text
users 1 ────< accounts 1 ────< transactions (origem)
                       1 ────< transactions (destino)
```

---

## 📡 Endpoints

| Método | Endpoint | Acesso | Descrição |
|---|---|---|---|
| `POST` | `/api/users` | Público | Cadastrar usuário |
| `POST` | `/api/auth/login` | Público | Autenticar e obter JWT |
| `GET` | `/api/users/me` | 🔒 JWT | Consultar o próprio perfil |
| `POST` | `/api/accounts` | 🔒 JWT | Criar conta |
| `GET` | `/api/accounts` | 🔒 JWT | Listar minhas contas |
| `GET` | `/api/accounts/{id}` | 🔒 JWT | Consultar uma conta |
| `POST` | `/api/accounts/{id}/deposit` | 🔒 JWT | Depositar na conta |
| `GET` | `/api/accounts/{id}/transactions` | 🔒 JWT | Extrato (paginado, com filtro de período) |
| `POST` | `/api/transactions` | 🔒 JWT | Realizar transferência |
| `GET` | `/actuator/health` | Público | Saúde da aplicação |

### Códigos de resposta

| Código | Quando |
|---|---|
| `400` | Dados inválidos, período invertido, parâmetro malformado |
| `401` | Token ausente, inválido ou credenciais incorretas |
| `404` | Recurso inexistente **ou pertencente a outro usuário** |
| `409` | E-mail já cadastrado |
| `422` | Regra de negócio violada (saldo insuficiente, mesma conta, conta inativa) |

---

## 🚀 Como executar

### Pré-requisitos

- **JDK 21**
- **Docker Desktop** (aberto e em execução)
- **Git**
- Insomnia, Postman ou o próprio Swagger UI para testar

O Maven **não** precisa estar instalado: o projeto usa o Maven Wrapper.

### Passo 1: clonar o repositório

```bash
git clone https://github.com/kevinleao627-slkzinn/fincore-api.git
cd fincore-api
```

### Passo 2: criar o arquivo `.env`

Na raiz do projeto, crie um arquivo chamado `.env`:

```env
DB_PASSWORD=defina_uma_senha_local
```

> 🔐 O `.env` está no `.gitignore`. **Nunca** publique senhas ou segredos no repositório.

### Passo 3: gerar o segredo do JWT

O segredo é uma chave aleatória de 32 bytes codificada em Base64.

**Windows (PowerShell):**

```powershell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$jwtSecret = [Convert]::ToBase64String($bytes)
$rng.Dispose()
$jwtSecret
```

**Linux / macOS:**

```bash
openssl rand -base64 32
```

Guarde o valor gerado para o passo 5.

### Passo 4: subir o PostgreSQL

```bash
docker compose up -d
docker compose ps
```

O banco fica disponível em `localhost:5432` (banco `fincore_db`, usuário `fincore`).

### Passo 5: definir as variáveis de ambiente

O Docker Compose lê o `.env`, mas a aplicação Java **não**. Defina as variáveis no mesmo terminal em que vai executá-la, usando **a mesma senha do `.env`**.

**Windows (PowerShell):**

```powershell
$env:DB_PASSWORD="defina_uma_senha_local"
$env:JWT_SECRET="COLE_AQUI_O_SEGREDO_GERADO"
```

**Linux / macOS:**

```bash
export DB_PASSWORD="defina_uma_senha_local"
export JWT_SECRET="COLE_AQUI_O_SEGREDO_GERADO"
```

### Passo 6: executar a aplicação

**Windows:**

```powershell
.\mvnw.cmd spring-boot:run
```

**Linux / macOS:**

```bash
./mvnw spring-boot:run
```

Na primeira execução, o Flyway cria as tabelas automaticamente. Procure no log por:

```text
Migrating schema "public" to version "1 - criar tabelas"
```

A API estará em **http://localhost:8080** e o Swagger UI em **http://localhost:8080/swagger-ui.html**.

### Passo 7: testar pelo Swagger UI

1. Abra `http://localhost:8080/swagger-ui.html`.
2. Execute `POST /api/users` para cadastrar um usuário.
3. Execute `POST /api/auth/login` e copie o `accessToken` da resposta.
4. Clique em **Authorize** e cole o token (sem a palavra `Bearer`).
5. Crie duas contas com `POST /api/accounts`.
6. Deposite em uma delas, faça uma transferência e consulte o extrato.

### Encerrar

Pare a aplicação com `Ctrl + C` e o banco com:

```bash
docker compose down
```

Os dados são preservados no volume do Docker. Evite `docker compose down -v`, que **apaga** o volume e todos os dados.

---

## 🔌 Exemplo de uso (cURL)

**1. Cadastrar usuário**

```bash
curl -X POST http://localhost:8080/api/users \
  -H "Content-Type: application/json" \
  -d '{"name":"Maria Silva","email":"maria@exemplo.com","password":"SenhaForte123"}'
```

**2. Login**

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"maria@exemplo.com","password":"SenhaForte123"}'
```

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 3600
}
```

**3. Criar conta e depositar**

```bash
curl -X POST http://localhost:8080/api/accounts \
  -H "Authorization: Bearer SEU_TOKEN"

curl -X POST http://localhost:8080/api/accounts/ID_DA_CONTA/deposit \
  -H "Authorization: Bearer SEU_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"amount": 100.00}'
```

**4. Transferir**

```bash
curl -X POST http://localhost:8080/api/transactions \
  -H "Authorization: Bearer SEU_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
        "sourceAccountId": "ID_DA_CONTA_A",
        "destinationAccountId": "ID_DA_CONTA_B",
        "amount": 30.00
      }'
```

```json
{
  "id": "…",
  "sourceAccountId": "…",
  "destinationAccountId": "…",
  "amount": 30.00,
  "type": "OUTGOING",
  "status": "COMPLETED",
  "createdAt": "2026-12-21T14:00:00"
}
```

**5. Extrato com paginação e período**

```bash
curl "http://localhost:8080/api/accounts/ID_DA_CONTA/transactions?page=0&size=10&startDate=2026-12-01&endDate=2026-12-31" \
  -H "Authorization: Bearer SEU_TOKEN"
```

Parâmetros opcionais: `page` (padrão `0`), `size` (padrão `10`, máximo `100`), `startDate` e `endDate` no formato `yyyy-MM-dd`.

---

## ✅ Executando os testes

Com o **Docker Desktop aberto**:

```bash
./mvnw clean test        # Linux / macOS
.\mvnw.cmd clean test    # Windows
```

Não é necessário subir o `docker compose` nem definir variáveis: os testes de integração criam o próprio PostgreSQL. Na primeira execução, o Docker baixa a imagem do banco, então leva mais tempo.

Para rodar uma classe específica:

```bash
./mvnw test -Dtest=TransactionServiceTest
./mvnw test -Dtest=ConcorrenciaIntegrationTest
```

---

## 🗺️ Próximos passos

- [ ] **Idempotência** nas transferências (chave de idempotência para evitar duplicidade em requisições repetidas)
- [ ] Registrar **depósitos** como movimentações no extrato
- [ ] Teste de concorrência combinando depósito e transferência na mesma conta
- [ ] Testes de integração compartilhando um único container para reduzir o tempo da suíte
- [ ] Refresh token e controle de expiração
- [ ] Logs estruturados e métricas

---

## 👨‍💻 Autor

**Kevin Leão**, estudante de Engenharia de Computação com foco em Inteligência Artificial, interessado em desenvolvimento backend, arquitetura de software e construção de APIs.

- GitHub: [@kevinleao627-slkzinn](https://github.com/kevinleao627-slkzinn)
- LinkedIn: [Kevin Leão](https://www.linkedin.com/in/kevin-le%C3%A3o-5033382ab/)

---

<div align="center">

**FinCore API**: construindo um backend financeiro do zero.

</div>
