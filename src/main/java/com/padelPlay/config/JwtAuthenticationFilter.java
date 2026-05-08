package com.padelPlay.config;

import com.padelPlay.entity.Administrateur;
import com.padelPlay.entity.Membre;
import com.padelPlay.repository.AdministrateurRepository;
import com.padelPlay.repository.MembreRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtConfig jwtConfig;
    private final AdministrateurRepository administrateurRepository;
    private final MembreRepository membreRepository;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        // si pas de token → on laisse passer (les routes publiques sont gérées dans SecurityConfig)
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.debug("Aucun header Authorization Bearer trouvé, requête publique ou non authentifiée");
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7); // enlève "Bearer "

        if (!jwtConfig.isTokenValid(token)) {
            log.warn("Token JWT invalide ou expiré : {}", token);
            filterChain.doFilter(request, response);
            return;
        }

        String email = jwtConfig.extractEmail(token);
        String role = jwtConfig.extractRole(token);

        if ("ADMIN".equals(role)) {
            // vérifier que l'admin existe toujours en BDD
            Administrateur admin = administrateurRepository.findByEmail(email).orElse(null);
            if (admin == null) {
                log.warn("Admin {} non trouvé en base, authentification refusée", email);
                filterChain.doFilter(request, response);
                return;
            }
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            email,
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + role))
                    );
            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.info("Admin {} authentifié avec le rôle {}", email, role);
        } else if ("MEMBRE".equals(role) || "LIBRE".equals(role) || "GLOBAL".equals(role) || "SITE".equals(role)) { // MODIFICATION ICI
            // Authentification membre (par matricule)
            Membre membre = null;
            if (email != null) {
                membre = membreRepository.findByMatricule(email).orElse(null);
            }
            if (membre == null) {
                log.warn("Membre {} non trouvé en base, authentification refusée", email);
                filterChain.doFilter(request, response);
                return;
            }
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            membre.getMatricule(),
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + role)) // Utilise le rôle réel du token
                    );
            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.info("Membre {} authentifié avec le rôle {}", membre.getMatricule(), role);
        } else {
            log.error("Rôle inconnu ou non supporté dans le token JWT : {} pour email {}", role, email);
        }
        filterChain.doFilter(request, response);
    }
}
