# E-Bank Microservices — Architecture microservices et agentique

## Suite V2 — crédits, sécurité et analyse

Docker Desktop doit être démarré. Copiez `.env.example` vers `.env` si nécessaire et renseignez `OPENAI_API_KEY`, `TELEGRAM_BOT_TOKEN` et un secret aléatoire pour `TELEGRAM_SERVICE_SECRET` (32 octets ou plus). Le secret est partagé uniquement entre le bot et le service crédit. `DISCORD_BOT_TOKEN` reste facultatif.

```powershell
docker compose up -d --build
docker compose ps
```

Ouvrez http://localhost:4200 et connectez-vous avec Keycloak. Le serveur Keycloak est accessible sur http://localhost:8180. Les comptes suivants sont réservés à la démonstration locale.

| Utilisateur | Mot de passe | Rôle |
|---|---|---|
| client1 | ClientDemo123! | client |
| client2 | ClientDemo123! | client |
| abdallah | ClientDemo123! | client bancaire Abdallah (1) |
| sara | ClientDemo123! | client bancaire Sara (2) |
| youssef | ClientDemo123! | client bancaire Youssef (3) |
| conseiller | ConseilDemo123! | conseiller |

Pour un volume Keycloak déjà créé, lancez `.\sync-keycloak-clients.ps1` depuis PowerShell pour ajouter les trois clients sans supprimer les utilisateurs existants.

### Demandes de débit et interface

Dans Angular, ouvrez **Demandes de débit** avec un compte client bancaire. Sélectionnez un de vos comptes, saisissez le montant et envoyez la demande. L’historique affiche son statut.

Le conseiller retrouve les demandes dans le même menu. Il saisit un motif pour accepter ou refuser. Une acceptation débite le compte si le solde est suffisant.

L’interface comprend une navigation latérale responsive, des indicateurs de crédit, des cartes de demandes et des formulaires adaptés aux écrans mobiles. Les comptes et demandes de débit sont conservés dans le volume Docker `bank-data`.

### Accès conseiller aux bots

Dans le tableau de bord conseiller, cliquez sur **Associer Telegram conseiller** ou **Associer Discord conseiller**. Envoyez `/conseiller CODE` au bot en privé avant expiration du code (5 minutes). L’accès associé dure une heure.

Les commandes privées `/clients`, `/comptes` et `/epargne` permettent de consulter les listes correspondantes. Sur Telegram, `/deconnexion` retire l’accès conseiller.

### Démonstration

1. Connectez-vous comme client1. Déposez une demande dans Angular et confirmez. Notez sa référence.
2. Cliquez sur « Associer Telegram » et envoyez `/lier CODE` au bot en conversation privée avant expiration du code.
3. Envoyez `/credit`, puis le montant et la durée en mois. Vérifiez le récapitulatif. Sans `/confirmer`, aucune demande n’est créée. Confirmez pour obtenir la seconde référence. `/annuler` abandonne le brouillon.
4. Utilisez `/statut` pour consulter les demandes du client lié.
5. Connectez-vous comme conseiller. Retrouvez les deux demandes, saisissez un motif et traitez celle de Telegram. Le tableau de bord se rafraîchit toutes les cinq secondes et filtre sur la date de dépôt.
6. Connectez-vous comme client2. Un appel à `GET /credit-service/api/credits/{reference}` via la Gateway avec son jeton doit retourner 403 pour une demande de client1. Les routes de décision et de tableau de bord sont réservées au conseiller.
7. Pour alimenter les statistiques Kafka, le conseiller peut envoyer un `POST /ebank-service/api/operations` à la Gateway avec son jeton et un JSON contenant `accountId`, `type` (`DEBIT` ou `CREDIT`) et `amount`. Les agrégats apparaissent par compte et jour UTC.

Le schéma des parcours est dans [docs/architecture-credit.md](docs/architecture-credit.md). Les données du crédit, les comptes bancaires et les événements Kafka utilisent des volumes Docker. Le service client utilise une base en mémoire. La configuration Keycloak de démonstration et Kafka en mode local doivent être durcies pour un déploiement réel.

Projet pratique du cours **Architecture Microservices et Agentique** (Pr. Mohamed Youssfi).

Une banque en ligne découpée en microservices **Spring Cloud**, pilotée par un **agent IA** (Spring AI + MCP) accessible depuis une application **Angular 21**, Telegram et Discord, et déployable avec **Docker Compose**.

## Architecture

```mermaid
flowchart LR
    UI["Angular 21<br/>:4200"] --> GW["Gateway<br/>:8888"]
    TG["Telegram"] --> BOT
    DC["Discord"] --> BOT

    GW --> CS["Customer-Service<br/>:8081"]
    GW --> ES["EBank-Service<br/>:8082"]
    GW --> BOT["EbankBot<br/>:8083"]

    ES -- "OpenFeign + Resilience4j" --> CS
    BOT -- "MCP" --> CS
    BOT -- "MCP" --> ES
    BOT --> OAI["OpenAI"]

    DS["Discovery (Eureka)<br/>:8761"]
    CFG["Config Service<br/>:9999"]
    GW -.-> DS
    CS -.-> DS
    ES -.-> DS
    BOT -.-> DS
    CS -.-> CFG
    ES -.-> CFG
    GW -.-> CFG
```

## Services

| Service | Port | Rôle |
|---|---|---|
| `discovery-service` | 8761 | Annuaire des services (Eureka) |
| `config-service` | 9999 | Configuration centralisée (profil `native`) |
| `customer-service` | 8081 | Gestion des clients (API REST, Swagger-UI, outils MCP) |
| `ebank-service` | 8082 | Gestion des comptes (API REST, OpenFeign, Circuit Breaker, outils MCP) |
| `gateway-service` | 8888 | Point d'entrée unique, routage dynamique via Eureka, CORS |
| `ebank-bot` | 8083 | Agent IA (Spring AI, OpenAI, mémoire de conversation, client MCP, Telegram, Discord) |
| `ebank-frontend` | 4200 | Application Angular 21 |
| `credit-service` | 8084 | Demandes de crédit et liaison des bots |
| `analytics-service` | 8085 | Agrégats des opérations Kafka |
| Keycloak | 8180 | Authentification et rôles |
| Kafka | 9092 | Événements des opérations |

## Technologies

- **Backend** : Java 17, Spring Boot 4.1, Spring Cloud (Eureka, Config, Gateway, OpenFeign), Resilience4j, Spring Data JPA, H2, springdoc (Swagger-UI)
- **IA** : Spring AI, OpenAI, Model Context Protocol (MCP, transport Streamable HTTP)
- **Frontend** : Angular 21 (signals, Signal Forms, intercepteur HTTP, streaming, rendu Markdown)
- **Clients de chat** : Telegram (API Bot), Discord (JDA)
- **Déploiement** : Docker, Docker Compose

## Fonctionnalités

- Communication synchrone entre services avec **OpenFeign** et tolérance aux pannes avec un **Circuit Breaker** (réponse de repli si le Customer-Service est indisponible)
- Routage dynamique des requêtes avec la **Gateway** et **Eureka**
- Configuration centralisée avec le **Config Service**
- Outils MCP exposés par les microservices (`get_all_customers`, `get_customer_by_id`, `create_customer`, `get_all_accounts`, `get_account_by_id`, `get_accounts_by_customer`, `create_account`)
- Agent IA limité aux opérations bancaires par un prompt système, avec mémoire de conversation
- Interface Angular : liste des comptes, formulaire de création (Signal Forms), spinner de chargement, chat avec réponses en streaming
- Le même agent répond sur le web, Telegram et Discord

## Lancement avec Docker (recommandé)

Prérequis : Docker Desktop et une clé API OpenRouter (l'API IA est compatible avec le format OpenAI).

1. Cloner le dépôt :

   ```bash
   git clone https://github.com/Abdallah2501/ebank-microservices.git
   cd ebank-microservices
   ```

2. Créer le fichier `.env` à la racine, à partir de `.env.example` :

   ```
   OPENAI_API_KEY=votre_cle_openrouter
   OPENAI_BASE_URL=https://openrouter.ai/api/v1
   OPENAI_MODEL=openai/gpt-4o-mini
   TELEGRAM_BOT_TOKEN=
   DISCORD_BOT_TOKEN=
   TELEGRAM_SERVICE_SECRET=remplacer_par_un_secret_aleatoire
   ```

   Le token Telegram est nécessaire pour le dépôt de crédit par Telegram. Le token Discord reste facultatif. L'URL et le modèle OpenRouter ci-dessus sont les valeurs par défaut.

3. Construire et démarrer :

   ```bash
   docker compose up --build
   ```

Le premier démarrage prend quelques minutes. Compose attend que les services principaux soient prêts.

4. Ouvrir :
    - Application : http://localhost:4200
    - Eureka : http://localhost:8761
    - API via la Gateway : http://localhost:8888/customer-service/api/customers

5. Arrêter :

   ```bash
   docker compose down
   ```

## Lancement en local (sans Docker)

Prérequis : JDK 17 ou supérieur, Maven 3.9+, Node.js 22 et npm. Docker Desktop doit être démarré pour le lancement Docker.

Démarrer les services techniques et métiers dans l'ordre ci-dessous. Depuis le dossier racine, le script PowerShell ouvre une fenêtre par service et attend que le port de chaque service soit disponible. Customer-Service et EBank-Service démarrent en parallèle :

1. Copie `.env.example` vers `.env` et renseigne `OPENAI_API_KEY`. Si la variable n'est pas dans `.env` ni dans l'environnement Windows, le script la demande sans l'afficher.
2. Depuis PowerShell, à la racine du dépôt :

   ```bash
   .\start-all.ps1
   ```

Le script démarre Discovery (8761), Config (9999), Customer-Service (8081) et EBank-Service (8082) en parallèle, Gateway (8888), EbankBot (8083), puis Angular (4200). Les variables configurées uniquement dans une Run Configuration IntelliJ ne sont accessibles que lorsque tu lances le bot depuis IntelliJ; le script PowerShell ne peut pas les lire. Le bot se connecte aux serveurs MCP au démarrage : relance-le si un service MCP redémarre.

Si tu préfères démarrer manuellement, lance `mvn spring-boot:run` dans chaque dossier backend, dans le même ordre, puis `npm install` et `npm run start -- --host 0.0.0.0` dans `ebank-frontend`.

## Comptes clients pour les demandes de crédit

Sur http://localhost:4200, connecte-toi avec l’un des comptes de démonstration suivants dans Keycloak.

| Client bancaire | Identifiant | Mot de passe |
|---|---|---|
| Abdallah (1) | `abdallah` | `ClientDemo123!` |
| Sara (2) | `sara` | `ClientDemo123!` |
| Youssef (3) | `youssef` | `ClientDemo123!` |

Chaque compte porte le rôle `client` et l’identifiant bancaire correspondant. Les demandes restent associées à l’identité Keycloak qui les a déposées. Le conseiller peut les consulter dans le tableau de bord.

Pour un nouveau volume Keycloak, les comptes sont importés au démarrage. Si le volume existe déjà, lance `.\sync-keycloak-clients.ps1` depuis la racine avec Docker Desktop démarré. Le script conserve le volume, arrête brièvement Keycloak et supprime son administrateur temporaire après la synchronisation. Les mots de passe de démonstration sont réservés au développement.

## URLs utiles

| Ressource | URL |
|---|---|
| Swagger-UI Customer-Service | http://localhost:8081/swagger-ui.html |
| Swagger-UI EBank-Service | http://localhost:8082/swagger-ui.html |
| Serveur MCP Customer-Service | http://localhost:8081/mcp |
| Serveur MCP EBank-Service | http://localhost:8082/mcp |
| Chat (REST) | http://localhost:8083/chat?question=Liste tous les clients |
| Chat (streaming via la Gateway) | http://localhost:8888/ebank-bot/chat/stream?question=Liste tous les clients |

## Exemples de questions pour le chatbot

- `Liste tous les clients`
- `Quels sont les comptes du client 1 ?`
- `Crée un client Karim avec l'email karim@gmail.com`
- `Crée un compte épargne de 5000 MAD pour le client 4`

## Tests

- Les endpoints REST se testent avec Postman ou Swagger-UI.
- Les outils MCP se testent avec le **MCP Inspector** :

  ```bash
  npx @modelcontextprotocol/inspector
  ```

  Transport *Streamable HTTP*, URL `http://localhost:8081/mcp` puis `http://localhost:8082/mcp`.

## Captures d'écran

<!-- Ajouter vos captures dans docs/screenshots/ puis décommenter -->
<!--
![Dashboard Eureka](docs/screenshots/eureka.png)
![Liste des comptes](docs/screenshots/accounts.png)
![Chatbot Angular](docs/screenshots/chat.png)
![Telegram](docs/screenshots/telegram.png)
![Discord](docs/screenshots/discord.png)
-->

## Notes

- Les bases **H2 sont en mémoire** : les données sont recréées à chaque démarrage des services.
- Les secrets (clé OpenAI, tokens Telegram et Discord) ne sont jamais versionnés : ils sont lus depuis des variables d'environnement ou depuis le fichier `.env`, exclu du dépôt.
- Dans Docker, les services se joignent par leur nom (`discovery-service`, `config-service`, ...) grâce à des variables d'environnement définies dans `docker-compose.yml`.

## Pistes d'amélioration

- Sécurité avec Keycloak
- Bases de données persistantes (PostgreSQL)
- Tests automatisés
- Pipeline CI/CD

## Auteur

**Abdallah Bencherki**

- GitHub : [Abdallah2501](https://github.com/Abdallah2501)
- LinkedIn : [abdallah-bencherki](https://www.linkedin.com/in/abdallah-bencherki-231379345/)
