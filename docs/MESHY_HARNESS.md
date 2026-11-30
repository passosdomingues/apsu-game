# Meshy MCP no harness do Apsu

Este guia permite que outro LLM ou agente continue o fluxo sem depender do histórico desta conversa.

## Conexão e credenciais

- O cliente local usa o MCP oficial `@meshy-ai/meshy-mcp-server`.
- A configuração e a chave ficam no perfil local do cliente, fora do repositório. Nunca cole, leia, registre ou versione a chave; não crie `.env` para Meshy.
- Para configurar um computador novo, siga a seção **Credenciais** de `AGENTS.md` e execute `scripts/setup-credentials.sh` uma vez. O script solicita a chave sem eco. Não altere `.claude/`, `.githooks/`, `core.hooksPath` nem arquivos de workflow para conectar o serviço.
- Antes de gerar, confirme que o cliente expõe ferramentas `meshy_*` e use `meshy_check_balance` para consultar o saldo. Se o MCP não estiver disponível, pare e peça para reiniciar o Codex e abrir outra conversa; não tente contornar com chamadas HTTP ou chaves no repositório.

## Fluxo de geração

1. Leia `.harness-state/mapa.md` e inventarie primeiro os modelos em `src/main/resources/models/` e fontes em `tools/personagens/blends/`. Reaproveite antes de criar.
2. Antes de qualquer chamada paga, informe o asset, o uso no jogo, o modelo Meshy, a saída desejada, o custo total e o saldo. Aguarde aprovação explícita. Máximo de oito gerações pagas por sessão.
3. Prefira OBJ/MTL para o renderer atual. Confira topologia, textura, orientação, escala e visual num preview local antes de integrar. Para uma fonte Blender, atualize o `.blend` e exporte pelo pipeline existente, por exemplo `make refresh-model MODEL=tools/personagens/blends/<pasta>/<arquivo>.blend BLENDER_BIN=/opt/blender-4.5.5-lts/blender`.
4. Se uma chamada falhar por timeout/rede/5xx, procure a task existente antes de tentar de novo; a task pode ter sido criada e cobrada. Baixe para um caminho temporário até a inspeção terminar.
5. Registre cada consumo confirmado em `.harness-state/meshy-ledger.log`, sem dados de autenticação. Esse estado local é ignorado pelo Git.
6. Valide com `mvn -B -q clean package`. Para capturas do teste de inspeção visual, use `mvn -B -q -Dapsu.shotDir=docs/validacao/<lote> test` e examine as imagens. O teste compõe Canvas, interface e `Runtime3DLayer`; use `-Dapsu.captureSequence=true` para sequências por fase e `-Dapsu.captureEnemySequence=true` para sequências curtas dos inimigos. Aguarde os modelos assíncronos antes de avaliar orientação ou animação.

## O que é determinístico hoje

Os geradores em `tools/assets/`, scripts de personagem em `tools/personagens/scripts/` e alvos do `Makefile` executam Python/Blender localmente. A busca atual não encontrou chamadas a LLM/API nesses geradores. As chamadas Meshy são feitas pelo MCP e ficam fora dos alvos do Makefile; após aprovação, o resultado é incorporado como fonte Blender e/ou recurso OBJ/MTL para que o build do jogo não precise chamar Meshy.

Para tornar uma mudança reproduzível, versionar a fonte Blender e os recursos necessários, além de usar o exportador existente. Nunca adicionar credenciais ou tornar build/teste dependente de uma chamada paga.
