import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;

import java.sql.DriverManager;
import java.util.Arrays;
import java.util.Locale;

class ProvisionAdmin {
    public static void main(String[] args) throws Exception {
        var console = System.console();
        if (console == null) {
            throw new IllegalStateException("Exécuter cette commande dans un terminal interactif");
        }

        String email = console.readLine("Email administrateur : ").strip().toLowerCase(Locale.ROOT);
        char[] password = console.readPassword("Mot de passe administrateur (12 à 128 caractères) : ");
        String hash;
        try {
            if (email.isBlank() || email.length() > 254 || !email.contains("@")
                    || password.length < 12 || password.length > 128 || new String(password).isBlank()) {
                throw new IllegalArgumentException("Email ou mot de passe invalide");
            }
            hash = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8().encode(new String(password));
        } finally {
            Arrays.fill(password, '\0');
        }

        String dbPassword = System.getenv("AFFILIATELINK_DB_PASSWORD");
        if (dbPassword == null || dbPassword.isBlank()) {
            throw new IllegalStateException("Définir AFFILIATELINK_DB_PASSWORD");
        }
        try (var connection = DriverManager.getConnection(
                "jdbc:postgresql://localhost:5432/affiliatelink?logServerErrorDetail=false",
                "affiliate", dbPassword)) {
            connection.setAutoCommit(false);
            try (var profile = connection.prepareStatement("""
                    INSERT INTO profile_profiles (email, status, created_at, password_hash)
                    VALUES (?, 'ACTIVE', CURRENT_TIMESTAMP, ?) RETURNING id
                    """);
                 var administrator = connection.prepareStatement("""
                    INSERT INTO profile_administrators (id) VALUES (?)
                    """)) {
                profile.setString(1, email);
                profile.setString(2, hash);
                try (var result = profile.executeQuery()) {
                    result.next();
                    administrator.setLong(1, result.getLong(1));
                    administrator.executeUpdate();
                }
                connection.commit();
            }
        }
        console.printf("Profil administrateur créé.%n");
    }
}
