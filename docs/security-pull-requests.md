# User stories et descriptions des PR locales

Le dépôt GitHub est [khalidelyounssi/AffiliateLink](https://github.com/khalidelyounssi/AffiliateLink). Les branches ci-dessous sont empilées dans l’ordre des dépendances. Prendre la branche précédente comme base de chaque PR pour isoler son diff.

## AF-88 · Inscription et connexion JWT

- Base `feature/AF-les-tests`
- Branche `feature/AF-88-us-1-inscription-connexion`
- Décrit l’inscription avec PBKDF2, les profils `PENDING`, l’émission d’un JWT de 5 minutes et la validation via Resource Server. Les contrôleurs de profil gardent leurs DTO de réponse.
- Vérifie le hachage, le doublon, les mauvais identifiants, les comptes non actifs, la durée et la signature du JWT.
- Documentation consultée. [Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html) · [JWT Resource Server](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html) · [Jira AF-88](https://elyounssiox-java.atlassian.net/browse/AF-88)

## AF-89 · Renouvellement et déconnexion

- Base `feature/AF-88-us-1-inscription-connexion`
- Branche `feature/AF-89-us-2-renouvellement-deconnexion`
- Décrit le stockage du hash du refresh, sa rotation transactionnelle, la révocation au logout et la révocation de toutes les sessions de renouvellement lors d’une suspension.
- Vérifie les refus pour les refresh déjà utilisés, expirés, révoqués ou associés à un compte inactif.
- Documentation consultée. [RFC 9700, protection des refresh tokens](https://www.rfc-editor.org/rfc/rfc9700.html#name-refresh-token-protection) · [Jira AF-89](https://elyounssiox-java.atlassian.net/browse/AF-89)

## AF-90 · Rôles et propriété

- Base `feature/AF-89-us-2-renouvellement-deconnexion`
- Branche `feature/AF-90-us-3-roles-et-propriete`
- Décrit la matrice des permissions, l’usage du sujet du JWT comme identité des écritures, le contrôle de propriété et la documentation de démonstration.
- Vérifie les refus 401 et 403, les trois rôles, les propriétaires d’offres et de campagnes et la conformité Modulith.
- Documentation consultée. [Chaîne Servlet](https://docs.spring.io/spring-security/reference/servlet/architecture.html) · [Autorisation par requête](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html) · [Vérification Modulith](https://docs.spring.io/spring-modulith/reference/verification.html) · [Jira AF-90](https://elyounssiox-java.atlassian.net/browse/AF-90)

## Défauts du brief et corrections

| Défaut | Attendu | Obtenu avant sécurité | Parcours de vérification | Correction |
| --- | --- | --- | --- | --- |
| Attribution d’offre | Le propriétaire est l’advertiser connecté | Le champ `advertiserId` du corps déterminait le propriétaire | Dans un environnement autorisé, soumettre une création et comparer le propriétaire renvoyé au sujet du JWT | Le contrôleur transmet le sujet du JWT au service. Le test utilise un autre identifiant et vérifie le propriétaire |
| Écriture sur campagne | L’advertiser ne modifie que ses campagnes | Le service ne comparait pas l’appelant au propriétaire | Créer une campagne avec A et demander un changement de statut avec B | Le service vérifie le propriétaire de l’offre associée. Le test attend 403 |
| Suspension ouverte | Le changement de statut exige un JWT admin | La route était accessible sans authentification | Envoyer la requête sans token, puis avec un token advertiser | Le filtre d’autorisation impose le rôle admin. Les requêtes de contrôle donnent 401 et 403 |
| Compilation du matcher | Maven compile la configuration | `HttpSecurity.securityMatcher` a rejeté plusieurs matchers en arguments | `mvn -DskipTests compile` après l’ajout des routes publiques | Utiliser un seul `OrRequestMatcher` regroupant les routes exactes |
| Docker interrompu pendant la vérification | `clean verify` termine les tests PostgreSQL et produit le rapport JaCoCo | Le disque local s’est rempli, puis Docker Desktop a cessé de répondre | Consulter l’erreur d’écriture Maven et le journal de démarrage de Docker Desktop | Redémarrer Docker après retour de l’espace disque. Relancer la suite avec un cache de contextes de test limité à une entrée |
