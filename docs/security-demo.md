# Démonstration de l’API sécurisée

## Présentation · 5 minutes

1. En 1 min, montrer le risque initial. Une modification du corps de création pouvait associer l’offre à un autre advertiser. La route de changement de statut acceptait une requête anonyme.
2. En 2 min, présenter la matrice du README et le diagramme de classes. Montrer `Profile`, la clé du JWT et la table de refresh.
3. En 2 min, expliquer la différence entre 401 et 403 en suivant la chaîne de filtres. Montrer la transaction de renouvellement et le contrôle de propriété dans `Offer`.

## Démonstration Postman · 10 minutes

Importer `AffiliateLink.postman_collection.json` et sélectionner un environnement Postman privé avec `baseUrl = http://localhost:8081`. Saisir des mots de passe de démonstration dans cet environnement. Utiliser une adresse différente si un profil existe déjà. Créer l’admin avec la commande du README avant la démonstration.

| Temps | Action | Résultat |
| --- | --- | --- |
| 0–2 min | Envoyer le catalogue sans token. Inscrire un advertiser A, un advertiser B et un publisher. Tenter la connexion de A. | Catalogue 401, inscriptions 201 avec `PENDING`, login 401 |
| 2–4 min | Se connecter comme admin. Activer les trois profils avec leurs identifiants. | Login 200, transitions 204 |
| 4–6 min | Se connecter comme A. Créer une offre en passant l’ID de B dans son JSON. Ajouter une campagne à l’offre. | Offre et campagne 201. L’`advertiserId` renvoyé est celui de A |
| 6–8 min | Se connecter comme B, essayer de modifier l’offre et la campagne de A. Se connecter comme publisher, lire le catalogue puis essayer de créer une offre ou de suspendre un compte. | Écritures refusées 403. Lecture du catalogue 200 |
| 8–10 min | Copier le refresh courant, le renouveler, rejouer le refresh copié, se déconnecter avec le nouveau refresh et tenter de le réutiliser. | Rotation 200, ancien refresh 401, logout 204, nouveau refresh révoqué 401 |

### Inscription

`POST /api/advertisers`, **No Auth**, **Body → raw → JSON**.

```json
{
  "email": "brand-a@example.test",
  "password": "{{demoPassword}}",
  "companyName": "Brand A",
  "sector": "Tech",
  "website": "https://example.test"
}
```

Pour B, changer `email` et `companyName`. Conserver chaque `id` de la réponse pour l’activation.

`POST /api/publishers`, **No Auth**.

```json
{
  "email": "publisher@example.test",
  "password": "{{demoPassword}}",
  "firstName": "Demo",
  "lastName": "Publisher",
  "niche": "TECH",
  "country": "MA"
}
```

### Connexion et activation

`POST /api/auth/login`, **No Auth**. Pour l’admin, renseigner l’adresse et le mot de passe saisis pendant le provisionnement. Pour A, utiliser ce JSON après l’activation.

```json
{"email":"brand-a@example.test","password":"{{demoPassword}}"}
```

Les requêtes de connexion et de renouvellement de la collection enregistrent la réponse dans l’environnement actif. Pour une requête créée à la main, choisir **Bearer Token** et saisir `{{accessToken}}`. La dernière connexion réussie remplace le rôle courant. Pour les requêtes prêtes à l’emploi, renseigner aussi `loginEmail`, `loginPassword`, `profileId`, `otherAdvertiserId`, `startDate` et `endDate` au fil du scénario. La collection enregistre `offerId` et `campaignId` après création.

Pour tester le renouvellement automatique, définir `autoRefresh = true` dans l’environnement. Avant une requête protégée, le script de la collection renouvelle la paire si le JWT expire dans les 30 secondes. Pour déclencher ce chemin immédiatement, fixer `accessExpiresAt = 1`, envoyer le catalogue et vérifier que le refresh a changé.

`PATCH /api/admin/profiles/{{profileId}}/status`, Bearer de l’admin.

```json
{"status":"ACTIVE"}
```

### Autorisation et propriété

`POST /api/offres`, Bearer de A. Mettre l’identifiant de B dans la variable `otherAdvertiserId`. Vérifier que la réponse contient l’identifiant de A.

```json
{
  "advertiserId": {{otherAdvertiserId}},
  "title": "Clavier de démonstration",
  "description": "Offre de la marque A",
  "landingUrl": "https://example.test/clavier",
  "niche": "TECH",
  "tags": ["clavier"]
}
```

`POST /api/offres/{{offerId}}/campaigns`, Bearer de A. Choisir la date du jour et une date de fin ultérieure si la démonstration se déroule à une autre date.

```json
{
  "name": "Campagne de démonstration",
  "startDate": "2026-12-07",
  "endDate": "2026-12-17",
  "budget": 100,
  "payoutModel": "CPC",
  "payoutValue": 2
}
```

`PATCH /api/campaigns/{{campaignId}}/status`, Bearer de A puis de B, avec une campagne en cours de validité.

```json
{"status":"ACTIVE"}
```

Pour `PUT /api/offres/{{offerId}}`, reprendre les champs de création de l’offre sans `advertiserId` et modifier le titre. Avec B, la réponse doit être 403 avant toute modification. Avec le token de l’admin, envoyer `{"status":"SUSPENDED"}` à la route de changement de statut du profil de A pour vérifier le refus immédiat du JWT de A sur le catalogue.

### Renouvellement et déconnexion

`POST /api/auth/refresh` puis `POST /api/auth/logout`, **No Auth** et ce corps JSON. Garder une copie privée du refresh pour rejouer manuellement les cas 401.

```json
{"refreshToken":"{{refreshToken}}"}
```

Après un logout réussi, effacer les deux jetons côté client. Pour observer l’expiration du JWT, attendre 5 minutes puis appeler `GET /api/offres` avec l’ancien JWT. Une session encore renouvelable peut obtenir une paire neuve sans ressaisir le mot de passe.

Le test `SecurityFlowIT` rejoue le parcours des trois rôles et les refus HTTP avec PostgreSQL. Il vérifie également l’expiration d’un refresh en plaçant son échéance dans le passé dans la base de test.

## Repères pour l’entretien · 10 minutes

- فين كيتخزن الـ password؟ فـ `profile_profiles.password_hash` بصيغة PBKDF2. الـ DTO ديال الجواب ما فيهش هاد الحقل.
- كيفاش الطلب كيوصل للـ controller؟ `FilterChainProxy` كيختار الـ chain. فالمسار المحمي، `BearerTokenAuthenticationFilter` كيدوز JWT للـ decoder، ومن بعد الـ converter كيقرا حالة الـ profile وكيحدد الدور. `AuthorizationFilter` كيطبق الصلاحيات ديال الـ route.
- علاش 401 ولا 403؟ 401 إلى ما تثبتاتش الهوية. 403 إلى الهوية صحيحة ولكن الدور أو الملكية ما كيسمحوش بالعملية.
- علاش نحتاجو PostgreSQL فالـ refresh؟ باش يسجل غير الـ hash ويبدّل التوكن داخل transaction، وباش يقدر الـ logout أو suspension يلغي التوكن.

## Code review · 10 minutes

فتح `SecurityConfiguration` باش تورّي routes والصلاحيات. من بعد تبع `AuthService.refresh` و`RefreshTokenRepository.consume`. فالآخر، تبع `CampaignController` حتى لـ `CampaignService.requireOwner`، وورّي اختبار 403 فـ `SecurityFlowIT`.
