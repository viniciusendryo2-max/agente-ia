# grok-style-bot

Agente conversacional no estilo Grok: direto, espirituoso e com sarcasmo leve.

Feito com o [Mistral Agents SDK](https://docs.mistral.ai/) (`mistralai-agents`).

Ferramentas do agente:

- `now`: data e hora atuais em qualquer fuso IANA
- `calculate`: expressões matemáticas (parser AST seguro)
- `pick`: sorteio entre opções
- `web_search`: busca na web pelo conector do Mistral, sem sign-in
  (`agents.pattern.connector.WebSearch()`). Roda na plataforma: para testar em
  local, é preciso ter `MISTRAL_API_KEY` definida.

## Requisitos

- Python 3.12+
- [uv](https://docs.astral.sh/uv/getting-started/installation/)
- Uma chave de API do Mistral com permissão de criação de chaves no seu workspace

## Configuração

Crie um arquivo `.env` na raiz do projeto (ou exporte no shell):

```
MISTRAL_API_KEY=sua-chave-aqui
```

## Uso

Chat interativo no terminal:

```bash
uv run agents chat
```

Uma mensagem e sai:

```bash
uv run agents chat -m "Me conta uma piada sobre metrôs"
```

Rodar do Python:

```bash
uv run --env-file .env python main.py
```

## Deploy

Para publicar no Mistral Studio (deployment gerenciado):

```bash
uv run agents deploy
```

O deploy exige um papel no workspace com acesso a Workflows (por exemplo
Developer ou Workspace Contributor) e a variável `MISTRAL_API_KEY` definida.
