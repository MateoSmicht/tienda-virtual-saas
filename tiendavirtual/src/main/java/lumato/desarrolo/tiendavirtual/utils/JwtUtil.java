package lumato.desarrolo.tiendavirtual.utils;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import lumato.desarrolo.tiendavirtual.model.Usuario;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;

public class JwtUtil {

    /** Largo mínimo aceptado para JWT_SECRET (HMAC-SHA256 => al menos 32 bytes). */
    public static final int LARGO_MINIMO_SECRETO = 32;

    private static final String SECRETO_ENTORNO = System.getenv("JWT_SECRET");

    private static final boolean SECRETO_CONFIGURADO =
            SECRETO_ENTORNO != null && SECRETO_ENTORNO.trim().length() >= LARGO_MINIMO_SECRETO;

    // Nunca hay una clave fija en el código. Sin JWT_SECRET se usa una clave aleatoria
    // que solo vive mientras corre el proceso (tests / desarrollo). En producción,
    // SecretosStartupValidator impide arrancar si JWT_SECRET no está configurado.
    private static final Algorithm algorithm = Algorithm.HMAC256(
            SECRETO_CONFIGURADO ? SECRETO_ENTORNO.trim() : generarSecretoEfimero());

    public static boolean secretoConfigurado() {
        return SECRETO_CONFIGURADO;
    }

    private static String generarSecretoEfimero() {
        byte[] bytes = new byte[64];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    public static String generateToken(Usuario user) {
        String token = JWT.create()
                .withIssuer("Lumato")
                .withClaim("userId", user.getId())
                .withClaim("rol", user.getRol().toString())
                .withIssuedAt(new Date())
                .withExpiresAt(getExpiresDate())
                .sign(algorithm);
        return token;
    }

    private static Date getExpiresDate() {
        return new Date(System.currentTimeMillis()
                + (1000L * 60 * 60 * 24 * 14)); // 14 days
    }

    public static String getUserIdByToken(String token) {
        JWTVerifier verifier = JWT.require(algorithm)
                .withIssuer("Lumato")
                .build();
        DecodedJWT decoded = verifier.verify(token);
        String userId = decoded.getClaim("userId").toString();
        return userId;
    }
}
