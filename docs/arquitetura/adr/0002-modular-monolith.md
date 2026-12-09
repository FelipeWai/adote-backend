# ADR-002 — Adotar um monólito modular organizado por funcionalidade

**Status** Aceito.  
**Data** 2026-12-02.

## Contexto

O legado aplicava Clean Architecture com pacotes de core e infraestrutura, casos de uso próprios, gateways e classes de configuração. A estrutura introduziu complexidade e dependências indevidas. Muitos casos de uso apenas delegavam, enquanto gateways concentravam regras. A reconstrução precisa de consistência, isolamento e testabilidade proporcionais aos requisitos.

## Alternativas consideradas

| Alternativa | Vantagens | Desvantagens |
|---|---|---|
| Clean Architecture | Limites explícitos e possibilidade de isolar frameworks e infraestrutura. | Mais abstrações e mapeamentos, com custo de manutenção quando o domínio não precisa deles. |
| Arquitetura em camadas por tipo técnico | Estrutura familiar no Spring Boot e baixa complexidade inicial. | Artefatos de um mesmo domínio ficam espalhados por pacotes técnicos, dificultando navegação e manutenção. |
| Monólito modular por funcionalidade | Coesão dos domínios, navegação direta, evolução incremental e uma unidade de implantação. | Depende de disciplina para preservar limites. Pacotes sozinhos não impõem modularidade. |
| Microserviços | Implantação e escala independentes, com limites operacionais mais fortes. | Introduz complexidade distribuída e custos de comunicação, consistência, testes e operação sem necessidade inicial demonstrada. |

## Decisão

Adotar um monólito modular de Spring Boot, organizado em pacotes por funcionalidade, com camadas pragmáticas em cada módulo. O fluxo típico é Controller → Service → Repository. Controllers cuidam de HTTP, serviços coordenam operações e regras, repositórios persistem e consultam, entidades representam dados e invariantes, e DTOs definem contratos.

Acrescente abstrações para resolver problemas concretos. Interfaces podem isolar integrações de provedores ou permitir implementações alternativas quando houver necessidade. Módulos Maven independentes, Spring Modulith e microserviços ficam fora da base inicial.

## Consequências

- Introduzir domínios incrementalmente e alinhar pacotes às funcionalidades.
- Evitar dependências circulares e concentrar regras nas camadas apropriadas.
- Revisar limites entre módulos à medida que o sistema crescer.
- Preferir recursos nativos do Spring e introduzir novos padrões quando houver justificativa.

## Referências

- [Auditoria do legado](../../legado/auditoria.md)
- [Arquitetura](../arquitetura.md)
