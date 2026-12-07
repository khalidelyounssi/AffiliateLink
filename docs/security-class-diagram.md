# Diagramme de classes

```mermaid
classDiagram
    class Profile {
        <<abstract>>
        Long id
        String email
        ProfileStatus status
        String passwordHash
    }
    class Administrator
    class Advertiser
    class Publisher
    class ProfileRepository
    class PasswordEncoder
    class AuthController
    class AuthService
    class AccessTokens
    class TokenPair
    class RefreshTokenRepository
    class ProfileRefreshToken {
        <<table>>
        String digest
        Long profileId
        Instant expiresAt
    }
    class SecurityConfiguration
    class JwtEncoder
    class JwtDecoder
    class JwtAuthenticationToken
    class ProfileService
    class ProfileApi {
        <<interface>>
        requireActiveAdvertiser(id)
    }
    class ProfileApiImpl
    class Offre {
        Long id
        Long advertiserId
    }
    class Campaign {
        Long id
        CampaignStatus status
    }
    class OffreService
    class CampaignService

    Profile <|-- Administrator
    Profile <|-- Advertiser
    Profile <|-- Publisher
    ProfileRepository ..> Profile
    AuthController --> AuthService
    AuthService --> ProfileRepository
    AuthService --> PasswordEncoder
    AuthService --> AccessTokens
    AuthService --> RefreshTokenRepository
    AuthService ..> TokenPair
    AccessTokens --> JwtEncoder
    SecurityConfiguration ..> JwtDecoder
    SecurityConfiguration --> ProfileRepository
    SecurityConfiguration ..> JwtAuthenticationToken
    RefreshTokenRepository ..> ProfileRefreshToken
    Profile "1" <-- "0..*" ProfileRefreshToken : profile_id
    ProfileService --> ProfileRepository
    ProfileService --> RefreshTokenRepository : révocation à la suspension
    ProfileApi <|.. ProfileApiImpl
    ProfileApiImpl --> ProfileRepository
    Advertiser "1" <-- "0..*" Offre : advertiserId
    Offre "1" <-- "0..*" Campaign : offre
    OffreService --> ProfileApi
    CampaignService --> ProfileApi
    OffreService ..> Offre
    CampaignService ..> Campaign
```

`ProfileRefreshToken` représente la table de renouvellement utilisée par `JdbcTemplate`. Le lien entre `Offre` et `Advertiser` utilise un identifiant et traverse la frontière du module avec `ProfileApi`.
