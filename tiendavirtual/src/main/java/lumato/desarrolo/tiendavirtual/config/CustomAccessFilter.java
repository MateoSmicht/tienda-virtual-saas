package lumato.desarrolo.tiendavirtual.config;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lumato.desarrolo.tiendavirtual.exception.NegocioPausadoException;
import lumato.desarrolo.tiendavirtual.model.Usuario;
import lumato.desarrolo.tiendavirtual.repository.UsuarioRepository;
import lumato.desarrolo.tiendavirtual.utils.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Collections;

@Component
public class CustomAccessFilter implements Filter {

    // Inyectamos el repo para poder buscar el ROL del usuario
    @Autowired
    private UsuarioRepository usuarioRepository;

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain filterChain)
            throws IOException, ServletException {

        HttpServletRequest request = (HttpServletRequest) servletRequest;
        HttpServletResponse response = (HttpServletResponse) servletResponse;

        // 1. Si es una solicitud CORS de Pre-flight (OPTIONS), la dejamos pasar directo
        if (request.getMethod().equalsIgnoreCase("OPTIONS")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Solo el usuario de ESTE pedido: nunca lo que haya quedado en el hilo
        Usuario usuarioDelPedido = null;

        // 2. Intentamos leer el Token JWT
        try {
            String header = request.getHeader("Authorization");

            if (header != null && header.startsWith("Bearer ")) {
                String token = header.substring(7);
                String userId = JwtUtil.getUserIdByToken(token);

                // Buscamos al usuario en la BD para saber su ROL real
                usuarioDelPedido = usuarioRepository.findById(Long.parseLong(userId)).orElse(null);
                if (usuarioDelPedido != null) {

                    // ACÁ ESTÁ LA MAGIA: Le avisamos a Spring qué ROL tiene esta persona
                    SimpleGrantedAuthority authority = new SimpleGrantedAuthority(usuarioDelPedido.getRol().name());

                    // Armamos la credencial oficial con sus permisos
                    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                            usuarioDelPedido,
                            null,
                            Collections.singletonList(authority)
                    );

                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            }
        } catch (Exception e) {
            SecurityContextHolder.clearContext();
            System.out.println("Aviso JWT: " + e.getMessage());
        }

        // Negocio pausado: corta también las sesiones que ya estaban abiertas
        if (negocioPausado(usuarioDelPedido) && !permitidoEnPausa(request)) {
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"error\":\"" + NegocioPausadoException.CLAVE + "\",\"mensaje\":\""
                    + NegocioPausadoException.MENSAJE + "\",\"codigo\":403}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static boolean negocioPausado(Usuario usuario) {
        return usuario != null && usuario.getNegocio() != null && usuario.getNegocio().estaPausado();
    }

    // El login da su propio aviso, y quien ya pagó tiene que poder confirmar su pago
    private static boolean permitidoEnPausa(HttpServletRequest request) {
        String ruta = request.getRequestURI();
        return ruta.startsWith("/api/auth/") || ruta.startsWith("/api/pagos/");
    }
}