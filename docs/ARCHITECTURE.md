# Arquitetura Técnica — `app-gerador-extrato` (v1.2)

Documento mestre de arquitetura e contratos do projeto `app-gerador-extrato`, consolidando a base das versões **v1.0 / v1.1** e especificando integralmente a **v1.2 (Issue #14)** para implementação paralela e sem conflitos de merge entre **Back-end (Issue #15)**, **Front-end (Issue #16)**, **QA (Issue #17)** e **Documentação (Issue #18)**.

---

## 1. Visão Geral e Stack Aprovada

Aplicativo Android *offline-first* para emissão de **Orçamentos** e **Recibos** em PDF A4 com **QR Code PIX estático (BR Code / EMV)**, controle de vendas do dia/mês (somando exclusivamente **Recibos**), compartilhamento nativo gratuito via **WhatsApp** e, a partir da **v1.2**, **backup diário automático criptografado (`AES-256-GCM`) do banco SQLite na pasta oculta do Google Drive (`appDataFolder`)**.

| Camada / Recurso | Tecnologia | Versão / Escopo |
|---|---|---|
| Linguagem & Concorrência | Kotlin + Coroutines / Flow | Kotlin `2.1.0`, `minSdk 26`, `targetSdk 35` |
| Interface Gráfica | Jetpack Compose + Material 3 | Compose BOM `2024.12.01` |
| Navegação | Navigation Compose | `2.8.0` |
| Persistência Local | Room (SQLite local via KSP) | `2.6.1` (`version = 1` preservada na v1.2) |
| QR Code PIX | Payload EMV próprio + `com.google.zxing:core` | `3.5.3` (apenas matriz/bitmap, sem câmera) |
| Motor de PDF A4 | `android.graphics.pdf.PdfDocument` + fonte Inter | Nativo do Android SDK (`595 x 842 pt`, sem logo na v1.2) |
| Compartilhamento WhatsApp | `Intent.ACTION_SEND` + `androidx.core.content.FileProvider` | Nativo do Android SDK (custo zero) |
| Agendamento Diário (v1.2) | Jetpack `WorkManager` (`work-runtime-ktx`) | `2.9.1` (execução periódica ~00:00 com `NetworkType.CONNECTED`) |
| Autenticação Google (v1.2) | Google Identity Services (`play-services-auth` / `AuthorizationClient`) + `kotlinx-coroutines-play-services` | `21.3.0` / `1.9.0` (escopo restrito `drive.appdata` + `openid` + `email`) |
| Cliente Google Drive & Cripto (v1.2) | `HttpsURLConnection` + `org.json` + `javax.crypto` (`AES/GCM/NoPadding` + `PBKDF2WithHmacSHA256`) + `AndroidKeyStore` | Nativos do Android SDK (`0 KB` extras no APK) |
| Injeção de Dependências | `AppContainer` manual + `java.util.ServiceLoader` | Nativo da JDK (sem Hilt/Dagger) |

---

## 2. Estrutura de Pastas e Divisão Sem Conflitos (`#14`, `#15` e `#16`)

```text
app-gerador-extrato/
├── docs/
│   └── ARCHITECTURE.md                              # [Issue #1 / #14] Especificação arquitetural v1.0–v1.2
├── gradle/
│   └── libs.versions.toml                           # [Issue #14 - PRONTO] Catálogo central (inclui WorkManager + Play Services Auth)
├── app/
│   ├── build.gradle.kts                             # [Issue #14 - PRONTO] versionCode=2, versionName="1.2.0" e novas deps
│   ├── proguard-rules.pro                           # [Issue #14 - PRONTO] Regras R8 (ServiceLoader, Room, WorkManager, Backup, ZXing)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml                  # [#14 permissões INTERNET/ACCESS_NETWORK_STATE | #16 adiciona android:icon/roundIcon]
│       │   ├── res/
│       │   │   ├── mipmap-*/                        # [Issue #16 - EXCLUSIVO FRONT-END] Adaptive Icon + mipmaps legados (#014B50)
│       │   │   ├── values/                          # [#16 adiciona ic_launcher_background.xml]
│       │   │   └── xml/file_paths.xml               # Escopos seguros filesDir/pdfs e cacheDir/pdfs
│       │   ├── resources/META-INF/services/         # Registro ServiceLoader do RoomAppContainerFactory
│       │   └── java/com/michaelhrq/geradorextrato/
│       │       ├── domain/                          # [CONGELADO - #1 / #14] Modelos, erros, constantes de formato e repositórios
│       │       │   ├── error/DomainException.kt     # Inclui BackupException + BackupErrorKind
│       │       │   ├── format/DocumentFormatContract.kt
│       │       │   ├── model/
│       │       │   └── repository/
│       │       ├── backup/
│       │       │   ├── DriveBackupManager.kt        # [Issue #14 - CONGELADO] Contrato DriveBackupManager, BackupState e constantes GEBK
│       │       │   └── impl/                        # [Issue #15 - EXCLUSIVO BACK-END] Auth, Crypto AES-GCM, REST Drive v3, Worker 00:00
│       │       ├── di/
│       │       │   ├── AppContainer.kt              # [Issue #14 - CONGELADO] Expondo driveBackupManager (default Disabled)
│       │       │   └── impl/                        # [Issue #15 - EXCLUSIVO BACK-END] RoomAppContainer + limpeza de company_logo/
│       │       ├── navigation/
│       │       │   └── AppDestination.kt            # [CONGELADO] Rotas declarativas do Navigation Compose
│       │       ├── pix/
│       │       │   ├── PixPayloadGenerator.kt
│       │       │   ├── QrCodeBitmapGenerator.kt
│       │       │   └── impl/
│       │       ├── pdf/
│       │       │   ├── ServicePdfGenerator.kt
│       │       │   └── impl/                        # [Issue #15 - EXCLUSIVO BACK-END] Remoção de logo + máscaras CPF/CNPJ/Telefone
│       │       ├── data/                            # [Issue #15 - EXCLUSIVO BACK-END] Room v1 intacto, sanitização dígitos e logo=null
│       │       ├── share/
│       │       │   ├── WhatsAppPdfSharer.kt
│       │       │   └── impl/
│       │       └── ui/                              # [Issue #16 - EXCLUSIVO FRONT-END] Remoção de logo, filtro 0-9 e UI de Backup Drive
│       └── test/java/com/michaelhrq/geradorextrato/
│           ├── backend/                             # [Issue #15 / #17] Testes unitários de máscaras PDF, AES-GCM, 00:00, Drive e Restore
│           ├── frontend/                            # [Issue #16 / #17] Testes de filtro 0-9 e ProfileViewModel com DriveBackupManager fake
│           └── integration/                         # [Issue #14 / #17] Testes integrados de empacotamento, Room, PIX e fluxo E2E
```

### Matriz de Propriedade de Arquivos na v1.2 (Zero Conflito de Merge entre `#15` e `#16`)

Como `chore/14-arquitetura-v12` já entrega **todas** as dependências Gradle, permissões de rede no `AndroidManifest.xml`, regras R8 e contratos declarativos compilando (`DriveBackupManager`, `AppContainer.driveBackupManager`, `BackupException`, `DocumentFormatContract`), **Back-end (`#15`) e Front-end (`#16`) não compartilham nenhum arquivo editado**:

| Responsável | Branch (base: `chore/14-arquitetura-v12`) | Arquivos que PODE criar / editar / remover | Arquivos PROIBIDOS de alterar |
|---|---|---|---|
| **Arquiteto (`#14`)** | `chore/14-arquitetura-v12` | `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/proguard-rules.pro`, permissões em `AndroidManifest.xml`, `backup/DriveBackupManager.kt`, `domain/format/DocumentFormatContract.kt`, `domain/error/DomainException.kt`, `di/AppContainer.kt`, `docs/ARCHITECTURE.md`, ajuste de manifesto em `ServiceLoaderAndPackagingIntegrationTest.kt` | Qualquer lógica de negócio ou UI |
| **Back-end (`#15`)** | `feat/15-...` | `backup/impl/**`, `di/impl/RoomAppContainerFactory.kt`, `data/validation/Validators.kt`, `data/repository/Mappers.kt`, `data/repository/RoomServiceRepository.kt`, `pdf/impl/PdfFormatters.kt`, `pdf/impl/PdfLayoutSpec.kt`, `pdf/impl/AndroidServicePdfGenerator.kt`, `test/.../backend/**` | `ui/**`, `res/**`, `AndroidManifest.xml`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/proguard-rules.pro`, contratos de `#14` |
| **Front-end (`#16`)** | `feat/16-...` | `ui/**` (incluindo `git rm` de `AndroidLogoStore.kt` e `LogoResizeSpec.kt`, além de `InMemoryAppContainer.kt`, `MainActivity.kt`, `AppNavHost.kt`, `Formatters.kt`, `FormValidators.kt`, `ProfileScreen.kt`, `ProfileViewModel.kt`, `ClientScreens.kt`, `ClientViewModels.kt`), `res/mipmap-*/**`, `res/drawable/ic_launcher_foreground.*`, `res/values/ic_launcher_background.xml`, atributos `android:icon` e `android:roundIcon` em `AndroidManifest.xml`, `test/.../frontend/**` (incluindo `git rm` de `LogoResizeSpecTest.kt`) | `backup/impl/**`, `data/**`, `di/impl/**`, `pdf/impl/**`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/proguard-rules.pro`, contratos de `#14` |

---

## 3. Modelo de Dados, Esquema Room e Remoção Segura da Logo (v1.2)

### 3.1 Estratégia de Snapshot + Chaves Estrangeiras (`ON DELETE SET NULL`)
Um recibo ou orçamento emitido é um documento comercial histórico: se o usuário alterar o preço de uma atividade, mudar o endereço da empresa ou excluir um cliente meses depois, **os documentos já emitidos não mudam retroativamente**.
- `services` mantém `client_id` com `ForeignKey(..., onDelete = ForeignKey.SET_NULL)` **e** grava colunas de snapshot (`company_*` e `client_*`).
- `service_items` mantém `service_id` com `onDelete = ForeignKey.CASCADE` e `activity_id` com `onDelete = ForeignKey.SET_NULL`.

```mermaid
erDiagram
    COMPANY_PROFILE {
        int id PK "Sempre 1 (Singleton)"
        string company_name "NOT NULL"
        string cnpj "NOT NULL (dígitos 0-9 na v1.2)"
        string address "NOT NULL"
        string city "NOT NULL (PIX tag 60)"
        string cep "NOT NULL"
        string agency "NOT NULL"
        string checking_account "NOT NULL"
        string bank_name "NOT NULL"
        string pix_key "NOT NULL"
        string phone "NOT NULL (dígitos 0-9 na v1.2)"
        string logo_path "NULLABLE (legado v1.1 - sempre NULL na v1.2)"
        long updated_at_epoch_millis "NOT NULL"
    }

    CLIENTS {
        long id PK "AUTOINCREMENT"
        string name "NOT NULL (INDEX)"
        string tax_id "NOT NULL (INDEX, dígitos 0-9 na v1.2)"
        string phone "NOT NULL (dígitos 0-9 na v1.2)"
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
        string company_logo_path "NULLABLE (legado v1.1 - sempre NULL na v1.2)"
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

### 3.2 Remoção Completa da Logo sem Quebrar Upgrades do Room (`v1.1 -> v1.2`)
1. **Por que preservar `AppDatabase(version = 1)` e `app/schemas/.../1.json` intactos:**
   - O `minSdk = 26` (Android 8.0) utiliza **SQLite `3.19.4`**, que **não suporta `ALTER TABLE ... DROP COLUMN`** (introduzido apenas no SQLite `3.35.0` / Android 14).
   - Recriar a tabela `services` via tabela temporária + `DROP TABLE services` em migração envolveria risco real de disparar `ON DELETE CASCADE` em `service_items` caso `PRAGMA foreign_keys` falhasse em algum fabricante.
   - Como `company_profile.logo_path` e `services.company_logo_path` **já são colunas anuláveis (`TEXT`, `notNull = false`) no esquema `version = 1`**, manter o esquema físico `version = 1` (`identityHash = 436f8dcd6ce502d82f05937877cc0e7a`) garante **upgrade 100% transparente e zero perda de dados** de qualquer APK `v1.0` ou `v1.1` para `v1.2`.
2. **Responsabilidades do Back-end (`Issue #15`) na remoção da logo:**
   - Em `CompanyProfileValidator.validate`: forçar sempre `logoPath = null` no objeto retornado.
   - Em `Mappers.kt` (`CompanyProfile.toEntity`) e `RoomServiceRepository.createService`: gravar sempre `logoPath = null` e `companyLogoPath = null`.
   - Em `AndroidServicePdfGenerator.kt` e `PdfLayoutSpec.kt`: **remover a decodificação e o desenho de logo**, renderizando sempre o cabeçalho em largura total (`hasLogo = false`), inclusive ao regerar PDFs de serviços antigos da `v1.1` que ainda tenham caminho em `company_logo_path`.
   - Em `RoomAppContainer`: executar limpeza assíncrona *best-effort* (`runCatching { File(context.filesDir, "company_logo").deleteRecursively() }` em `Dispatchers.IO`) para remover arquivos órfãos da v1.1.
3. **Responsabilidades do Front-end (`Issue #16`) na remoção da logo:**
   - Remover `AndroidLogoStore.kt`, `LogoResizeSpec.kt` e `LogoResizeSpecTest.kt`.
   - Remover `LogoStore`, `LogoPicker`, seletor `PickVisualMedia` e estados `logoPath`, `logoBusy`, `logoError` de `MainActivity.kt`, `AppNavHost.kt`, `ProfileViewModel.kt` e `ProfileScreen.kt`.
   - Atualizar o texto introdutório da `ProfileScreen.kt` (removendo `"exceto a logo"`).

### 3.3 Queries Críticas do Dashboard (`ServiceQueries`)
- **Total do Dia (somente `RECIBO`):**
  ```sql
  SELECT COALESCE(SUM(total_amount_cents), 0)
  FROM services
  WHERE document_type = 'RECIBO'
    AND service_date = :referenceDateIso
  ```
- **Total do Mês (somente `RECIBO`):**
  ```sql
  SELECT COALESCE(SUM(total_amount_cents), 0)
  FROM services
  WHERE document_type = 'RECIBO'
    AND service_date BETWEEN :monthStartIso AND :monthEndIso
  ```
- **Histórico Ordenado pelos Mais Recentes (`RECIBO` e `ORCAMENTO`):**
  ```sql
  SELECT * FROM services
  ORDER BY service_date DESC, created_at_epoch_millis DESC, id DESC
  ```

---

## 4. Sanitização Numérica (`0-9`) nos Inputs e Formatação no PDF (v1.2)

Constantes compartilhadas definidas em `com.michaelhrq.geradorextrato.domain.format.DocumentFormatContract`.

### 4.1 Sanitização de Entrada na UI (Front-end `Issue #16`)
Nos formulários de **Perfil da Empresa** (`cnpj`, `phone`) e **Clientes** (`taxId`, `phone`):
1. **Filtro estrito no `onFieldChange` e no carregamento (`toForm()`):**
   - `sanitizeTaxIdInput(raw: String): String = raw.filter { it in '0'..'9' }.take(DocumentFormatContract.MAX_TAX_ID_DIGITS)` (máx. `14` dígitos ASCII).
   - `sanitizePhoneInput(raw: String): String = raw.filter { it in '0'..'9' }.take(DocumentFormatContract.MAX_PHONE_DIGITS)` (máx. `11` dígitos ASCII).
   - Qualquer letra, espaço, parêntese, ponto, barra ou hífen digitado ou colado da área de transferência é descartado imediatamente.
   - Ao abrir um Perfil ou Cliente antigo salvo na v1.1 com pontuação (ex.: `"68.989.057/0001-07"`), `toForm()` aplica a mesma sanitização para exibir apenas `"68989057000107"`.
2. **Teclado numérico puro:**
   - Configurar `keyboardType = KeyboardType.Number` nos campos de **CNPJ / CPF ou CNPJ** e **Telefone** em `ProfileScreen.kt` e `ClientScreens.kt` (substituindo `KeyboardType.Phone`, que expõe `(`, `)`, `-`, `+`, `#`, `*`).
3. **Validação no `FormValidators.kt` e `Validators.kt` (`#16` e `#15`):**
   - `FormValidators` valida que os campos contenham `11` ou `14` dígitos (`cnpj` / `taxId`) e `10` ou `11` dígitos (`phone`).
   - No Back-end (`CompanyProfileValidator.validate` e `ClientValidator.validate`), continuar rejeitando entradas com letras/símbolos inválidos (`!MASKED_NUMBER_REGEX.matches(...)`) e **normalizar o objeto retornado para dígitos puros (`digitsOnly()`)** em `cnpj`, `taxId`, `phone` e `cep`, garantindo armazenamento canônico apenas numérico no SQLite.

### 4.2 Formatação Pura com Fallback Seguro no PDF (Back-end `Issue #15`)
Implementar em `pdf/impl/PdfFormatters.kt` e aplicar em `AndroidServicePdfGenerator.kt` nos blocos de **Cabeçalho da Empresa** (`company.cnpj`, `company.phone`, `company.cep`) e **Cliente** (`client.taxId`, `client.phone`) — **sem** alterar `company.pixKey` no rodapé:

| Função em `PdfFormatters` | Condição sobre `raw.trim()` | Saída Esperada | Exemplo |
|---|---|---|---|
| `formatTaxId(raw)` | Sem letras (`!trimmed.any { it.isLetter() }`) e `digits.length == 11` | `000.000.000-00` | `"03877058213"` -> `"038.770.582-13"` |
| `formatTaxId(raw)` | Sem letras e `digits.length == 14` | `00.000.000/0000-00` | `"68989057000107"` -> `"68.989.057/0001-07"` |
| `formatTaxId(raw)` | Tamanho diferente de `11`/`14` ou contém letras | `raw.trim()` (fallback seguro sem exceção) | `"12345"` -> `"12345"` |
| `formatPhone(raw)` | Sem letras e `digits.length == 11` | `(00) 00000-0000` | `"92991602490"` -> `"(92) 99160-2490"` |
| `formatPhone(raw)` | Sem letras e `digits.length == 10` | `(00) 0000-0000` | `"9232345678"` -> `"(92) 3234-5678"` |
| `formatPhone(raw)` | Tamanho diferente de `10`/`11` ou contém letras | `raw.trim()` (fallback seguro sem exceção) | `"0800123"` -> `"0800123"` |
| `formatCep(raw)` | Sem letras e `digits.length == 8` | `00000-000` | `"69021530"` -> `"69021-530"` |

---

## 5. Especificação do Novo App Icon (`icone-app-gerador-extrato-512.png` — Issue `#16`)

- **Imagem-fonte oficial enviada pelo Michael:**
  `C:\Users\KEFF JOIAS\OpenBot\Shared\Transfers\7d456484-2368-4e99-99c7-5302c2a09aa9\icone-app-gerador-extrato-512.png` (`512 x 512 px`, RGB 24-bit, fundo sólido `#014B50`).
- **Recursos que o Front-end (`#16`) deve gerar e commitar:**
  1. `app/src/main/res/values/ic_launcher_background.xml`:
     ```xml
     <?xml version="1.0" encoding="utf-8"?>
     <resources>
         <color name="ic_launcher_background">#014B50</color>
     </resources>
     ```
  2. **Adaptive Icon (Android 8.0+ / `API 26+`)** em `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` e `ic_launcher_round.xml`:
     ```xml
     <?xml version="1.0" encoding="utf-8"?>
     <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
         <background android:drawable="@color/ic_launcher_background" />
         <foreground android:drawable="@mipmap/ic_launcher_foreground" />
     </adaptive-icon>
     ```
  3. **Densidades obrigatórias em `res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/`:**
     - `ic_launcher_foreground.png` (`108dp` canvas): `mdpi 108x108`, `hdpi 162x162`, `xhdpi 216x216`, `xxhdpi 324x324`, `xxxhdpi 432x432` (com a arte `512x512` centralizada respeitando margem de segurança de ~15% preenchida com `#014B50` para que o documento branco fique integralmente dentro do círculo seguro de `66dp`).
     - `ic_launcher.png` (`48dp` legado) e `ic_launcher_round.png` (`48dp` circular): `mdpi 48x48`, `hdpi 72x72`, `xhdpi 96x96`, `xxhdpi 144x144`, `xxxhdpi 192x192`.
  4. **Atributos em `<application>` no `app/src/main/AndroidManifest.xml` (`#16`):**
     ```xml
     android:icon="@mipmap/ic_launcher"
     android:roundIcon="@mipmap/ic_launcher_round"
     ```

---

## 6. Backup Criptografado no Google Drive (`appDataFolder` — Issues `#15` e `#16`)

Contrato público congelado em `com.michaelhrq.geradorextrato.backup.DriveBackupManager` e `DriveBackupContract`.

```mermaid
sequenceDiagram
    actor U as Usuário
    participant UI as ProfileScreen / VM (#16)
    participant BM as DriveBackupManager (#15)
    participant GIS as Google AuthorizationClient
    participant DB as AppDatabase (Room WAL)
    participant DRV as Drive REST v3 (appDataFolder)
    participant WM as WorkManager (~00:00)

    U->>UI: Toca em "Conectar conta Google"
    UI->>BM: beginAuthorization()
    BM->>GIS: authorize(drive.appdata, openid, email)
    alt Exige consentimento visual
        BM-->>UI: ConsentRequired(intentSender)
        UI->>U: StartIntentSenderForResult
        U-->>UI: Aprova acesso (resultCode, data)
        UI->>BM: completeAuthorization(resultCode, data)
    end
    BM->>DRV: GET /oauth2/v3/userinfo + lista último backup
    BM->>WM: enqueueUniquePeriodicWork(~00:00, NetworkType.CONNECTED)
    BM-->>UI: StateFlow<BackupState> atualizado

    WM->>BM: Execução diária ~00:00 (ou backupNow manual)
    BM->>DB: PRAGMA wal_checkpoint(TRUNCATE) + cópia staging + quick_check
    BM->>BM: PBKDF2-HMAC-SHA256 (sub + salt 16B) -> AES-256-GCM (IV 12B + AAD 33B)
    BM->>DRV: POST /upload/drive/v3/files?uploadType=multipart (Create-then-Prune <= 3)
```

### 6.1 Fluxo de Autenticação Google (`AuthorizationClient`)
1. **API oficial adotada:** `Identity.getAuthorizationClient(applicationContext)` (`com.google.android.gms:play-services-auth:21.3.0`, pois `GoogleSignInClient` foi depreciado pelo Google).
2. **Escopos mínimos solicitados (`AuthorizationRequest.builder().setRequestedScopes(...)`):**
   - `Scope("https://www.googleapis.com/auth/drive.appdata")` — acesso **restrito exclusivamente à pasta oculta do próprio app** (zero acesso a pastas ou arquivos pessoais do usuário no Google Drive).
   - `Scope("openid")` e `Scope("email")` — para obter o e-mail exibido na UI e o identificador imutável `sub` da conta Google via `GET https://www.googleapis.com/oauth2/v3/userinfo` (`Authorization: Bearer <accessToken>`).
3. **Handshake desacoplado UI <-> Back-end:**
   - `beginAuthorization()` chama `authorize(request).await()`:
     - Se `result.hasResolution()` for `true`, retorna `BackupAuthorizationOutcome.ConsentRequired(result.pendingIntent!!.intentSender)` para a `ProfileScreen` abrir com `rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult())`.
     - Se `result.hasResolution()` for `false` e `result.accessToken != null`, busca `userinfo`, persiste metadados locais criptografados, consulta `refreshRemoteBackupInfo()`, agenda o `WorkManager` e retorna `BackupAuthorizationOutcome.Authorized(accountInfo)`.
   - `completeAuthorization(resultCode, data)` valida `resultCode == Activity.RESULT_OK` e `data != null` (caso contrário lança `BackupException(BackupErrorKind.CANCELLED, "Conexão com a conta Google cancelada.")`), extrai o `AuthorizationResult` via `getAuthorizationResultFromIntent(data)` e finaliza a ativação.
   - Falhas de configuração OAuth (`ApiException` `DEVELOPER_ERROR` / status `10`) devem ser traduzidas para `BackupException(BackupErrorKind.OAUTH_NOT_CONFIGURED, "Login Google indisponível para a assinatura atual deste APK (verifique o OAuth Client ID Android no Google Cloud).")`.

### 6.2 Decisão de Criptografia `AES-256-GCM` e Derivação de Chave (Restauração Cross-Device)

| Abordagem Avaliada | Recupera em celular novo se o antigo queimar? | Exige memorizar senha extra? | Decisão |
|---|---|---|---|
| Chave apenas no `AndroidKeyStore` | — (**Perda total** dos backups na nuvem) | ✓ | **Descartada** (invalida o objetivo de um backup em nuvem) |
| Senha manual do usuário (`PBKDF2`) | ✓ | — (risco alto de perda total por esquecimento) | **Descartada** (fora do escopo aprovado "pedindo login no Google") |
| **Chave derivada via `PBKDF2-HMAC-SHA256` vinculada ao `sub` imutável da conta Google + `salt` único de 16B por backup + `AndroidKeyStore` local** | ✓ | ✓ | **Adotada na v1.2** |

1. **Derivação da chave de backup (`AES-256`):**
   - A cada backup, gerar `salt` criptograficamente aleatório de **`16 bytes`** (`SecureRandom`) e `iv` (nonce GCM) aleatório de **`12 bytes`** (`SecureRandom`).
   - Derivar `256 bits` com `SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")` (`120_000` iterações):
     - Material base (`CharArray`, zerado com `fill('\u0000')` no `finally`):
       `"gerador-extrato-v12|drive-appdata|com.michaelhrq.geradorextrato|$googleAccountSub"`
     - `googleAccountSub` é o campo `"sub"` numérico imutável retornado pelo endpoint OIDC `userinfo` da conta Google conectada.
2. **Envelope binário autenticado (`gerador_extrato_backup.db.enc`):**
   ```text
   Offset  Tamanho   Campo            Descrição
   0       4 bytes   MAGIC            ASCII "GEBK" (0x47, 0x45, 0x42, 0x4B)
   4       1 byte    FORMAT_VERSION   0x01
   5       16 bytes  SALT             Salt aleatório (SecureRandom) do PBKDF2-HMAC-SHA256
   21      12 bytes  IV               Nonce aleatório de 96 bits do AES/GCM/NoPadding
   33      N bytes   CIPHERTEXT+TAG   Bytes do snapshot SQLite cifrados + Auth Tag GCM de 128 bits (16B)
   ```
   - Os **33 bytes** do cabeçalho (`0..32`) **devem** ser passados em `cipher.updateAAD(headerBytes)` tanto na cifragem quanto na decifragem: qualquer adulteração em `MAGIC`, `VERSION`, `SALT`, `IV` ou `CIPHERTEXT`, ou tentativa de restaurar com conta divergente, dispara `AEADBadTagException` -> `BackupException(BackupErrorKind.CORRUPTED_OR_INVALID_KEY, ...)`.
3. **Proteção local de metadados da conta (`AndroidKeyStore`):**
   - Persistir `googleAccountSub`, `email`, `lastLocalBackupAtEpochMillis` e `lastErrorMessage` em `SharedPreferences` privado (`context.getSharedPreferences("drive_backup_prefs", Context.MODE_PRIVATE)`), cifrando `googleAccountSub` e `email` com uma chave local `AES/GCM/NoPadding` de `256 bits` gerada no `AndroidKeyStore` (`alias = "gerador_extrato_backup_prefs_key"`).

### 6.3 Snapshot Consistente do Room (Backup) e Restauração Atômica (`ATTACH DATABASE`)
Todas as operações de `backupNow()`, worker noturno e `restoreLatestBackup()` devem compartilhar um **`Mutex` único** (`backupMutex.withLock`) dentro do `DriveBackupManager` para impedir concorrência.

1. **Snapshot Consistente do Room em modo WAL (compatível com SQLite 3.19 / `minSdk 26`):**
   - Criar pasta temporária privada `File(context.cacheDir, "backup_staging")` (limpa em bloco `finally`).
   - Executar `PRAGMA wal_checkpoint(TRUNCATE)` em `appDatabase.openHelper.writableDatabase`.
   - Copiar `context.getDatabasePath(AppDatabase.DATABASE_NAME)` para `staging/snapshot.db` (e, caso o arquivo `-wal` ainda exista com `length() > 0`, copiar também `-wal` para `staging/snapshot.db-wal` e abrir/fechar `SQLiteDatabase.openDatabase(snapshotDb.path, null, SQLiteDatabase.OPEN_READWRITE).close()` para consolidar 100% dos frames WAL num único arquivo `.db`).
   - Validar o snapshot antes de cifrar: abrir `staging/snapshot.db` em `OPEN_READONLY` e confirmar `PRAGMA quick_check == "ok"`.
   - Cifrar `staging/snapshot.db` -> `staging/gerador_extrato_backup.db.enc` e apagar `staging/snapshot.db` imediatamente.
2. **Restauração Atômica *In-Place* sem fechar a instância viva do `RoomDatabase`:**
   - **Por que NÃO sobrescrever o arquivo `.db` fechando `AppDatabase`:** `RoomAppContainer` mantém referências vivas aos DAOs e `Flow`s observados pelas telas Compose; fechar `AppDatabase` inutiliza permanentemente o pool de conexões até matar o processo.
   - **Procedimento transacional exato:**
     1. Baixar o backup mais recente da `appDataFolder` para `staging/restore.enc` e decifrar para `staging/restore_candidate.db`.
     2. Validar `staging/restore_candidate.db` com `SQLiteDatabase.openDatabase(..., OPEN_READONLY)`:
        - `PRAGMA integrity_check` deve retornar `"ok"`.
        - `SELECT identity_hash FROM room_master_table WHERE id = 42` deve corresponder ao hash do esquema v1 (`"436f8dcd6ce502d82f05937877cc0e7a"`).
     3. Em `val db = appDatabase.openHelper.writableDatabase` (**fora** de transação ativa), executar:
        `db.execSQL("ATTACH DATABASE ? AS backup_src", arrayOf(restoreCandidate.absolutePath))`
     4. Abrir `db.beginTransaction()` e, dentro de `try { ... db.setTransactionSuccessful() } finally { db.endTransaction(); db.execSQL("DETACH DATABASE backup_src") }`:
        - Remover linhas atuais na ordem **filho -> pai** (`DELETE FROM main.service_items`, `DELETE FROM main.services`, `DELETE FROM main.activities`, `DELETE FROM main.clients`, `DELETE FROM main.company_profile`).
        - Inserir todas as linhas preservando `id`s originais na ordem **pai -> filho**:
          - `company_profile` (forçando `logo_path = NULL`)
          - `clients`
          - `activities`
          - `services` (forçando `company_logo_path = NULL` e `pdf_file_path = NULL`, pois caminhos locais do aparelho antigo não existem no aparelho novo e o `PdfProvider` regera o PDF sob demanda)
          - `service_items`
     5. Acionar `appDatabase.invalidationTracker.refreshVersionsAsync()` para atualizar instantaneamente o Dashboard, Clientes, Atividades e Perfil sem reiniciar o app.
     6. Apagar todos os arquivos de `cacheDir/backup_staging` no `finally`.

### 6.4 Google Drive REST API v3 (`HttpsURLConnection` + `org.json`)
- **Listagem do último backup:**
  `GET https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=name%3D'gerador_extrato_backup.db.enc'%20and%20trashed%3Dfalse&orderBy=modifiedTime%20desc&pageSize=10&fields=files(id,name,size,modifiedTime)`
- **Upload seguro (*Create-then-Prune*):**
  1. Enviar **novo** arquivo via `POST https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,size,modifiedTime` com metadados `{"name":"gerador_extrato_backup.db.enc","parents":["appDataFolder"],"mimeType":"application/octet-stream"}` + payload binário cifrado (`connectTimeout = 15_000`, `readTimeout = 30_000`).
  2. Somente **após** receber HTTP `200` do novo arquivo, listar e remover (`DELETE https://www.googleapis.com/drive/v3/files/{oldId}`) snapshots antigos excedentes mantendo até `DriveBackupContract.MAX_REMOTE_BACKUPS_RETENTION` (`3`) cópias recentes (evitando perda do backup anterior se a rede cair durante o upload).
- **Download na restauração:**
  `GET https://www.googleapis.com/drive/v3/files/{fileId}?alt=media`
- **Renovação silenciosa em `401 Unauthorized`:**
  Chamar `GoogleAuthUtil.clearToken(context, expiredToken)` em `Dispatchers.IO` (na versão `play-services-auth:21.3.0`, em vez de `AuthorizationClient.clearToken(ClearTokenRequest)`) e repetir `authorize(request).await()` silenciosamente uma vez; se exigir `hasResolution()`, gravar `lastErrorMessage` solicitando reconexão no Perfil e lançar `BackupException(BackupErrorKind.AUTH_REQUIRED, ...)`.

### 6.5 Agendamento Diário Próximo das `00:00` com `WorkManager`
1. **Cálculo puro do atraso inicial até a próxima meia-noite local (`ZoneId.systemDefault()`):**
   ```kotlin
   fun computeInitialDelayUntilNextMidnight(now: ZonedDateTime): Duration {
       val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
       val delay = Duration.between(now, nextMidnight)
       return if (delay.toMinutes() < 1L) Duration.ofMinutes(1) else delay
   }
   ```
2. **Parâmetros do `PeriodicWorkRequestBuilder<DailyDriveBackupWorker>(24, TimeUnit.HOURS)`:**
   - Nome único: `DriveBackupContract.UNIQUE_PERIODIC_WORK_NAME` (`"gerador_extrato_daily_drive_backup"`).
   - `Constraints`: `NetworkType.CONNECTED`.
   - `initialDelay`: `computeInitialDelayUntilNextMidnight(ZonedDateTime.now())`.
   - `BackoffCriteria`: `BackoffPolicy.EXPONENTIAL`, `15, TimeUnit.MINUTES`.
   - **Política de enfileiramento (`ExistingPeriodicWorkPolicy`):**
     - Ao conectar/reconectar conta Google: `ExistingPeriodicWorkPolicy.UPDATE` (ancora na próxima `00:00`).
     - Na inicialização do app quando a conta já está conectada: `ExistingPeriodicWorkPolicy.KEEP` (preserva a âncora das `00:00` sem adiar o agendamento a cada abertura do app durante o dia).
     - Ao desconectar a conta: `WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)`.
   - **Política de retorno do `DailyDriveBackupWorker`:**
     - Sucesso -> `Result.success()`
     - Erro transitório (`NETWORK_ERROR`) com `runAttemptCount < 3` -> `Result.retry()`
     - Sem conta / `AUTH_REQUIRED` / tentativas esgotadas -> persistir mensagem em `BackupState.lastErrorMessage` e retornar `Result.failure()` para aguardar o ciclo seguinte sem drenar bateria.

### 6.6 Consumo na UI (`ProfileScreen` / `ProfileViewModel` — Issue `#16`)
Adicionar na `ProfileScreen` a seção **"Backup no Google Drive"**, observando `driveBackupManager.state`:
- **Quando desconectado (`connectedAccount == null`):**
  - Texto explicativo curto: *"Salva automaticamente uma cópia criptografada dos seus clientes, atividades e serviços na pasta privada do Google Drive todos os dias por volta de 00:00."*
  - Botão `"Conectar conta Google"` (dispara `beginAuthorization()` e, se retornar `ConsentRequired`, abre `StartIntentSenderForResult`).
- **Quando conectado (`connectedAccount != null`):**
  - Exibir e-mail conectado, status do agendamento diário (~00:00), data/hora do **último backup deste aparelho** (`lastLocalBackupAtEpochMillis`) e, se existir, data/hora/tamanho do **último backup na nuvem** (`latestRemoteBackup`).
  - Botão `"Fazer backup agora"` (`backupNow()`).
  - Botão `"Restaurar último backup"` (habilitado quando `operationInProgress == null`, abrindo **`AlertDialog` de confirmação obrigatória** avisando que os dados atuais do aparelho serão substituídos pelo último backup da conta Google).
  - Botão secundário `"Desconectar conta"` (`disconnectAccount()`).
  - Exibir `lastErrorMessage` (quando não nulo) e feedback via `Snackbar`.

---

## 7. Especificações Mantidas da Base v1.0 / v1.1 (PIX, PDF A4 e WhatsApp)

### 7.1 Payload PIX BR Code (EMV + CRC16-CCITT)
- Estrutura TLV EMVCo (`00`, `26` com `br.gov.bcb.pix` + chave sanitizada `1..77` chars, `52="0000"`, `53="986"`, `54` somente quando `amountCents > 0L`, `58="BR"`, `59` nome ASCII sem acento máx. 25 chars, `60` cidade ASCII sem acento e sem sufixo `-UF` máx. 15 chars, `62.05="***"`, `6304` + CRC16-CCITT `0x1021` init `0xFFFF`).
- Vetores oficiais de regressão mantidos intactos:
  - `computeCrc16("123456789")` -> `"29B1"`
  - `R$ 150,00` (`15000L`, `Silvestre Climatização`, `Manaus-AM`, CNPJ `68.989.057/0001-07`) -> final `6304E14F`
  - `R$ 0,00` (`0L`, sem campo `54`) -> final `63040B95`

### 7.2 Layout PDF A4 (`595 x 842 pt`, sem logo e com máscaras na v1.2)
- Página A4 (`595 x 842 pt`), margens `36 pt` (`PdfLayoutSpec`), fonte **Inter v4.1** embutida em `assets/fonts/`, sem data de vencimento.
- **Cabeçalho da Empresa (v1.2):** renderizado sempre em modo sem logo (`hasLogo = false`), exibindo nome da empresa, `CNPJ: <formatTaxId>`, telefone alinhado à direita `<formatPhone>`, endereço/cidade, `CEP: <formatCep>` e coluna direita `DATA DE CRIAÇÃO` (`dd/MM/yyyy`).
- **Card do Cliente (v1.2):** nome, `CNPJ/CPF: <formatTaxId> • Tel: <formatPhone>` e localização multilinha.
- **Tabela de Atividades + Observações condicionais + Rodapé em 2 colunas** (QR Code PIX à esquerda + Dados bancários à direita) com paginação automática quando `y + blockHeight > 806 pt`.

### 7.3 Compartilhamento Nativo via WhatsApp (`FileProvider`)
- Arquivo gravado em `File(filesDir, "pdfs/<orcamento|recibo>_<id>_<yyyyMMdd>.pdf")`, exposto via `${applicationId}.fileprovider` (`FLAG_GRANT_READ_URI_PERMISSION`) priorizando `com.whatsapp` -> `com.whatsapp.w4b` -> `Intent.createChooser`.

---

## 8. Decisões Técnicas (Custo, Risco e Porquê para Operação Solo)

| Decisão | Escolha Adotada | Alternativa Descartada | Porquê (Custo / Benefício Solo) |
|---|---|---|---|
| Valores monetários e datas | `Long` em centavos + `LocalDate` ISO (`YYYY-MM-DD`) | `Double` / `Long` epoch UTC | Precisão inteira no `SUM()` do SQLite e zero bug de fuso horário (`UTC-04:00`) no Dashboard. |
| Remoção da logo no Room (v1.2) | Manter `AppDatabase(version = 1)` gravando `NULL` nas colunas anuláveis `logo_path`/`company_logo_path` | Migração `version = 2` com `DROP COLUMN` ou recriação de tabelas | SQLite do Android 8–13 (`minSdk 26`) não suporta `DROP COLUMN`; manter `version = 1` elimina 100% do risco de migração e preserva upgrades e restaurações. |
| Cliente Google Drive REST (v1.2) | `HttpsURLConnection` + `org.json` nativos do Android | `google-api-services-drive` + Guava / Retrofit + OkHttp | São apenas 4 chamadas REST; evita inflar o APK (~2,4 MB) com +10 MB de dependências transitivas e elimina conflitos de R8. |
| Autenticação Google (v1.2) | `Identity.getAuthorizationClient` (`play-services-auth:21.3.0`) com escopo `drive.appdata` | `GoogleSignInClient` (depreciado) ou escopo amplo `auth/drive` | API oficial vigente, renova token silenciosamente no `WorkManager` e isola o app à sua pasta oculta sem ver arquivos pessoais do usuário. |
| Chave `AES-256-GCM` do backup (v1.2) | `PBKDF2WithHmacSHA256` (`120k` iterações) sobre `sub` da conta Google + `salt` 16B + `AAD` 33B | Chave exclusiva no `AndroidKeyStore` ou senha extra obrigatória | Uma chave só no Keystore morre junto com o aparelho quebrado; a derivação vinculada ao `sub` + `salt` autenticado permite restaurar em celular novo apenas logando na conta Google. |
| Restauração do banco (v1.2) | `ATTACH DATABASE` transacional + `invalidationTracker.refreshVersionsAsync()` | Fechar `RoomDatabase`, sobrescrever `.db` e matar o processo | Mantém DAOs e `Flow`s vivos, atualiza todas as telas em tempo real, garante rollback ACID integral se falhar e limpa `pdf_file_path` de outro aparelho. |

---

## 9. Segurança, Privacidade, R8 e Pré-requisitos Externos

1. **Privilégio Mínimo de Rede e Escopo OAuth (`drive.appdata`):**
   - `INTERNET` e `ACCESS_NETWORK_STATE` são usadas exclusivamente para `googleapis.com` sob TLS (`HttpsURLConnection`).
   - O escopo `https://www.googleapis.com/auth/drive.appdata` impede por design no servidor do Google qualquer leitura ou modificação de documentos pessoais fora da `appDataFolder`.
   - `android:allowBackup="false"` permanece obrigatório no `AndroidManifest.xml` para bloquear upload automático do `.db` sem criptografia pelo Auto Backup do Android.
2. **Integridade Criptográfica e Limpeza de Temporários:**
   - Nunca reutilizar nonce/IV no `AES-256-GCM`: gerar sempre `12 bytes` inéditos via `SecureRandom` a cada backup.
   - Autenticar o cabeçalho de `33 bytes` (`GEBK` + versão + salt + IV) com `cipher.updateAAD(headerBytes)` e validar `PRAGMA integrity_check` antes de iniciar a transação de restauração.
   - Apagar qualquer cópia temporária em texto claro (`cacheDir/backup_staging/*.db`) em bloco `finally` imediatamente após cifrar ou restaurar, e jamais expor `databases/` ou `backup_staging/` em `res/xml/file_paths.xml`.
3. **Regras R8 / ProGuard (`app/proguard-rules.pro`):**
   - Já configuradas nesta branch base para preservar `ServiceLoader` (`AppContainerFactory`), `RoomDatabase`/DAOs/Entities, construtores `(Context, WorkerParameters)` de `androidx.work.ListenableWorker`, modelos de `domain.model.**`, contratos/enums de `backup.**` e `com.google.zxing.**`.
4. **Pré-requisito Externo no Google Cloud Console (Ação Administrativa do Usuário — Zero Segredo no Código):**
   - O `AuthorizationClient` no Android **não usa `client_secret` nem chave de API no repositório**: o Google valida o par `(packageName = "com.michaelhrq.geradorextrato", SHA-1 do certificado de assinatura do APK)`.
   - Para testar o login/backup real em dispositivo físico, o proprietário deve cadastrar uma única vez no Google Cloud Console:
     1. Ativar a **Google Drive API** no projeto.
     2. Configurar a **Tela de Permissão OAuth** adicionando o escopo `.../auth/drive.appdata` (e o e-mail de teste em *Test users* enquanto o app estiver em modo *Testing*).
     3. Criar uma credencial **OAuth 2.0 Client ID** do tipo **Android** com `Package name = com.michaelhrq.geradorextrato` e o fingerprint **SHA-1** da keystore usada para assinar o APK (`debug.keystore` local / CI ou keystore de release).
