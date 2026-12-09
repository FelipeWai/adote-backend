# AdotE — Contexto do produto

## 1. Visão geral

A AdotE é uma plataforma de adoção animal que conecta organizações de proteção animal a pessoas interessadas em adotar. Centraliza informações sobre os animais, a disponibilidade e os pedidos de adoção. [Site oficial](https://www.adote-me.com/) · [Backend legado](https://github.com/AdotE-Org/backend)

## 2. Problema

A divulgação costuma ocorrer em redes sociais, especialmente no Instagram, ou em visitas às organizações. Publicações antigas perdem visibilidade, animais adotados e disponíveis aparecem misturados e interessados podem entrar em contato sobre animais indisponíveis. As organizações precisam atualizar a disponibilidade manualmente e gerenciar pedidos e informações dispersos.

## 3. Visão e público

A AdotE apoia a adoção responsável com descoberta centralizada e acompanhamento dos pedidos. As organizações podem divulgar animais e gerenciar sua disponibilidade. As pessoas interessadas podem pesquisar animais e iniciar pedidos. A gestão de organizações serve a esse fluxo, complementando as redes sociais.

## 4. Modelo existente e jornada de adoção

O catálogo público reúne animais de várias organizações e cada organização pode divulgar uma página própria. Os dois modelos devem ser preservados na reconstrução.

1. A pessoa encontra um animal usando a busca e os filtros.
2. Acessa o perfil e envia um pedido.
3. Comunica-se com a organização responsável.
4. A organização avalia o pedido e decide sobre a aprovação.
5. A adoção é concluída.

A plataforma facilita o processo. A organização continua responsável pela avaliação. Regras detalhadas e transições de estado devem ser verificadas na implementação legada antes do desenvolvimento.

## 5. Domínios de referência

O legado inclui cadastro e autenticação de organizações, ativação de conta, recuperação de senha, perfis institucionais, cadastro e gestão de animais e imagens, busca e filtros, formulários e gestão de pedidos de adoção, conclusão de adoções, eventos de linha do tempo, notificações, e-mails e doações. Esse inventário orienta a investigação de requisitos de cada domínio.

## 6. Escopo da reconstrução

O backend será reconstruído em um repositório separado. A prioridade é preservar as funcionalidades e regras válidas, melhorar arquitetura, separação de responsabilidades, segurança, autorização, integridade, transações e manutenção, e introduzir testes relevantes. Preserve a compatibilidade com o frontend quando viável. Avalie e coordene mudanças em contratos de API, schema e comportamento.

Novas funcionalidades exigem aprovação explícita. Redesenho completo do frontend, reposicionamento do produto, expansão para gestão institucional ampla e complexidade arquitetural sem justificativa ficam fora do escopo atual.

## 7. Descoberta de requisitos

Antes de implementar, identifique a funcionalidade correspondente no legado. Inspecione controllers, DTOs, serviços, gateways, entidades e migrations. Confira os contratos usados pelo frontend, separe regras válidas de defeitos e esclareça conflitos com os responsáveis pelo produto. Implemente de acordo com as diretrizes da AdotE 2.0 e verifique o comportamento com testes.

Use o site oficial para observar a experiência pública, o frontend para identificar os contratos consumidos, o backend e as migrations legadas como evidência do comportamento e do modelo histórico, e os responsáveis pelo produto para confirmar a intenção. Registre e resolva divergências explicitamente. [Auditoria](../legado/auditoria.md) · [Arquitetura](../arquitetura/arquitetura.md) · [ADRs](../arquitetura/adr/)

## 8. Critérios de sucesso e evolução

A reconstrução terá sucesso quando preservar as funcionalidades existentes, os fluxos críticos forem confiáveis e testados, o frontend puder consumir contratos compatíveis ou coordenados e autorização, titularidade, integridade e consistência transacional estiverem protegidas. A base deve facilitar compreensão, manutenção e evolução sem repetir as limitações do legado.

Evoluções do produto podem ocorrer depois ou, mediante aprovação explícita, durante a reconstrução. Avalie novos requisitos separadamente da dívida técnica e priorize uma base confiável para o produto atual.
