package com.example.hydra_Crud.Config;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Lee el JWT de cada pedido y, si es valido, deja al usuario autenticado.
 * El token puede venir en:
 *   - cabecera Authorization: Bearer <token>
 *   - parametro ?token=<token>
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String token = resolveToken(request);

        if (token != null) {
            try {
                Claims claims = jwtService.parse(token);
                if ("access".equals(claims.get("typ"))) {
                    String rol = claims.get("rol", String.class);
                    var authorities = rol == null
                            ? List.<SimpleGrantedAuthority>of()
                            : List.of(new SimpleGrantedAuthority("ROLE_" + rol));
                    AuthUser usuario = new AuthUser(
                            claims.getSubject(),
                            rol,
                            claims.get("run", String.class),
                            claims.get("nombre", String.class));
                    var authentication = new UsernamePasswordAuthenticationToken(
                            usuario, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception ignored) {
                // Token invalido/vencido: se sigue sin autenticar (=> 401 si la ruta lo exige).
            }
        }

        filterChain.doFilter(request, response);
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7).trim();
        }
        String param = request.getParameter("token");
        return (param != null && !param.isBlank()) ? param : null;
    }
}
