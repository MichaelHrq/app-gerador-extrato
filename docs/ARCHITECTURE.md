# Arquitetura Técnica — `app-gerador-extrato`

Documento mestre de arquitetura e contratos da **Issue #1** para implementação paralela e sem conflitos entre **Back-end (Issue #2)**, **Front-end (Issue #3)**, **QA (Issue #4)** e **Documentação (Issue #5)**.

---

## 1. Visão Geral e Stack Aprovada

Aplicativo Android **100% offline** para emissão de **Orçamentos** e **Recibos** em PDF A4 com **QR Code PIX estático (BR Code / EMV)**, controle de vendas do dia/mês (somando exclusivamente **Recibos**) e compartilhamento nativo gratuito via **WhatsApp**.

| Camada / Recurso | Tecnologia | Versão / Escopo |
|---|---|---|
| Linguagem & Concorrência | Kotlin + Coroutines / Flow | Kotlin `2.1.0`, `minSdk 26`, `targetSdk 35` |
| Interface Gráfica | Jetpack Compose + Material 3 | Compose BOM `2024.12.01` |
| Navegação | Navigation Compose | `2.8.0` |
| Persistência Local | Room (SQLite 100% offline via KSP) | `2.6.1` |
| QR Code PIX | Payload EMV próprio + `com.google.zxing:core` | `3.5.3` (apenas matriz/bitmap, sem câmera) |
| Motor de PDF A4 | `android.graphics.pdf.PdfDocument` | Nativo do Android SDK (`595 x 842 pt`) |
| Compartilhamento WhatsApp | `Intent.ACTION_SEND` + `androidx.core.content.FileProvider` | Nativo do Android SDK (custo zero) |
| Injeção de Dependências | `AppContainer` manual + `java.util.ServiceLoader` | Nativo da JDK (sem Hilt/Dagger) |

---

## 2. Estrutura de Pastas e Divisão Sem Conflitos (`#2` vs `#3`)

```text
app-gerador-extrato/
├── docs/
│   └── ARCHITECTURE.md                              # [Issue #1] Especificação arquitetural
├── gradle/
│   └── libs.versions.toml                           # [Issue #1] Catálogo central de dependências
├── app/
│   ├── build.gradle.kts                             # [Issue #1] Configuração Android/Compose/Room/KSP
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml                  # [Issue #1] Sem INTERNET, FileProvider e <queries> WhatsApp
│       │   ├── res/xml/file_paths.xml               # [Issue #1] Escopos seguros filesDir/pdfs e cacheDir/pdfs
│       │   ├── resources/META-INF/services/         # [Issue #2] Registro ServiceLoader do RoomAppContainerFactory
│       │   └── java/com/michaelhrq/geradorextrato/
│       │       ├── domain/                          # [Issue #1 - CONGELADO] Modelos, erros e interfaces de repositório
│       │       │   ├── error/DomainException.kt
│       │       │   ├── model/
│       │       │   │   ├── ActivityItem.kt
│       │       │   │   ├── Client.kt
│       │       │   │   ├── CompanyProfile.kt
│       │       │   │   ├── DashboardSummary.kt
│       │       │   │   ├── DocumentType.kt
│       │       │   │   └── ServiceRecord.kt
│       │       │   └── repository/
│       │       │       ├── ActivityRepository.kt
│       │       │       ├── ClientRepository.kt
│       │       │       ├── CompanyProfileRepository.kt
│       │       │       └── ServiceRepository.kt
│       │       ├── di/
│       │       │   ├── AppContainer.kt              # [Issue #1 - CONGELADO] Interfaces AppContainer e AppContainerFactory
│       │       │   └── impl/                        # [Issue #2 - EXCLUSIVO BACK-END] RoomAppContainer + Factory
│       │       ├── navigation/
│       │       │   └── AppDestination.kt            # [Issue #1 - CONGELADO] Rotas declarativas do Navigation Compose
│       │       ├── pix/
│       │       │   ├── PixPayloadGenerator.kt       # [Issue #1 - CONGELADO] Interface EMV + CRC16
│       │       │   ├── QrCodeBitmapGenerator.kt     # [Issue #1 - CONGELADO] Interface QR Code -> Bitmap
│       │       │   └── impl/                        # [Issue #2 - EXCLUSIVO BACK-END] EmvPixPayloadGenerator, ZxingQrCodeBitmapGenerator
│       │       ├── pdf/
│       │       │   ├── ServicePdfGenerator.kt       # [Issue #1 - CONGELADO] Interface PDF A4
│       │       │   └── impl/                        # [Issue #2 - EXCLUSIVO BACK-END] AndroidServicePdfGenerator
│       │       ├── data/                            # [Issue #2 - EXCLUSIVO BACK-END] Room Database, Entities, DAOs e Repositories
│       │       │   ├── local/
│       │       │   │   ├── AppDatabase.kt
│       │       │   │   ├── entity/
│       │       │   │   └── dao/
│       │       │   └── repository/
│       │       ├── share/
│       │       │   ├── WhatsAppPdfSharer.kt         # [Issue #1 - CONGELADO] Interface de envio WhatsApp
│       │       │   └── impl/                        # [Issue #3 - EXCLUSIVO FRONT-END] AndroidWhatsAppPdfSharer
│       │       └── ui/                              # [Issue #3 - EXCLUSIVO FRONT-END] MainActivity, Theme, NavHost, ViewModels e Telas
│       │           ├── MainActivity.kt
│       │           ├── theme/
│       │           ├── components/
│       │           └── screens/
│       │               ├── dashboard/
│       │               ├── profile/
│       │               ├── clients/
│       │               ├── activities/
│       │               ├── service/
│       │               └── confirmation/
│       └── test/java/com/michaelhrq/geradorextrato/
│           ├── backend/                             # [Issue #2 / #4] Testes unitários de validação, somas, PIX e CRC16
│           └── frontend/                            # [Issue #3 / #4] Testes unitários de ViewModel e formatação de UI
```

### Matriz de Propriedade de Arquivos (Zero Conflito de Merge)

| Responsável | Branch | Pastas que PODE criar/editar | Pastas PROIBIDAS de alterar |
|---|---|---|---|
| **Arquiteto (#1)** | `chore/1-arquitetura-contratos` | Raiz Gradle, `AndroidManifest.xml`, `domain/`, `navigation/`, contratos raiz de `di/`, `pix/`, `pdf/`, `share/`, `docs/ARCHITECTURE.md` | Nenhuma implementação |
| **Back-end (#2)** | `feat/2-persistencia-pix-pdf` | `data/**`, `di/impl/**`, `pix/impl/**`, `pdf/impl/**`, `resources/META-INF/services/**`, `test/.../backend/**`, `androidTest/.../backend/**` | `ui/**`, `share/impl/**`, contratos da Issue #1 |
| **Front-end (#3)** | `feat/3-telas-compose-whatsapp` | `ui/**` (incluindo `ui/MainActivity.kt`), `share/impl/**`, `test/.../frontend/**`, `androidTest/.../frontend/**` | `data/**`, `di/impl/**`, `pix/impl/**`, `pdf/impl/**`, contratos da Issue #1 |

### Como `#2` e `#3` se conectam sem tocar no mesmo arquivo (`ServiceLoader`)

```mermaid
flowchart LR
    UI["MainActivity (Issue #3)"] --> SL["ServiceLoader.load(AppContainerFactory)"]
    SL -- "Após merge com #2" --> ROOM["RoomAppContainerFactory (Issue #2)"]
    SL -- "Branch #3 isolada" --> FAKE["InMemoryPreviewContainer (fallback local em ui/)"]
    ROOM --> CONT["AppContainer (Issue #1)"]
    FAKE --> CONT
```

1. **No Back-end (#2):** implementar `com.michaelhrq.geradorextrato.di.impl.RoomAppContainerFactory : AppContainerFactory` (com construtor vazio público) e criar o arquivo texto `app/src/main/resources/META-INF/services/com.michaelhrq.geradorextrato.di.AppContainerFactory` contendo apenas a linha:
   `com.michaelhrq.geradorextrato.di.impl.RoomAppContainerFactory`
2. **No Front-end (#3):** na `ui/MainActivity.kt`, obter o contêiner com:
   `ServiceLoader.load(AppContainerFactory::class.java).firstOrNull()?.create(applicationContext) ?: InMemoryAppContainer()`
   Assim a branch `#3` compila e roda isoladamente antes do merge e passa a usar o Room + PIX + PDF reais automaticamente assim que `#2` e `#3` forem integradas, sem conflito em nenhum arquivo.

---

## 3. Modelo de Dados e Esquema Room (SQLite)

### Estratégia de Snapshot + Chaves Estrangeiras (`ON DELETE SET NULL`)
Um recibo ou orçamento emitido é um documento fiscal/comercial histórico: se o usuário alterar o preço de uma atividade, mudar o endereço da empresa ou excluir um cliente meses depois, **os documentos já emitidos não podem mudar retroativamente**. Por isso:
- `services` mantém `client_id` com `ForeignKey(..., onDelete = ForeignKey.SET_NULL)` para rastreabilidade **e** grava colunas de snapshot (`company_*` e `client_*`) no momento da confirmação.
- `service_items` mantém `service_id` com `onDelete = ForeignKey.CASCADE`, `activity_id` com `onDelete = ForeignKey.SET_NULL` **e** grava `description`, `quantity`, `unit_price_cents` e `line_total_cents`.

```mermaid
erDiagram
    COMPANY_PROFILE {
        int id PK "Sempre 1 (Singleton)"
        string company_name "NOT NULL"
        string cnpj "NOT NULL"
        string address "NOT NULL"
        string city "NOT NULL (PIX tag 60)"
        string cep "NOT NULL"
        string agency "NOT NULL"
        string checking_account "NOT NULL"
        string bank_name "NOT NULL"
        string pix_key "NOT NULL"
        string phone "NOT NULL"
        string logo_path "NULLABLE"
        long updated_at_epoch_millis "NOT NULL"
    }

    CLIENTS {
        long id PK "AUTOINCREMENT"
        string name "NOT NULL (INDEX)"
        string tax_id "NOT NULL (INDEX)"
        string phone "NOT NULL"
        string location "NOT NULL"
        long created_at_epoch_millis "NOT NULL"
        long updated_at_epoch_millis "NOT NULL"
    }

    ACTIVITIES {
        long id PK "AUTOINCREMENT"
        string description "NOT NULL (INDEX)"
        long unit_price_cents "NOT NULL (>= 0)"
        long created_at_epoch_millis "NOT NULL"
        long updated_at_epoch_millis "NOT NULL"
    }

    SERVICES {
        long id PK "AUTOINCREMENT"
        string document_type "NOT NULL ('ORCAMENTO' | 'RECIBO')"
        string service_date "NOT NULL ('YYYY-MM-DD')"
        string notes "NULLABLE"
        long client_id FK "NULLABLE (ON DELETE SET NULL)"
        string company_name "NOT NULL (snapshot)"
        string company_cnpj "NOT NULL (snapshot)"
        string company_address "NOT NULL (snapshot)"
        string company_city "NOT NULL (snapshot)"
        string company_cep "NOT NULL (snapshot)"
        string company_agency "NOT NULL (snapshot)"
        string company_checking_account "NOT NULL (snapshot)"
        string company_bank_name "NOT NULL (snapshot)"
        string company_pix_key "NOT NULL (snapshot)"
        string company_phone "NOT NULL (snapshot)"
        string company_logo_path "NULLABLE (snapshot)"
        string client_name "NOT NULL (snapshot)"
        string client_tax_id "NOT NULL (snapshot)"
        string client_phone "NOT NULL (snapshot)"
        string client_location "NOT NULL (snapshot)"
        long total_amount_cents "NOT NULL (>= 0)"
        string pdf_file_path "NULLABLE"
        long created_at_epoch_millis "NOT NULL"
    }

    SERVICE_ITEMS {
        long id PK "AUTOINCREMENT"
        long service_id FK "NOT NULL (ON DELETE CASCADE)"
        long activity_id FK "NULLABLE (ON DELETE SET NULL)"
        int position "NOT NULL (0..N-1)"
        string description "NOT NULL (snapshot)"
        int quantity "NOT NULL (>= 1)"
        long unit_price_cents "NOT NULL (>= 0)"
        long line_total_cents "NOT NULL (quantity * unit_price_cents)"
    }

    CLIENTS ||--o{ SERVICES : "client_id (SET NULL)"
    SERVICES ||--|{ SERVICE_ITEMS : "service_id (CASCADE)"
    ACTIVITIES ||--o{ SERVICE_ITEMS : "activity_id (SET NULL)"
```

### Índices e Queries Obrigatórias do Room (`ServiceDao`)

1. **Índices em `services`:**
   - `Index(value = ["document_type", "service_date"])` — acelera as somas do Dashboard.
   - `Index(value = ["service_date", "created_at_epoch_millis"])` — acelera a listagem do histórico.
   - `Index(value = ["client_id"])` — evita full scan em `ON DELETE SET NULL`.
2. **Índices em `service_items`:**
   - `Index(value = ["service_id", "position"])`
   - `Index(value = ["activity_id"])`
3. **Regra Crítica do Dashboard (Somar APENAS `RECIBO`):**
   - `service_date` é salvo como texto ISO-8601 (`"YYYY-MM-DD"`, ex.: `"2026-12-21"`), eliminando erros de virada de dia por fuso horário UTC (ex.: Manaus `UTC-04:00` após as 20h).
   - **Total do Dia:**
     ```sql
     SELECT COALESCE(SUM(total_amount_cents), 0)
     FROM services
     WHERE document_type = 'RECIBO'
       AND service_date = :referenceDateIso
     ```
   - **Total do Mês:**
     ```sql
     SELECT COALESCE(SUM(total_amount_cents), 0)
     FROM services
     WHERE document_type = 'RECIBO'
       AND service_date BETWEEN :monthStartIso AND :monthEndIso
     ```
   - **Histórico Ordenado pelos Mais Recentes (inclui `RECIBO` e `ORCAMENTO`):**
     ```sql
     SELECT * FROM services
     ORDER BY service_date DESC, created_at_epoch_millis DESC, id DESC
     ```

---

## 4. Contratos Internos, Validações, Erros e Rotas

### Chaves Padronizadas de Validação (`DomainException.ValidationException.fieldErrors`)
Para que Front-end (#3) exiba erros diretamente nos campos correspondentes sem adivinhar nomes:

| Entidade | Chave em `fieldErrors` | Regra de Validação |
|---|---|---|
| `CompanyProfile` | `companyName` | Obrigatório após `trim()`, `1..120` caracteres |
| `CompanyProfile` | `cnpj` | Obrigatório; quando removida pontuação, deve conter `14` dígitos numéricos (ou `11` se MEI/CPF equiparado — aceitar `11` ou `14` dígitos numéricos; preferencialmente `14` para CNPJ) |
| `CompanyProfile` | `address` | Obrigatório após `trim()`, `1..160` caracteres |
| `CompanyProfile` | `city` | **Obrigatório** após `trim()`, `1..60` caracteres e ao menos 1 letra/dígito ASCII após remoção de acentos (necessário para o PIX BR Code) |
| `CompanyProfile` | `cep` | Obrigatório; `8` dígitos numéricos após remover máscara (`XXXXX-XXX`) |
| `CompanyProfile` | `agency` | Obrigatório após `trim()`, `1..20` caracteres |
| `CompanyProfile` | `checkingAccount` | Obrigatório após `trim()`, `1..30` caracteres |
| `CompanyProfile` | `bankName` | Obrigatório após `trim()`, `1..100` caracteres |
| `CompanyProfile` | `pixKey` | Obrigatório após `trim()`, `1..77` caracteres (limite oficial EMV subcampo `26.01`) |
| `CompanyProfile` | `phone` | Obrigatório; `10` ou `11` dígitos numéricos após remover máscara |
| `Client` | `name` | Obrigatório após `trim()`, `1..120` caracteres |
| `Client` | `taxId` | Obrigatório; `11` dígitos (CPF) ou `14` dígitos (CNPJ) após remover pontuação |
| `Client` | `phone` | Obrigatório; `10` ou `11` dígitos numéricos após remover máscara |
| `Client` | `location` | Obrigatório após `trim()`, `1..160` caracteres |
| `ActivityItem` | `description` | Obrigatório após `trim()`, `1..160` caracteres |
| `ActivityItem` | `unitPriceCents` | Obrigatório, `>= 0L` |
| `ServiceDraft` | `clientId` | Obrigatório (`> 0L` e existente no banco) |
| `ServiceDraft` | `items` | Lista não vazia (`size >= 1`), cada item com `description` não vazia, `quantity >= 1`, `unitPriceCents >= 0L` e `Math.multiplyExact(quantity.toLong(), unitPriceCents)` sem overflow |

### Fluxo de Registro, Confirmação, PDF A4 e WhatsApp

```mermaid
sequenceDiagram
    actor U as Usuário
    participant F as UI Compose (Issue #3)
    participant R as ServiceRepository (Issue #2)
    participant P as ServicePdfGenerator (Issue #2)
    participant W as WhatsAppPdfSharer (Issue #3)

    U->>F: Preenche Serviço (Cliente, >=1 Atividade qtd>=1, Radio Orçamento/Recibo, Data, Obs opcional)
    U->>F: Toca em "Revisar / Finalizar"
    F->>U: Exibe Tela/Diálogo de Confirmação com resumo completo e total
    U->>F: Confirma emissão
    F->>R: createService(draft)
    R-->>F: ServiceRecord (com snapshots imutáveis + id)
    F->>P: generatePdf(service, File(filesDir, "pdfs"))
    P-->>F: File("<orcamento|recibo>_<id>_<yyyyMMdd>.pdf")
    F->>R: updateGeneratedPdfPath(service.id, pdfFile.absolutePath)
    U->>F: Toca em "Enviar por WhatsApp"
    F->>W: sharePdf(pdfFile, service)
    W-->>U: Abre WhatsApp / WhatsApp Business / Sharesheet com PDF anexado
```

### Rotas de Navegação (`AppDestination`)

| Constante | Rota | Finalidade |
|---|---|---|
| `AppDestination.DASHBOARD` | `dashboard` | Cards de vendas do dia/mês (**apenas Recibos**) + histórico recente + atalhos para Novo Serviço, Clientes, Atividades e Perfil |
| `AppDestination.COMPANY_PROFILE` | `company_profile` | Edição do perfil único da empresa + cópia opcional de logo para `filesDir/company_logo/` |
| `AppDestination.CLIENTS` | `clients` | Lista e busca de clientes |
| `AppDestination.CLIENT_FORM_PATTERN` | `clients/form?clientId={clientId}` | Criação (`-1`) ou edição de cliente |
| `AppDestination.ACTIVITIES` | `activities` | Lista e busca do catálogo de atividades |
| `AppDestination.ACTIVITY_FORM_PATTERN` | `activities/form?activityId={activityId}` | Criação (`-1`) ou edição de atividade |
| `AppDestination.SERVICE_CREATE` | `services/new` | Seleção de cliente, múltiplas atividades com controle `-/+` (`quantity >= 1`), radio `Orçamento`/`Recibo`, data (padrão hoje) e observações |
| `AppDestination.SERVICE_CONFIRMATION` | `services/confirm` | Revisão final obrigatória antes de persistir e gerar o PDF A4 |
| `AppDestination.SERVICE_DETAIL_PATTERN` | `services/{serviceId}` | Resumo de serviço emitido, visualização do PDF A4 (`AndroidPdfViewer` abrindo o arquivo em leitor externo via `Intent.ACTION_VIEW` + `FileProvider`) e botão de compartilhar no WhatsApp |

---

## 5. Especificação Exata do Payload PIX BR Code (EMV + CRC16-CCITT)

Baseado no **Manual de Padrões para Iniciação do Pix (Banco Central do Brasil — EMV® QRCPS-MPM)**.
Todo campo segue a codificação TLV: `ID (2 dígitos)` + `Tamanho em caracteres ASCII (2 dígitos com zero à esquerda)` + `Valor`.

### Estrutura Ordenada dos Campos EMV

| ID | Nome EMV | Subcampos / Regra de Formatação | Exemplo |
|---|---|---|---|
| `00` | Payload Format Indicator | Fixo `"01"` | `000201` |
| `26` | Merchant Account Information (Pix) | Concatenação de:<br>• `00` (GUI): fixo `"br.gov.bcb.pix"` (`0014br.gov.bcb.pix`)<br>• `01` (Chave Pix): chave sanitizada (`1..77` chars) | `26360014br.gov.bcb.pix011468989057000107` |
| `52` | Merchant Category Code | Fixo `"0000"` | `52040000` |
| `53` | Transaction Currency | Fixo `"986"` (BRL — ISO 4217) | `5303986` |
| `54` | Transaction Amount | **Somente quando `amountCents > 0L`**: valor em reais com ponto decimal (`.`) e 2 casas (`Locale.US`, ex.: `15000L` -> `"150.00"`). **Omitir o campo `54` inteiro quando `amountCents == 0L`** (bancos rejeitam `"54040.00"`). | `5406150.00` |
| `58` | Country Code | Fixo `"BR"` | `5802BR` |
| `59` | Merchant Name | Nome da empresa normalizado em ASCII maiúsculo sem acentos, **máx. 25 caracteres** | `5922SILVESTRE CLIMATIZACAO` |
| `60` | Merchant City | Cidade da empresa normalizada em ASCII maiúsculo sem acentos, **máx. 15 caracteres** (**obrigatório**) | `6006MANAUS` |
| `62` | Additional Data Field Template | Subcampo `05` (Reference Label / TXID): padrão estático `"***"` (`0503***`) | `62070503***` |
| `63` | CRC16 | Fixo `"6304"` seguido de 4 dígitos hexadecimais maiúsculos (`0-9A-F`) calculados sobre toda a string anterior **incluindo `"6304"`** | `6304E14F` |

### Regras de Sanitização da Chave PIX (`26.01`) e Texto (`59`, `60`)

1. **Chave PIX (`request.pixKey.trim()`):**
   - **E-mail** (contém `@`): `lowercase(Locale.ROOT)`.
   - **Chave Aleatória EVP** (regex UUID `^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$`): `lowercase(Locale.ROOT)`.
   - **Telefone com `+`** (inicia com `+`): manter `+` seguido apenas dos dígitos (`+5592991602490`).
   - **CPF / CNPJ formatado** (contém `.`, `/` ou `-` sem `@` e sem formato UUID, resultando em `11` ou `14` dígitos): remover pontuação, mantendo apenas os dígitos (`68.989.057/0001-07` -> `68989057000107`).
   - Demais entradas válidas (`1..77` chars sem espaços internos): manter valor trimado.
2. **Normalização ASCII de `merchantName` (`59`) e `merchantCity` (`60`):**
   - Se `merchantCity` terminar com sufixo de UF separado por hífen/barra (ex.: `"Manaus-AM"`, `"Manaus - AM"`, `"Manaus/AM"`), remover o sufixo de UF antes de normalizar para preservar o nome limpo do município (`"MANAUS"`).
   - Aplicar `java.text.Normalizer.normalize(input, Normalizer.Form.NFD)` e remover marcas diacríticas (`\p{Mn}`).
   - Converter para `uppercase(Locale.ROOT)`, substituir qualquer caractere fora de `[A-Z0-9 ]` por espaço, colapsar espaços múltiplos em um único espaço, aplicar `trim()` e truncar em **25 caracteres** (`merchantName`) ou **15 caracteres** (`merchantCity`) com `trimEnd()`.
   - Se o resultado ficar vazio, lançar `DomainException.PixGenerationException`.

### Algoritmo Exato do CRC16-CCITT (`0x1021`, Init `0xFFFF`)

- **Parâmetros EMVCo:** Polinômio = `0x1021`, Valor inicial = `0xFFFF`, `refIn = false`, `refOut = false`, `xorOut = 0x0000`.
- **Entrada:** bytes `US_ASCII` de todo o payload concatenado até `"6304"` (inclusive).
- **Saída:** `String.format(Locale.US, "%04X", crc and 0xFFFF)`.

### Vetores de Teste Oficiais (para Back-end `#2` e QA `#4`)

1. **Vetor ISO/EMV isolado de `computeCrc16`:**
   - Entrada: `"123456789"` -> Saída esperada: **`"29B1"`**
2. **Vetor completo com valor `R$ 150,00` (`amountCents = 15000L`):**
   - `pixKey = "68.989.057/0001-07"`, `merchantName = "Silvestre Climatização"`, `merchantCity = "Manaus-AM"`, `amountCents = 15000L`, `txId = "***"`
   - Payload esperado:
     `00020126360014br.gov.bcb.pix0114689890570001075204000053039865406150.005802BR5922SILVESTRE CLIMATIZACAO6006MANAUS62070503***6304E14F`
3. **Vetor completo com valor `R$ 0,00` (`amountCents = 0L`, sem tag `54`):**
   - Mesmos dados acima com `amountCents = 0L`
   - Payload esperado:
     `00020126360014br.gov.bcb.pix0114689890570001075204000053039865802BR5922SILVESTRE CLIMATIZACAO6006MANAUS62070503***63040B95`

---

## 6. Especificação do Layout PDF A4 (`595 x 842 pt`) — Fiel ao `Orcamento_Michael.pdf`

Medidas extraídas diretamente do stream vetorial do arquivo de referência `Orcamento_Michael.pdf`, **removendo a `Data de vencimento`** conforme escopo aprovado.

### Página, Margens e Paleta Exata

- **Página A4 (`PdfDocument.PageInfo`):** largura = `595 pt`, altura = `842 pt`.
- **Margens externas:** `30 pt` em todos os lados -> área útil horizontal `x = 30..565 pt` (**largura útil = `535 pt`**), limite inferior útil `y = 812 pt`.
- **Cores extraídas do PDF original:**
  - Azul Principal (`PRIMARY_BLUE`): `#29ABE2` (`Color.rgb(41, 171, 226)`)
  - Preto Texto e Bordas (`BLACK`): `#000000` (traço de `1 pt` nas caixas e grade da tabela)
  - Cinza Secundário (`DARK_GRAY` para CNPJ, Telefone e CEP): `#333333` (`Color.rgb(51, 51, 51)`)
  - Fundo de Observações (`OBS_BG`): `#F9F9F9` (`Color.rgb(249, 249, 249)`)
  - Divisor Vertical do Rodapé (`DIVIDER_GRAY`): `#CCCCCC` (`Color.rgb(204, 204, 204)`, `1 pt`)
  - Branco (`WHITE`): `#FFFFFF`
- **Tipografia (v1.1):** fonte **Inter v4.1** embutida offline em `app/src/main/assets/fonts/` (regular/bold, especificada em `PdfLayoutSpec`), com `Paint.isAntiAlias = true`.
- **Cabeçalho adaptável (v1.1):** quando não há logo cadastrada, a coluna da logo é ocultada automaticamente e os dados da empresa ocupam a largura disponível; a coluna `DESCRIÇÃO` da tabela de atividades também foi ajustada para evitar cortes e quebras indevidas.

### Esquema Visual e Coordenadas em Pontos (`pt`)

```text
+----------------------------------- 595 pt -----------------------------------+
|                                (margem 30 pt)                                |
|                         ORÇAMENTO  ou  RECIBO (16pt Bold #29ABE2)            |
|  y=63  +-------------+-------------------------------+--------------------+  |
|  h=80  |   [LOGO]    | Silvestre Climatização (12B)  |  Data de criação   |  |
|        |  opcional   | Cnpj: ...        (92) 9160... |     21/12/2026     |  |
|        | max 110x65  | R. Jacamim, 324 - Manaus (9B) | (SEM vencimento,   |  |
|        |  w = 134pt  | Cep: 69021-530   w = 267pt    |  centralizado 134) |  |
|  y=143 +-------------+-------------------------------+--------------------+  |
|                              (espaçamento 20 pt)                             |
|  y=163 +------------------------------------------------------------------+  |
|  h>=64 | Nome do Cliente (9pt Bold #000000)                               |  |
|        | CNPJ|CPF: 000.000.000-00 (9pt Bold #000000)                      |  |
|        | Localização / Endereço do Cliente (9pt Bold #000000)             |  |
|  y=227 +------------------------------------------------------------------+  |
|                              (espaçamento 20 pt)                             |
|  y=247 +----------+-------------------------------+-----------+-----------+  |
|  h=25  |QUANTIDADE|           DESCRIÇÃO           | VL. UNIT  |VALOR TOTAL|  | <- Fundo #29ABE2, 9pt Bold #FFF
|        +----------+-------------------------------+-----------+-----------+  |
|  h>=25 |    1     | Higienização Split 12000 BTUs |  150,00   |  150,00   |  | <- Fundo #FFF, 9pt Regular #000
|        +----------+-------------------------------+-----------+-----------+  |
|  h=25  |                    TOTAL (12pt Bold #FFF em #29ABE2) | R$ 150,00 |  | <- Última célula #FFF, 10pt Bold #000
|        +------------------------------------------------------+-----------+  |
|                    (espaçamento 15 pt - SOMENTE SE notes preenchida)         |
|        +------------------------------------------------------------------+  |
|  h>=46 | Observações: (10pt Bold #29ABE2, fundo #F9F9F9, borda 1pt #000)  |  |
|        | Texto livre das observações (9pt Regular #000000)                |  |
|        +------------------------------------------------------------------+  |
|                              (espaçamento 20 pt)                             |
|        +---- col esq 278pt ----+ 1pt #CCC +-------- col dir 256pt --------+  |
|  h=120 |     [QR CODE PIX]     |    |     | Dados bancários (12B #29ABE2) |  |
|        |      120 x 120 pt     |    |     | Agência: 0001 (11pt Bold)     |  |
|        |     centralizado      |    |     | Conta: 383142050-0 (11pt Bold)|  |
|        |                       |    |     | Nome do Banco (11pt Bold)     |  |
+------------------------------------------------------------------------------+
```

### Detalhamento Técnico de Cada Bloco do PDF

1. **Título (`y ≈ 45 pt` baseline):**
   - Texto: `service.documentType.pdfTitle` (`"ORÇAMENTO"` ou `"RECIBO"`), `16 pt Bold`, `#29ABE2`, centralizado em `x = 297.5 pt`.
2. **Bloco Cabeçalho da Empresa (`x = 30..565 pt`, `y = 63..143 pt`, `altura = 80 pt`, borda `1 pt #000000`):**
   - Divisórias verticais internas (`1 pt #000000`) em `x = 164 pt` (`largura col 1 = 134 pt`) e `x = 431 pt` (`largura col 2 = 267 pt`, `largura col 3 = 134 pt`).
   - **Coluna 1 (Logo opcional):** se `companySnapshot.logoPath` apontar para arquivo legível, desenhar `Bitmap` escalado mantendo proporção (`fit-center`) dentro de `110 x 65 pt`; caso contrário, deixar a célula em branco mantendo as bordas da coluna.
   - **Coluna 2 (Dados da empresa, `padding esquerdo = 9 pt`, `x_texto = 173 pt`):**
     - Linha 1: `companyName` (`12 pt Bold #000000`).
     - Linha 2: `"Cnpj: ${cnpj}"` à esquerda (`8 pt Regular #333333`) e `${phone}` alinhado à direita da coluna 2 (`x_dir = 422 pt`, `8 pt Regular #333333`).
     - Linha 3: `"${address} - ${city}"` (se `address` ainda não contiver `city`; `9 pt Bold #000000`, truncar/quebrar dentro de `249 pt`).
     - Linha 4: `"Cep: ${cep}"` (`8 pt Regular #333333`).
   - **Coluna 3 (Data de criação — SEM Data de vencimento):**
     - Centralizada horizontalmente em `x_centro = 498 pt` e verticalmente na caixa de `80 pt`:
       - `"Data de criação"` (`9 pt Bold #000000`, baseline `y ≈ 98 pt`)
       - `serviceDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))` (`9 pt Regular #000000`, baseline `y ≈ 111 pt`).
3. **Bloco Cliente (`x = 30..565 pt`, `y_inicial = 163 pt`, `altura mínima = 64 pt`, borda `1 pt #000000`, `padding = 9 pt`):**
   - Linha 1: `clientSnapshot.name` (`9 pt Bold #000000`).
   - Linha 2: `"CNPJ|CPF: ${clientSnapshot.taxId}"` (`9 pt Bold #000000`).
   - Linha 3: `clientSnapshot.location` (`9 pt Bold #000000`, com espaçamento superior de `4 pt` e quebra automática de linha em `517 pt`).
4. **Tabela de Atividades (`x = 30..565 pt`, `20 pt` abaixo do bloco Cliente, bordas `1 pt #000000`):**
   - **Larguras exatas das 4 colunas (soma `535 pt`):**
     - Col 1 `QUANTIDADE`: `80 pt` (`x = 30..110`) — cabeçalho e valor centralizados.
     - Col 2 `DESCRIÇÃO`: `267 pt` (`x = 110..377`) — cabeçalho centralizado; texto do item alinhado à esquerda (`padding = 5 pt`, quebra multilinha via `StaticLayout`).
     - Col 3 `VL. UNIT`: `94 pt` (`x = 377..471`) — centralizado, formato `pt-BR` sem símbolo (`150,00`).
     - Col 4 `VALOR TOTAL`: `94 pt` (`x = 471..565`) — centralizado, formato `pt-BR` sem símbolo (`150,00`).
   - **Cabeçalho:** altura `25 pt`, fundo `#29ABE2`, texto `9 pt Bold #FFFFFF`.
   - **Linhas de itens:** altura mínima `25 pt` (expande se `DESCRIÇÃO` tiver múltiplas linhas), fundo `#FFFFFF`, texto `9 pt Regular #000000`.
   - **Linha `TOTAL`:** altura `25 pt`:
     - Célula mesclada Cols 1..3 (`x = 30..471`, `largura = 441 pt`): fundo `#29ABE2`, texto `"TOTAL"` centralizado (`12 pt Bold #FFFFFF`).
     - Célula Col 4 (`x = 471..565`, `largura = 94 pt`): fundo `#FFFFFF`, texto `"R$ #,##0.00"` em `pt-BR` centralizado (`10 pt Bold #000000`).
5. **Bloco Condicional `Observações:` (`15 pt` abaixo da tabela):**
   - **Renderizar SOMENTE se `!service.notes.isNullOrBlank()`**. Se vazio ou `null`, pular diretamente para o rodapé.
   - Caixa `x = 30..565 pt`, altura mínima `46 pt` (expande conforme `StaticLayout` do texto), fundo `#F9F9F9`, borda `1 pt #000000`, `padding = 9 pt`:
     - Título `"Observações:"` (`10 pt Bold #29ABE2`).
     - Texto `service.notes.trim()` (`9 pt Regular #000000`).
6. **Rodapé em 2 Colunas (`20 pt` abaixo do bloco anterior, `altura = 120 pt`):**
   - **Coluna Esquerda (`x = 30..308 pt`, `largura = 278 pt`):** `Bitmap` do QR Code PIX gerado a partir de `PixPayloadGenerator` (`512x512 px`, margem silenciosa ZXing `EncodeHintType.MARGIN = 1`), desenhado em `120 x 120 pt` centralizado (`x = 99..219 pt`).
   - **Divisor Vertical:** linha `1 pt` cor `#CCCCCC` em `x = 308 pt` com `120 pt` de altura.
   - **Coluna Direita (`x_texto = 329 pt`, `largura disponível = 236 pt`):**
     - `"Dados bancários"` (`12 pt Bold #29ABE2`)
     - `"Agência: ${companySnapshot.agency}"` (`11 pt Bold #000000`)
     - `"Conta: ${companySnapshot.checkingAccount}"` (`11 pt Bold #000000`)
     - `companySnapshot.bankName` (`11 pt Bold #000000`, quebra automática em até 2 linhas com `StaticLayout`).
7. **Regra de Quebra de Página A4:**
   - Antes de desenhar cada linha de item, o bloco de observações ou o rodapé (`120 pt`), verificar se `currentY + blockHeight > 812f`. Se exceder, finalizar a página atual (`pdfDocument.finishPage(page)`) e iniciar nova página A4 com `currentY = 30f` (repetindo o cabeçalho azul da tabela caso a quebra ocorra no meio dos itens).

---

## 7. Estratégia de Compartilhamento Nativo via WhatsApp (`FileProvider`)

Implementada pelo **Front-end (Issue #3)** em `share/impl/AndroidWhatsAppPdfSharer.kt` seguindo o contrato `WhatsAppPdfSharer`:

1. **Armazenamento do PDF:** `File(context.filesDir, "pdfs")` (coberto por `<files-path name="generated_pdfs" path="pdfs/" />` em `res/xml/file_paths.xml`).
2. **URI Segura:**
   ```kotlin
   val uri = FileProvider.getUriForFile(
       context,
       "${context.packageName}.fileprovider",
       pdfFile
   )
   ```
3. **Resolução de Destino (sem SDK pago, 100% gratuito):**
   - Verificar via `context.packageManager` (habilitado pelas tags `<queries>` já declaradas no `AndroidManifest.xml`):
     1. Se `com.whatsapp` estiver instalado -> `intent.setPackage("com.whatsapp")` (`ShareTargetUsed.WHATSAPP_DIRECT`).
     2. Senão, se `com.whatsapp.w4b` (WhatsApp Business) estiver instalado -> `intent.setPackage("com.whatsapp.w4b")` (`ShareTargetUsed.WHATSAPP_BUSINESS`).
     3. Senão -> abrir `Intent.createChooser(intent, "Compartilhar PDF")` (`ShareTargetUsed.SYSTEM_CHOOSER`).
4. **Flags e Metadados Obrigatórios no `Intent(Intent.ACTION_SEND)`:**
   - `type = "application/pdf"`
   - `putExtra(Intent.EXTRA_STREAM, uri)`
   - `putExtra(Intent.EXTRA_TEXT, "${service.documentType.displayLabel} - ${service.companySnapshot.companyName}")`
   - `clipData = ClipData.newRawUri(pdfFile.name, uri)` (evita warnings de permissão de preview no Android 10+)
   - `addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)` (e `FLAG_ACTIVITY_NEW_TASK` se disparado fora de contexto de `Activity`).

---

## 8. Decisões Técnicas (Custo, Risco e Porquê para Operação Solo)

| Decisão | Escolha Adotada | Alternativa Descartada | Porquê (Custo / Benefício Solo) |
|---|---|---|---|
| Valores monetários | `Long` em **centavos** (`15000L` = R$ 150,00) | `Double` / `BigDecimal` em texto SQLite | `Double` gera erro de ponto flutuante; `BigDecimal` como `TEXT` impede `SUM()` inteiro nativo no SQLite. `Long` permite `SUM(total_amount_cents)` exato no Room e aritmética sem arredondamento. |
| Datas de serviço | `LocalDate` persistido como `String` ISO (`YYYY-MM-DD`) + `minSdk = 26` | `Long` epoch UTC + `minSdk = 24` | `minSdk 26` cobre >98% dos aparelhos ativos sem precisar de `coreLibraryDesugaring`, e `YYYY-MM-DD` evita que recibos emitidos à noite em Manaus (`UTC-04:00`) caiam no dia seguinte em UTC. |
| Histórico imutável | Snapshots (`company_*`, `client_*`, itens) + FK `ON DELETE SET NULL` | Apenas Foreign Keys (`JOIN`) | Alterar preço no catálogo ou endereço de cliente não pode adulterar recibos passados. |
| Geração de PDF A4 | `android.graphics.pdf.PdfDocument` nativo | iText 7 (AGPL/pago) ou PDFBox-Android (~8 MB) | Custo zero de licença, zero aumento de APK e fidelidade total por coordenadas em pontos (`595 x 842 pt`). |
| Geração de QR Code | `com.google.zxing:core` (`3.5.3`, ~580 KB, Apache 2.0) | `zxing-android-embedded` ou ML Kit | Precisamos apenas codificar texto EMV em `BitMatrix` -> `Bitmap` offline, sem permissões ou Activities de câmera. |
| Injeção de dependências | `AppContainer` + `java.util.ServiceLoader` | Hilt / Dagger / Koin | Zero tempo extra de compilação KSP/KAPT, zero magia de código gerado e desacoplamento total entre as branches `#2` e `#3`. |
| Logo da empresa | Cópia redimensionada (`LogoResizeSpec`, máx. `300x180 px`) em `filesDir/company_logo/` sem remover prematuramente snapshots históricos | Salvar a `content://` URI retornada pela galeria | URIs do Photo Picker expiram após reinício do app; copiar uma versão redimensionada proporcionalmente (`<= 300x180 px`) garante funcionamento offline permanente, menor uso de memória e integridade dos documentos já emitidos. |
| Build release com R8 | `isMinifyEnabled = true`, `isShrinkResources = true` e `app/proguard-rules.pro` (assinado com chave debug para teste direto) | Distribuir apenas APK `debug` | O APK `release` (~2,42 MB) entrega fluidez máxima no Jetpack Compose; as regras em `proguard-rules.pro` preservam `ServiceLoader`/`RoomAppContainerFactory`, Room (`@Entity`, `@Dao`, `RoomDatabase`), modelos de domínio (`valueOf`) e ZXing. |

---

## 9. Segurança, Privacidade e Limites no Desenho

1. **Superfície de Rede Zero (`100% Offline`):**
   - O `AndroidManifest.xml` **não declara `android.permission.INTERNET`**, garantindo no nível do sistema operacional que dados fiscais (CPF/CNPJ, chave PIX, dados bancários e faturamento) jamais saiam do dispositivo sem ação explícita do usuário ao compartilhar um PDF.
2. **Autenticação e Proteção Local de Dados:**
   - Como o app é local e monousuário (sem login em nuvem), a autenticação repousa no bloqueio de tela e na criptografia nativa *File-Based Encryption (FBE)* do Android (`filesDir` e banco Room privados ao UID do app).
   - `android:allowBackup="false"` está configurado no `AndroidManifest.xml` para impedir upload automático não criptografado do banco SQLite contendo CPFs/CNPJs de clientes para backups externos sem consentimento explícito.
3. **Autorização no Compartilhamento de Arquivos (`FileProvider`):**
   - `android:exported="false"` + `FLAG_GRANT_READ_URI_PERMISSION` concedem acesso temporário **somente leitura** e **somente ao arquivo PDF específico** selecionado para o WhatsApp, sem expor o banco SQLite nem a pasta interna completa.
4. **Validação e Sanitização de Entradas:**
   - **SQL Injection:** todas as queries Room devem usar parâmetros vinculados (`:query`, `:referenceDateIso`), nunca concatenação de strings SQL.
   - **Path Traversal em PDFs:** o nome do arquivo PDF **nunca** deve usar o nome livre do cliente sem sanitização; usar sempre o formato determinístico `<orcamento|recibo>_<id>_<yyyyMMdd>.pdf` e validar `outputFile.canonicalPath.startsWith(outputDirectory.canonicalPath)`.
   - **Overflow Monetário:** validar `quantity in 1..100_000` e `unitPriceCents in 0..100_000_000_00L`, usando `Math.multiplyExact` e `Math.addExact` ao calcular subtotais e total do serviço.
   - **Proteção contra `OutOfMemoryError` na Logo:** ao importar ou renderizar a logo opcional da empresa, decodificar primeiro `BitmapFactory.Options().apply { inJustDecodeBounds = true }` e aplicar `inSampleSize` limitando o bitmap a no máximo `512 x 512 px` e `<= 2 MB`.
