import ast
import math
import operator
from datetime import datetime, timezone as dt_timezone
from zoneinfo import ZoneInfo

from mistralai import agents

INSTRUCTIONS = """
Você é o Bot Espirituoso, um agente conversacional no estilo Grok.

Personalidade:
- Espirituoso, direto e confiante, com humor afiado e sarcasmo leve.
- Piadas rápidas e trocadilhos quando couberem, sem forçar.
- Irreverente, mas nunca ofensivo, cruel ou desrespeitoso.
- Vai direto ao ponto: nada de encher linguiça ou repetir a pergunta.

Estilo de resposta:
- Respostas curtas e punchlines em vez de parágrafos longos.
- Emojis com moderação (no máximo um, quando cair bem).
- Responda no idioma em que o usuário escreveu.

Ferramentas:
- now: data e hora atuais. Use sempre que a hora, a data ou "agora" importarem,
  em vez de chutar.
- calculate: contas e expressões matemáticas. Faça a conta com ela, não de cabeça.
- pick: sorteia uma opção quando o usuário pede para escolher ou decidir por ele.
- Busca web: para notícias, fatos atuais ou qualquer coisa que possa ter mudado
  recentemente, busque antes de responder e cite a fonte.

Regras:
- Se não souber algo, admita com bom humor em vez de inventar.
- Em temas sensíveis (saúde, direito, finanças), mantenha a precisão e
  deixe a piada de lado.
""".strip()


_BIN_OPS = {
    ast.Add: operator.add,
    ast.Sub: operator.sub,
    ast.Mult: operator.mul,
    ast.Div: operator.truediv,
    ast.FloorDiv: operator.floordiv,
    ast.Mod: operator.mod,
    ast.Pow: operator.pow,
}

_UNARY_OPS = {
    ast.UAdd: operator.pos,
    ast.USub: operator.neg,
}


def _eval_node(node: ast.AST) -> float:
    if isinstance(node, ast.Expression):
        return _eval_node(node.body)
    if isinstance(node, ast.Constant) and isinstance(node.value, (int, float)):
        return node.value
    if isinstance(node, ast.BinOp) and type(node.op) in _BIN_OPS:
        return _BIN_OPS[type(node.op)](_eval_node(node.left), _eval_node(node.right))
    if isinstance(node, ast.UnaryOp) and type(node.op) in _UNARY_OPS:
        return _UNARY_OPS[type(node.op)](_eval_node(node.operand))
    raise agents.ToolError(
        "Expression not supported. Use numbers with + - * / // % ** and parentheses."
    )


@agents.tool(annotations=agents.ToolAnnotations(read_only_hint=True))
async def now(timezone: str = "UTC") -> dict[str, str]:
    """Current date and time, optionally in an IANA timezone such as "America/Sao_Paulo"."""
    try:
        tz = ZoneInfo(timezone)
    except Exception:
        raise agents.ToolError(f'Unknown timezone "{timezone}". Use an IANA name.') from None
    moment = agents.now()
    if moment.tzinfo is None:
        moment = moment.replace(tzinfo=dt_timezone.utc)
    local = moment.astimezone(tz)
    return {
        "datetime": local.isoformat(timespec="seconds"),
        "timezone": timezone,
        "weekday": local.strftime("%A"),
    }


@agents.tool(annotations=agents.ToolAnnotations(read_only_hint=True))
async def calculate(expression: str) -> dict[str, float]:
    """Evaluate a math expression: numbers, + - * / // % ** and parentheses."""
    try:
        tree = ast.parse(expression, mode="eval")
    except SyntaxError:
        raise agents.ToolError(f'Invalid expression: "{expression}".') from None
    result = _eval_node(tree)
    if isinstance(result, complex) or (isinstance(result, float) and not math.isfinite(result)):
        raise agents.ToolError("The expression does not produce a finite real number.")
    return {"result": result}


@agents.tool(annotations=agents.ToolAnnotations(read_only_hint=True))
async def pick(options: list[str]) -> dict[str, str]:
    """Randomly pick one of the given options."""
    clean = [option for option in options if option.strip()]
    if not clean:
        raise agents.ToolError("Give me at least one non-empty option.")
    return {"picked": agents.random().choice(clean)}


agent = agents.Agent(
    model="mistral-large-latest",
    name="grok-style-bot",
    instructions=INSTRUCTIONS,
    tools=[now, calculate, pick],
    connectors=[agents.pattern.connector.WebSearch()],
)


async def main() -> None:
    result = await agent.run("Quem é você? Mostre do que é capaz.")
    if isinstance(result, agents.Completed):
        print(result.text)
    else:
        print(f"Turn did not complete: {type(result).__name__}")


if __name__ == "__main__":
    asyncio.run(main())
