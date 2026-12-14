# App Android do Grok Style Bot

Chat nativo Android que fala com a API do Mistral usando a mesma persona
do agente Python (`../main.py`).

Sem dependências externas: UI programática (sem XML de layout), HTTP com
`HttpURLConnection` e JSON com `org.json`. Só Kotlin + SDK Android.

## Gerar o APK

1. Abra a pasta `android/` no Android Studio (Hedgehog ou mais novo).
2. Aguarde o sync do Gradle (baixa AGP 8.5.2 e Kotlin 2.0.20 na primeira vez).
3. `Build > Build App Bundle(s) / APK(s) > Build APK(s)`.
4. O APK sai em `app/build/outputs/apk/debug/app-debug.apk`.

Por linha de comando é preciso ter Gradle 8.7+ e JDK 17 instalados (o wrapper
`gradlew` é gerado pelo Android Studio na primeira abertura):

```bash
cd android
gradle assembleDebug
```

## Como funciona

- Na primeira abertura o app pede a `MISTRAL_API_KEY` (crie em
  https://console.mistral.ai/api-keys). A chave fica salva apenas no
  `SharedPreferences` do aparelho — nunca no código.
- O botão 🔑 no topo troca a chave.
- O histórico da conversa fica em memória: fechar o app zera a conversa.

## Limitações

- Sem streaming: a resposta chega inteira quando o servidor termina.
- Sem as tools `now`/`calculate`/`pick` nem o conector de busca web do
  agente Python — o app conversa direto com `chat/completions`. Para ter
  as tools no celular, o caminho é: `agents deploy` no agente Python e o
  app apontando para o endpoint do agente, em vez da API de chat.
