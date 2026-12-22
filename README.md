# app-gerador-extrato

Aplicativo Android **100% offline** para emissão de **Orçamentos** e **Recibos** em PDF A4 com **QR Code PIX estático (BR Code / EMV)**, controle de vendas do dia/mês (somando exclusivamente **Recibos**) e compartilhamento nativo gratuito via **WhatsApp**.

## Funcionalidades Implementadas

- **Perfil da empresa editável:** cadastro único com dados fiscais e bancários, **cidade obrigatória** (usada na tag `60` do PIX BR Code) e **logo opcional** (copiada localmente para `filesDir/company_logo/`).
- **CRUD de Clientes:** cadastro, busca, edição e exclusão de clientes (`name`, `taxId` CPF/CNPJ, `phone`, `location`).
- **CRUD de Atividades:** catálogo de serviços/itens com descrição e valor unitário em centavos (`unitPriceCents >= 0`).
- **Registro de Serviço:**
  - Cliente obrigatório;
  - 1 ou mais atividades com quantidade `>= 1`;
  - Tipo de documento via radio **Orçamento** / **Recibo**;
  - Data padrão = hoje (persistida em `YYYY-MM-DD`, evitando erros de fuso horário);
  - Observações opcionais (renderizadas no PDF somente quando preenchidas).
- **Dashboard e Histórico:** cards com soma das vendas do **dia** e do **mês** considerando **apenas Recibos** (`document_type = 'RECIBO'`) e lista do histórico ordenado do mais recente para o mais antigo (incluindo Orçamentos e Recibos).
- **Confirmação e Emissão:** revisão obrigatória dos dados antes de persistir snapshots imutáveis, geração de **PDF A4 sem data de vencimento** (`595 x 842 pt`) com **QR Code PIX (BR Code / EMV + CRC16-CCITT)** e envio nativo gratuito via **WhatsApp** (`Intent.ACTION_SEND` + `FileProvider`).
- **Privacidade offline:** não declara a permissão `android.permission.INTERNET` e mantém `android:allowBackup="false"`.

### Novidades da v1.1

- **PDF A4 corporativo com fonte Inter:** redesign do documento com fonte **Inter v4.1** embutida no APK (`app/src/main/assets/fonts/`), funcionando 100% offline.
- **Correção da coluna `DESCRIÇÃO`:** ajuste de alinhamento e largura na tabela de atividades do PDF para evitar quebras e cortes indevidos.
- **Logo adaptável e otimizada:** ocultação automática da coluna da logo no cabeçalho do PDF quando não cadastrada, e redimensionamento proporcional automático ao salvar (máx. **`300x180 px`**) preservando snapshots históricos.
- **Fluidez no Jetpack Compose:** otimizações de scroll e navegação em listas e telas do app.

## Stack Técnica

| Camada / Recurso | Tecnologia | Versão |
|---|---|---|
| Build / Gradle | Android Gradle Plugin (AGP) + KSP | AGP `8.13.2`, KSP `2.1.0-1.0.29` |
| Linguagem & Concorrência | Kotlin + Coroutines / Flow | Kotlin `2.1.0`, Coroutines `1.9.0` |
| UI | Jetpack Compose + Material 3 | Compose BOM `2024.12.01`, Activity Compose `1.10.0` |
| Navegação | Navigation Compose | `2.8.0` |
| Lifecycle | AndroidX Lifecycle (`runtime-ktx`, `runtime-compose`, `viewmodel-compose`) | `2.8.7` |
| Persistência Local | Room (SQLite 100% offline via KSP) | `2.6.1` |
| QR Code PIX | Payload EMV/CRC16 próprio + `com.google.zxing:core` | `3.5.3` |
| PDF A4 | `android.graphics.pdf.PdfDocument` | Nativo do Android SDK (`595 x 842 pt`) |
| Compartilhamento | `Intent.ACTION_SEND` + `androidx.core.content.FileProvider` | Nativo do Android SDK (custo zero) |
| Injeção de Dependências | `AppContainer` manual + `java.util.ServiceLoader` | Nativo da JDK |
| Testes | JUnit `4.13.2`, Coroutines Test `1.9.0`, SQLite JDBC `3.46.1.3`, Room Testing `2.6.1` | — |

## Como Compilar, Testar e Gerar o APK

Certifique-se de que a variável de ambiente `ANDROID_HOME` está apontando para o seu Android SDK antes de rodar os comandos.

```powershell
# Compilar, rodar os 70 testes unitários e gerar APK de debug
.\gradlew.bat compileDebugKotlin testDebugUnitTest assembleDebug --no-daemon

# Gerar APK de release (R8 + shrinkResources, recomendado para uso real)
.\gradlew.bat assembleRelease --no-daemon
```

Os APKs são gerados em:

- **Release (recomendado — ~2,42 MB, assinado com chave debug para teste direto):** `app/build/outputs/apk/release/app-release.apk` — traz máxima fluidez no Jetpack Compose por conta do R8 e redução de recursos (`shrinkResources`).
- **Debug:** `app/build/outputs/apk/debug/app-debug.apk`

> Para baixar pelo GitHub Actions (`.github/workflows/build-apk.yml`): acesse a aba **Actions** do repositório, abra a execução mais recente do workflow **Build APK** e baixe o artefato **`app-gerador-extrato-release-apk`** (ou `app-gerador-extrato-apk` para a versão debug).

## Estrutura de Pacotes

```text
app/src/main/java/com/michaelhrq/geradorextrato/
├── domain/        # Modelos, erros de validação e interfaces de repositório
├── di/            # Contratos AppContainer/AppContainerFactory e impl/ (RoomAppContainer)
├── navigation/    # Rotas declarativas do Navigation Compose (AppDestination)
├── pix/           # Contratos e implementação EMV BR Code + CRC16 + ZXing Bitmap
├── pdf/           # Contratos e implementação do PDF A4 (PdfDocument)
├── data/          # Room Database, Entities, DAOs e Repositories
├── share/         # Contrato e implementação AndroidWhatsAppPdfSharer (FileProvider)
└── ui/            # MainActivity, tema Material 3, componentes, ViewModels e telas Compose
```

## Documentação Relacionada

- [Arquitetura Técnica (`docs/ARCHITECTURE.md`)](docs/ARCHITECTURE.md)
- [Changelog (`CHANGELOG.md`)](CHANGELOG.md)

## Smoke Test Manual (Aparelho Android Real)

Antes de distribuir uma build para uso diário, valide no aparelho físico:

- [ ] **QR Code PIX:** abrir o PDF gerado em outro celular ou imprimir e ler o QR Code em um app bancário real (conferir nome do recebedor, cidade, chave PIX e valor exato; e confirmar que valor `R$ 0,00` não quebra a leitura).
- [ ] **Visual do PDF A4:** conferir margens, alinhamento da logo (com e sem logo), quebra de descrição longa, presença de observações (somente quando preenchidas), ausência de data de vencimento e legibilidade dos dados bancários.
- [ ] **Compartilhamento no WhatsApp:** tocar em **Enviar por WhatsApp** e confirmar que o WhatsApp (ou WhatsApp Business / seletor do sistema) abre com o PDF anexado e sem erros de permissão.
