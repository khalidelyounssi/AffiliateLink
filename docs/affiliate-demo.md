# Module Affiliate

Le module affiliate gère les participations, les clics, les conversions, les commissions et les performances. Il utilise les interfaces publiques ProfileApi et OfferApi. Les migrations V6 à V9 créent les quatre tables métier.

## Configuration

Démarrer PostgreSQL et l'application comme indiqué dans le README principal. Les valeurs suivantes sont facultatives.

| Variable d'environnement | Valeur par défaut | Utilité |
| --- | --- | --- |
| APP_AFFILIATE_BASE_URL | http://localhost:8081 | Préfixe des liens d'affiliation |
| APP_AFFILIATE_IP_HASH_KEY | clé JWT | Clé HMAC SHA-256 en Base64 pour pseudonymiser les adresses IP. Une clé dédiée et stable est préférable. |
| AFFILIATE_POSTBACK_RATE_LIMIT | 60 | Nombre de postbacks par advertiser sur une fenêtre de 60 secondes |

Pour la démonstration du rate limiting, démarrer avec `export AFFILIATE_POSTBACK_RATE_LIMIT=5`. La limite est en mémoire pour cette application monolithique et repart au redémarrage.

## Démonstration

Créer deux advertisers et un publisher via les routes de registration existantes. Les activer avec le compte admin puis se connecter. Dans Postman, garder un access token par utilisateur. Pour une campagne CPA, créer une offre et une campagne `CPA_FIXED`, budget 1000, payoutValue 50, puis passer la campagne à ACTIVE. Les dates de la campagne doivent couvrir le jour de la démonstration.

| Méthode et URL | Authentification | Résultat |
| --- | --- | --- |
| POST /api/v1/campaigns/{id}/participations | Publisher | 201 et lien unique. Un second appel retourne 409. |
| GET /r/{code} | Public | 302 et Location vers la marque, avec aff_click_id. |
| POST /api/v1/postbacks | Advertiser | 201, ou 200 pour le même postback. |
| GET /api/v1/campaigns/{id}/commissions?page=0&size=20 | Advertiser propriétaire | Commission avec ID, statut et montant. |
| PATCH /api/v1/commissions/{id} | Advertiser propriétaire | 200 et commission mise à jour. |
| GET /api/v1/publishers/me/dashboard?page=0&size=20 | Publisher | Performances de ses participations. |
| GET /api/v1/advertisers/me/dashboard?page=0&size=20 | Advertiser | Performances de ses campagnes et budgets. |

Les routes d'écriture et de lecture utilisent l'identité du JWT. Un token absent ou invalidé pour un compte inactif donne 401, un rôle ou propriétaire incorrect donne 403. Le service Participation vérifie en plus le statut ACTIVE et retourne 409 si le publisher ou la campagne est inactif lorsque la requête arrive au service.

Désactiver le suivi automatique des redirections dans Postman pour lire l'en-tête Location. Copier son aff_click_id dans le postback.

```json
{
  "clickId": "550e8400-e29b-41d4-a716-446655440000",
  "orderId": "CMD-1001",
  "type": "SALE"
}
```

Remplacer le UUID par celui réellement obtenu. En CPL, utiliser REGISTRATION ou LEAD. En CPA_PERCENT, ajouter `"saleAmount": 500.00` au JSON, pour calculer la commission en pourcentage. Les montants sont arrondis au centime. Chaque conversion recevra une commission EN_ATTENTE. Le budget engagé inclut les commissions EN_ATTENTE et VALIDEE.

Une déclaration identique retourne la conversion existante. Une même référence de commande avec des données différentes donne 409. Les clics inconnus donnent 404 et une attribution de plus de 30 jours donne 409.

Retrouver l'identifiant de la commission via GET /api/v1/campaigns/{id}/commissions. Puis envoyer une des décisions suivantes.

```json
{"decision": "VALIDER"}
```

```json
{"decision": "REFUSER", "motif": "Commande annulée"}
```

La commission refusée libère son montant et reste accessible dans l'historique. Une décision finale est irréversible. La pagination des dashboards est de 0 à n, avec une taille de 1 à 100.

## Vérifications complémentaires

- CPC, budget 1000 et payoutValue 400. Cliquer deux fois depuis la même IP en moins de dix minutes, puis depuis une autre IP. Les trois clics sont enregistrés, les deux facturables représentent 800 MAD. La campagne passe en PAUSED et son lien retourne 404.
- Deux postbacks simultanés pour un budget restant d'une seule commission. Une transaction réussit et l'autre retourne 409.
- Répéter cinq postbacks dans la minute avec une limite de 5. La sixième demande reçoit 429 et Retry-After. Un autre advertiser conserve sa propre limite.
- Mettre la campagne en pause, la terminer (ENDED dans le modèle existant) ou suspendre son advertiser. Les participations sont désactivées via les événements et les commissions précédentes restent visibles.

## Architecture

```mermaid
erDiagram
    PARTICIPATION ||--o{ CLICK : records
    CLICK ||--o{ CONVERSION : attributes
    CLICK ||--o| COMMISSION : CPC
    CONVERSION ||--o| COMMISSION : CPL_CPA
```

```mermaid
sequenceDiagram
    participant A as Affiliate
    participant O as Offer
    participant P as Profile
    A->>P: Vérifier le profil
    A->>O: Verrouiller la campagne
    A->>A: Enregistrer clic ou conversion et commission
    A-->>O: BudgetEpuise
    O->>O: PAUSED
    O-->>A: CampagneArretee
    A->>A: Désactiver les participations
```

La réservation de budget est sérialisée par le verrou de l'offre déjà utilisé pour les changements de statut. Les décisions de commission utilisent ce même verrou. Les événements sont traités après commit par Spring Modulith. Le statut ENDED du module offer représente la fin de la campagne.

## Tests

```sh
export AFFILIATELINK_JWT_KEY="$(openssl rand -base64 32)"
./mvnw clean verify
```

Le test AffiliateFlowIT couvre le parcours HTTP avec PostgreSQL, les droits, les clics, l'idempotence, les commissions et la concurrence, les tableaux de bord, le rate limiting et les événements. Les tests unitaires se trouvent dans `src/test/java/com/affiliateLink/affiliate`.
