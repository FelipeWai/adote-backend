# Demanda 0001 — Fundação do backend

**Status** Concluída para o escopo de configuração inicial. A fase mais ampla de fundação segue no roteiro.

**Branch** O registro disponível não identifica uma branch específica para a configuração inicial.

## Contexto, objetivo e escopo

A reconstrução começou em um repositório separado para estabelecer o projeto Spring Boot, o ambiente de desenvolvimento e as referências de engenharia. As decisões duradouras sobre reconstrução, monólito modular e paridade funcional estão nos [ADRs](../../arquitetura/adr/).

## Entrega e critérios de aceite

O acompanhamento original registrou as seguintes entregas.

- [x] Criar um repositório separado para o novo backend.
- [x] Gerar o projeto Spring Boot inicial.
- [x] Instalar e configurar Codex CLI.
- [x] Instalar e configurar Graphify.
- [x] Gerar e validar o grafo de conhecimento inicial.
- [x] Estabelecer as diretrizes de engenharia em `AGENTS.md`.
- [x] Documentar a auditoria do backend legado.
- [x] Documentar o contexto do produto.
- [x] Definir a arquitetura inicial.
- [x] Estabelecer o roteiro de desenvolvimento.
- [x] Registrar as decisões arquiteturais iniciais.
- [x] Atualizar o grafo do projeto.
- [x] Validar a compreensão do agente sobre o projeto.
- [x] Revisar a configuração do repositório e os artefatos gerados.

O critério de conclusão era ter o ambiente operacional, a documentação disponível e o agente familiarizado com os objetivos, a arquitetura e o método de trabalho.

As consultas e atualizações manuais do Graphify foram verificadas no Windows pelo ambiente Python do pipx. A automação completa no Windows ainda não tinha sido verificada. As atualizações manuais permitiam avançar enquanto essa validação permanecia pendente.

Consulte o [setup local](../../desenvolvimento/setup-local.md) e o [roteiro](../../produto/roadmap.md#fase-01--fundação-do-backend) para o estado atual.
