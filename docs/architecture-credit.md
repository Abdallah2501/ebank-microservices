# Architecture des crédits et de l’analyse

```mermaid
flowchart LR
  K[Keycloak] -->|OIDC et rôles| A[Angular]
  K -->|JWT validé| G[Gateway]
  A -->|Dépôt, suivi et décision| G
  G --> C[Credit Service et base H2]
  G --> S[Analytics Service]
  A -->|Code de liaison| C
  T[Telegram privé] <--> B[EbankBot]
  B -->|Liaison et jeton temporaire| C
  B -->|MCP après confirmation ou pour le suivi| C
  G --> E[Ebank Service]
  E -->|Événement opération| Q[Kafka]
  Q -->|Kafka Streams| S
  G --> U[Customer Service]
  G --> B
  D[Discovery] -.-> G
  F[Config] -.-> C
  F -.-> S
```

Le code de liaison expire après cinq minutes et ne peut être utilisé qu’une fois. Le bot obtient un jeton temporaire lié au client et aux paramètres confirmés. Le service crédit conserve l’identité Keycloak et la décision.
