# STOP! — Adedonha solo contra o relógio

Jogo para Android (Java + layouts XML) inspirado na brincadeira de STOP/Adedonha, jogado por uma
pessoa contra o relógio. As partidas são registradas e consultadas em um **WebService REST (JSON)**.

- **Aplicativo:** `app/` — Android Studio, Java 17, layouts XML, minSdk 26 (Android 8.0), targetSdk 35
- **WebService:** `servidor/` — Node.js (≥ 18), sem dependências externas

---

## 1. Regras do jogo

1. A partida tem **3 rodadas**. Em cada uma, uma **letra é sorteada** (sem repetir na mesma partida)
   e aparecem algumas **categorias** sorteadas entre: Nome, Animal, Fruta, Cor, País, Cidade,
   Profissão, Comida, Objeto e Parte do corpo.
2. O jogador escreve, para cada categoria, uma palavra que **comece com a letra sorteada**.
3. Cada resposta é validada **enquanto o jogador digita**:
   - ✓ **verde** — palavra aceita (+10 pontos);
   - ✗ **vermelho** — começa com outra letra (o campo "treme");
   - ? **amarelo** — começa com a letra certa, mas não está no dicionário da categoria;
   - acentos, maiúsculas, hífens e plural simples ("bananas") são ignorados.
4. A rodada termina quando o jogador aperta **STOP!** ou quando o **tempo acaba**.
5. Pontuação da rodada:
   - **10 pontos** por palavra aceita;
   - **+20** se todas as categorias estiverem certas (rodada perfeita);
   - **+1 ponto por segundo restante** se o jogador apertar STOP com a rodada perfeita;
   - tudo multiplicado pelo multiplicador da dificuldade.

   Isso cria a principal decisão do jogo: **apertar STOP cedo** para ganhar bônus de tempo ou
   **gastar mais tempo** para garantir todas as categorias.
6. Dificuldades:

   | Dificuldade | Tempo por rodada | Categorias | Multiplicador |
   |-------------|------------------|------------|---------------|
   | Fácil       | 90 s             | 4          | x1            |
   | Normal      | 60 s             | 5          | x1,5          |
   | Difícil     | 40 s             | 6          | x2            |

O dicionário fica em `app/src/main/assets/palavras.json` (cerca de 2.900 palavras) e pode ser ampliado
sem mexer no código.

---

## 2. Funcionalidades e onde estão no código

| Requisito | Implementação |
|-----------|---------------|
| Tela inicial com nome/identidade visual, botões de jogar e histórico e o recorde | `MainActivity.java`, `res/layout/activity_main.xml` (logo em `drawable/logo_octogono.xml`) |
| Mecânica com desafio, pontuação em tempo real, tempo limite e feedback visual | `JogoActivity.java` (UI, cronômetro, animações) + `jogo/MotorStop.java` (regras) + `jogo/Dicionario.java` (validação) |
| Nova partida após o término | Botão **Jogar novamente** no diálogo de fim de jogo |
| SharedPreferences: recorde (salvar, exibir, atualizar, persistir) | `dados/Preferencias.java` (`getRecorde`, `atualizarRecordeSeMaior`). Também guarda apelido, dificuldade, endereço do servidor e a fila offline |
| AlertDialog de fim de partida com pontuação e opções jogar novamente / tela inicial | `JogoActivity.finalizarPartida()` + `layout/dialog_fim_partida.xml` |
| AlertDialog opcional de desistência | `JogoActivity.confirmarDesistencia()` (botão X ou voltar; o tempo fica pausado) |
| POST da partida no WebService | `rede/ApiPartidas.registrarPartida()` |
| GET das partidas | `rede/ApiPartidas.listarPartidas()` |
| Histórico de Jogadas com RecyclerView (últimas 10, top 10, destaque para o top 3, aviso de vazio/erro) | `HistoricoActivity.java`, `historico/PartidaAdapter.java`, `layout/activity_historico.xml`, `layout/item_partida.xml` |
| Jogo funciona sem o WebService | O recorde é local; partidas sem conexão vão para uma fila e são reenviadas depois |

**Extras (opcionais/AED):** níveis de dificuldade, efeitos sonoros (`util/Sons.java`, gerados com
`ToneGenerator`, sem arquivos de áudio), animações (sorteio da letra, placar, campos, cronômetro nos
últimos 10 s), fila de envio offline, endereço do servidor configurável no app e testes unitários
(`app/src/test/.../MotorStopTest.java`).

---

## 3. Integração com o WebService

### 3.1 Endpoints

| Método | Rota | Descrição |
|--------|------|-----------|
| `POST` | `/partidas` | Registra uma partida. Responde `201 Created` com a partida e o `id` |
| `GET`  | `/partidas?ordem=recentes&limite=10` | Últimas partidas (mais recentes primeiro) |
| `GET`  | `/partidas?ordem=pontuacao&limite=10` | Maiores pontuações |
| `GET`  | `/partidas/:id` | Uma partida específica |
| `GET`  | `/` | Informações do serviço |

### 3.2 JSON enviado pelo app (POST)

```json
{
  "jogador": "Ana",
  "data": "2026-11-30T20:15:03-03:00",
  "pontuacao": 152,
  "duracaoSegundos": 134,
  "novoRecorde": true,
  "dificuldade": "NORMAL",
  "acertos": 12,
  "rodadas": 3,
  "idLocal": "23fdbd6d-e6a1-4464-909b-dd47beeb2bf7"
}
```

Os cinco campos exigidos (jogador, data, pontuação, duração e novo recorde) são **validados pelo servidor**.
Se algum faltar, ele responde `400` com a lista de erros.
O `idLocal` é gerado no aparelho e evita duplicar a partida se ela for reenviada depois de uma falha de rede.

### 3.3 JSON devolvido pelo servidor

```json
{
  "id": 1,
  "jogador": "Ana",
  "data": "2026-11-30T20:15:03-03:00",
  "pontuacao": 152,
  "duracaoSegundos": 134,
  "novoRecorde": true,
  "dificuldade": "NORMAL",
  "acertos": 12,
  "rodadas": 3,
  "idLocal": "23fdbd6d-e6a1-4464-909b-dd47beeb2bf7",
  "registradoEm": "2026-11-30T23:15:03.512Z"
}
```

O `GET /partidas` devolve um array desses objetos.

### 3.4 Como o app consome o serviço

- `HttpURLConnection` + `org.json`, executados em uma thread de fundo (`ExecutorService`). O resultado volta para a
  thread principal por um `Handler`.
- Timeouts: 5 s para conectar e 8 s para ler.
- **Sem conexão:** a partida é salva em uma fila no SharedPreferences e reenviada automaticamente ao abrir a tela inicial
  ou o histórico. A tela inicial mostra quantas partidas estão pendentes.
- O histórico mostra, no rodapé, a última chamada HTTP feita (método, URL, status e tempo), por exemplo
  `GET http://10.0.2.2:3000/partidas?ordem=recentes&limite=10 → HTTP 200 · 14 ms · 10 registros`.

### 3.5 Como ver as chamadas HTTP e o JSON

- **No Android Studio (Logcat):** filtre por `tag:STOP_HTTP`. Cada requisição registra o método, a URL,
  o JSON enviado, o status HTTP, o tempo e o JSON recebido.
- **No terminal do servidor:** cada requisição é impressa com o JSON recebido e o enviado:
  ```
  [20:35:57] POST /partidas -> 201 (3 ms)
     JSON recebido: {"jogador":"Sora","data":"2026-11-30T20:35:56-03:00","pontuacao":30,...}
     JSON enviado:  {"id":1,"jogador":"Sora",...}
  ```

---

## 4. Como executar

### 4.1 WebService

```bash
cd servidor
node server.js          # ou: npm start
```

O servidor sobe na porta **3000** (use `PORT=4000 node server.js` para trocar a porta) e mostra os endereços de acesso.
Os dados ficam em `servidor/dados/partidas.json`.

Teste rápido com curl:

```bash
curl -X POST http://localhost:3000/partidas \
     -H "Content-Type: application/json" \
     -d '{"jogador":"Ana","data":"2026-11-30T20:15:03-03:00","pontuacao":152,"duracaoSegundos":134,"novoRecorde":true}'

curl "http://localhost:3000/partidas?ordem=pontuacao&limite=10"
```

### 4.2 Aplicativo

1. Abra a pasta `JogoStop` no Android Studio e aguarde a sincronização do Gradle.
2. Rode o app em um emulador ou celular.
3. Endereço do servidor (toque no texto **WebService: …** no rodapé da tela inicial para alterar):
   - **Emulador:** `http://10.0.2.2:3000` (padrão; `10.0.2.2` é o computador visto de dentro do emulador);
   - **Celular físico:** `http://IP_DO_COMPUTADOR:3000` (o servidor mostra esse IP ao iniciar; celular e computador
     precisam estar na mesma rede Wi-Fi).

O app usa HTTP sem criptografia apenas para o servidor local de desenvolvimento
(`android:usesCleartextTraffic="true"` no `AndroidManifest.xml`).

### 4.3 Testes unitários

```bash
./gradlew testDebugUnitTest
```

---

## 5. Roteiro sugerido para a demonstração

1. Inicie o servidor (`node server.js`) e deixe o terminal visível.
2. Abra o app, digite o apelido, escolha a dificuldade e toque em **Nova partida**.
3. Jogue as 3 rodadas mostrando os campos ficando verdes, vermelhos e amarelos e o placar subindo.
4. No fim, mostre o diálogo com a pontuação, o "Novo recorde!" e a confirmação **Partida registrada no servidor (id N)**.
   No terminal aparecem o `POST /partidas` e o JSON.
5. Volte à tela inicial (o recorde foi atualizado) e abra o **Histórico de Jogadas**: alterne entre
   **Últimas 10** e **Top 10** e mostre as medalhas do top 3 e a linha do `GET` no rodapé.
6. *(Opcional)* Pare o servidor: o histórico mostra a mensagem de erro e uma partida jogada vai para a fila. Ao religar o servidor
   e voltar à tela inicial, a partida pendente é enviada.

---

## 6. Estrutura do projeto

```
JogoStop/
├── app/src/main/
│   ├── java/br/com/jogostop/
│   │   ├── MainActivity.java          tela inicial
│   │   ├── JogoActivity.java          partida (UI, cronômetro, diálogos)
│   │   ├── HistoricoActivity.java     histórico (RecyclerView + GET)
│   │   ├── BaseActivity.java          ajuste de barras do sistema e do teclado
│   │   ├── jogo/                      regras: MotorStop, Dicionario, Dificuldade, ...
│   │   ├── rede/                      ApiPartidas (HTTP/JSON) e o modelo Partida
│   │   ├── dados/Preferencias.java    SharedPreferences
│   │   ├── historico/PartidaAdapter.java
│   │   └── util/                      Sons, Formatos
│   ├── assets/palavras.json           dicionário das categorias
│   └── res/                           layouts XML, cores, textos, ícones
├── app/src/test/                      testes unitários (JUnit)
└── servidor/
    ├── server.js                      WebService REST
    └── dados/partidas.json            criado automaticamente
```
