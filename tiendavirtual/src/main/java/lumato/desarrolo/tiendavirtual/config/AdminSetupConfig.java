package lumato.desarrolo.tiendavirtual.config;

import lumato.desarrolo.tiendavirtual.model.Negocio;
import lumato.desarrolo.tiendavirtual.model.Usuario;
import lumato.desarrolo.tiendavirtual.model.enums.Rol;
import lumato.desarrolo.tiendavirtual.repository.NegocioRepository;
import lumato.desarrolo.tiendavirtual.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class AdminSetupConfig implements CommandLineRunner {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private NegocioRepository negocioRepository; // Necesitamos el repositorio del negocio

    @Autowired
    private PasswordEncoder passwordEncoder;

    // Credenciales del primer administrador: SOLO por variables de entorno, nunca en el código.
    // Si no están definidas, no se crea nada (lo normal en producción con la base ya inicializada).
    @Value("${ADMIN_SETUP_EMAIL:}")
    private String emailAdminSetup;

    @Value("${ADMIN_SETUP_PASSWORD:}")
    private String passwordAdminSetup;

    @Override
    public void run(String... args) throws Exception {

        if (emailAdminSetup == null || emailAdminSetup.isBlank()
                || passwordAdminSetup == null || passwordAdminSetup.length() < 12) {
            System.out.println("ℹ️ AdminSetup omitido (ADMIN_SETUP_EMAIL / ADMIN_SETUP_PASSWORD de 12+ caracteres no configurados).");
            return;
        }

        String emailAdmin = emailAdminSetup.trim();
        String emailNegocio = "contacto@lumato.com";

        Optional<Negocio> negocioExistente = negocioRepository.findByEmailContacto(emailNegocio);
        Negocio negocioBase;

        if (negocioExistente.isEmpty()) {
            negocioBase = new Negocio();
            negocioBase.setNombre("Lumato - Local Principal");
            negocioBase.setEmailContacto(emailNegocio);
            negocioBase.setSlug("tiendaprueba-lumato");
            // Podrías setear un token de MP falso acá para pruebas:
            // negocioBase.setMpAccessToken("TEST-TOKEN-MOCK");

            negocioBase = negocioRepository.save(negocioBase);
            System.out.println("🏢 Negocio Base creado exitosamente.");
        } else {
            negocioBase = negocioExistente.get();
        }

        // 2. LA GALLINA: Creamos al Súper Administrador y lo atamos al Negocio
        Optional<Usuario> adminExistente = usuarioRepository.findByEmail(emailAdmin);

        if (adminExistente.isEmpty()) {
            Usuario admin = new Usuario();
            admin.setNombre("Super");
            admin.setApellido("Admin");
            admin.setEmail(emailAdmin);
            admin.setPassword(passwordEncoder.encode(passwordAdminSetup));
            admin.setRol(Rol.ADMIN);

            admin.setNegocio(negocioBase);

            usuarioRepository.save(admin);
            System.out.println("✅ Cuenta de Super Administrador creada y vinculada al negocio exitosamente.");
        } else {
            System.out.println("⚡ La base de datos ya está inicializada. Omitiendo creación.");
        }
    }
}