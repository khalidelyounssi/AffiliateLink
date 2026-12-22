# AffiliateLink

API Spring Boot et PostgreSQL. Le module `profile` gère les comptes, les identifiants et les sessions. Le module `offer` gère les offres et les campagnes. [Diagramme de classes](docs/security-class-diagram.md) · [Démonstration Postman](docs/security-demo.md) · [PR locales et suivi](docs/security-pull-requests.md)

## Démarrage

Utiliser Java 17, Maven ou le wrapper fourni, et Docker avec Compose. Dans le terminal de lancement :

```sh
export AFFILIATELINK_JWT_KEY="$(openssl rand -base64 32)"
export AFFILIATELINK_DB_PASSWORD="$(openssl rand -hex 24)"
./mvnw spring-boot:run
```

- `AFFILIATELINK_JWT_KEY` est une clé HS256 aléatoire encodée en Base64 d’au moins 32 octets. Conserver la même valeur dans le gestionnaire de secrets entre les redémarrages. La changer invalide les JWT déjà émis.
- `AFFILIATELINK_DB_PASSWORD` configure PostgreSQL à la création du volume. Pour un volume existant, cette variable doit correspondre au mot de passe réel du rôle PostgreSQL `affiliate`.
- Compose démarre PostgreSQL sur le port local 5432. Flyway applique les migrations V1 à V5. L’API écoute sur `http://localhost:8081`.
- L’inscription crée des profils `PENDING`. Le premier admin se crée depuis un terminal de confiance pendant que l’application tourne. Le script demande le mot de passe sans écho et écrit son hash dans la base locale.

```sh
./mvnw dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
java -cp "$(cat target/classpath.txt)" scripts/ProvisionAdmin.java
```

Les profils créés avant V4 conservent leurs données et leurs statuts. Sans hash de mot de passe, ils ne peuvent pas se connecter. L’attribution d’identifiants à ces comptes se fait par une opération contrôlée séparée.

## API et permissions

| Requête | Accès |
| --- | --- |
| `POST /api/advertisers`, `POST /api/publishers` | Public. Inscription advertiser ou publisher, réponse 201 et profil `PENDING` |
| `POST /api/auth/login` | Public. JSON `{"email":"brand@example.test","password":"<mot de passe>"}` |
| `POST /api/auth/refresh` | JSON `{"refreshToken":"<refresh courant>"}`. Réponse 200 avec la nouvelle paire |
| `POST /api/auth/logout` | Même JSON. Réponse 204, y compris si ce refresh a déjà été révoqué |
| `GET /api/advertisers`, `GET /api/publishers` | Admin |
| `GET /api/advertisers/{id}`, `GET /api/publishers/{id}` | Admin ou titulaire du profil, selon son rôle |
| `PATCH /api/admin/profiles/{id}/status` | Admin. JSON `{"status":"ACTIVE"}` ou `{"status":"SUSPENDED"}` |
| `GET /api/offres`, `GET /api/offres/{id}`, `GET /api/campaigns` | Advertiser, publisher, admin |
| `POST /api/offres` | Advertiser. Le sujet du JWT détermine le propriétaire |
| `PUT /api/offres/{id}`, `POST /api/offres/{id}/campaigns`, `PATCH /api/campaigns/{id}/status` | Advertiser propriétaire |
| Autres routes | Refus par défaut |

Login et refresh répondent avec `accessToken`, `refreshToken` et `expiresIn` (secondes), avec `Cache-Control: no-store`. Pour les routes protégées, envoyer `Authorization: Bearer <accessToken>`. Voir les URL, JSON complets et résultats attendus dans le [scénario de démonstration](docs/security-demo.md).

## Choix de sécurité

- **Identité.** Le sujet `sub` du JWT contient l’identifiant du `Profile`. Spring vérifie sa signature HS256, son émetteur et son expiration. La conversion en `JwtAuthenticationToken` recharge le profil et déduit le rôle du type concret. Un compte non actif est refusé dès la requête suivante. [JWT Resource Server](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html)
- **Mots de passe.** Spring Security applique PBKDF2 avec sel aléatoire. Le champ est requis à l’inscription et seul le hash est enregistré. Les réponses passent par les DTO existants. L’identifiant inconnu, le mot de passe incorrect et le compte non actif donnent un message de refus identique. [Spring Security Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html)
- **Durées et révocation.** Le JWT expire après 5 minutes. Le refresh opaque contient 32 octets aléatoires et expire après 7 jours. PostgreSQL conserve son hash SHA-256. Le refresh retire l’ancien jeton actif et enregistre le nouveau dans la même transaction. La suspension révoque les refresh du compte. Logout révoque le refresh présenté. Le JWT déjà émis reste utilisable jusqu’à son expiration si le compte reste actif. [RFC 9700, protection des jetons de renouvellement](https://www.rfc-editor.org/rfc/rfc9700.html#name-refresh-token-protection)
- **Renouvellement côté client.** Pendant l’utilisation, le client vérifie l’échéance calculée avec `expiresIn` avant chaque requête protégée. Il peut lancer un refresh unique 30 secondes avant l’échéance, remplacer les deux tokens et reprendre les requêtes en attente avec le nouveau JWT. Sur 401, il peut tenter un seul refresh et rejouer la requête une fois si le refresh réussit. Sur 401 du refresh, il efface les tokens et revient à la connexion. Au logout, il attend un éventuel refresh en cours, envoie le dernier refresh reçu puis efface la paire.
- **Transport.** L’API n’utilise ni session HTTP ni cookie pour l’authentification. Les jetons passent explicitement dans le header Bearer ou le corps JSON. Cela permet de désactiver CSRF pour ces chaînes. Aucune origine tierce n’est autorisée par cette configuration. Utiliser HTTPS hors développement local et conserver les jetons dans le stockage privé du client. [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)
- **Rôles et propriété.** Les filtres contrôlent la route et le rôle. Les services contrôlent la propriété avant d’écrire. Le module `offer` utilise toujours `ProfileApi` pour vérifier l’état de l’advertiser dans la transaction métier. La suspension continue à déclencher l’événement intermodule existant. [Autorisation des requêtes](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html) · [Vérification Spring Modulith](https://docs.spring.io/spring-modulith/reference/verification.html)
- **Journalisation.** Les erreurs d’authentification restent génériques et les logs métier évitent les données de profil et les jetons. Les journaux locaux sont ignorés par Git. Les réponses 401 et 403 réutilisent le `ProblemDetail` de l’API avec le tableau `errors`.

## Chaîne de filtres

Le diagramme montre les filtres qui sélectionnent, authentifient et autorisent les requêtes. Les filtres d’infrastructure, dont la gestion asynchrone et l’écriture des en-têtes HTTP, sont omis pour la lisibilité. [Architecture Spring Security Servlet](https://docs.spring.io/spring-security/reference/servlet/architecture.html)

```mermaid
flowchart TD
    HTTP["Requête HTTP · Tomcat"] --> D["DelegatingFilterProxy"]
    D --> S["FilterChainProxy · HttpFirewall"]
    S --> M{"POST inscription ou auth ?"}
    M -->|Oui| P["Chaîne publique · SecurityContextHolderFilter"]
    P --> PA["AnonymousAuthenticationFilter → ExceptionTranslationFilter → AuthorizationFilter : permitAll"]
    PA --> MVC["DispatcherServlet → contrôleur"]
    M -->|Non| C["Chaîne protégée · SecurityContextHolderFilter"]
    C --> B["BearerTokenAuthenticationFilter"]
    B -->|JWT fourni| J["JwtAuthenticationProvider → NimbusJwtDecoder → lecture de Profile"]
    J -->|JWT invalide ou profil non actif| U["AuthenticationEntryPoint → ProblemDetail 401"]
    J -->|JWT valide| A["JwtAuthenticationToken dans SecurityContextHolder"]
    B -->|JWT absent| F["AnonymousAuthenticationFilter"]
    A --> F
    F --> E["ExceptionTranslationFilter entoure la suite"]
    E --> R{"AuthorizationFilter · permissions de la route"}
    R -->|Refus anonyme| U
    R -->|Refus authentifié| X["AccessDeniedHandler → ProblemDetail 403"]
    R -->|Route autorisée| MVC
    MVC --> V{"Contrôle métier de propriété si écriture"}
    V -->|Propriétaire différent| G["GlobalExceptionHandler → ProblemDetail 403"]
    V -->|Autorisé ou sans contrôle de propriété| O["Réponse du contrôleur ou erreur métier"]
```

`401` signifie que l’API ne peut pas authentifier la requête. Sans JWT, le filtre d’autorisation déclenche le refus anonyme et `ExceptionTranslationFilter` appelle l’entry point. Avec un JWT invalide, le filtre Bearer appelle son gestionnaire d’échec avant l’autorisation. Avec un JWT valide, `403` indique un refus de rôle ou de propriété. Le contrôle de propriété s’exécute dans le service et son exception est rendue par le conseil MVC. En fin de requête, Spring nettoie le contexte de sécurité.

## Vérification

```sh
export AFFILIATELINK_JWT_KEY="$(openssl rand -base64 32)"
./mvnw clean verify
```

Les tests d’intégration utilisent PostgreSQL via Testcontainers. Maven exécute les tests unitaires, `ApplicationModules.verify()`, les tests HTTP et la vérification JaCoCo à 60 %. Pour rejouer uniquement le parcours HTTP de sécurité :

```sh
./mvnw -Dit.test=SecurityFlowIT test-compile failsafe:integration-test failsafe:verify
```

## Module Affiliate

[Guide du module Affiliate et démonstration des huit fonctionnalités](docs/affiliate-demo.md).
