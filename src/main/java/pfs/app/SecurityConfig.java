package pfs.app;

import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder encoder(){return new BCryptPasswordEncoder(12);}
    @Bean UserDetailsService users(Accounts accounts){return email -> accounts.findByEmail(email.strip().toLowerCase(java.util.Locale.ROOT))
        .map(a->new UserPrincipal(a.id,a.email,a.passwordHash)).orElseThrow(()->new UsernameNotFoundException("계정을 확인해주세요."));}
    @Bean @Order(1) @ConditionalOnWebApplication
    SecurityFilterChain ingest(HttpSecurity http,Devices devices,Accounts accounts) throws Exception {
        return http.securityMatcher("/api/ingest")
            .csrf(c->c.disable()).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a->a.anyRequest().hasRole("DEVICE"))
            .addFilterBefore(new DeviceTokenFilter(devices,accounts),UsernamePasswordAuthenticationFilter.class)
            .exceptionHandling(e->e.authenticationEntryPoint((q,r,x)->r.sendError(401)))
            .build();
    }
    @Bean @Order(2) @ConditionalOnWebApplication
    SecurityFilterChain web(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a->a.requestMatchers("/","/index.html","/app.js","/style.css","/manifest.webmanifest","/sw.js","/icon.svg","/icons/**","/offline.html","/error","/api/auth/csrf","/api/auth/register","/api/health").permitAll().anyRequest().authenticated())
            .csrf(c->c.csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
            .formLogin(f->f.loginProcessingUrl("/api/auth/login")
                .successHandler((q,r,a)->{r.setContentType("application/json");r.getWriter().write("{\"authenticated\":true}");})
                .failureHandler((q,r,x)->{r.setStatus(401);r.setContentType("application/json");r.getWriter().write("{\"message\":\"로그인 정보를 확인해주세요.\"}");}))
            .logout(l->l.logoutUrl("/api/auth/logout").logoutSuccessHandler((q,r,a)->r.setStatus(204)))
            .exceptionHandling(e->e.authenticationEntryPoint((q,r,x)->r.sendError(401)))
            .headers(h->h.contentSecurityPolicy(c->c.policyDirectives("default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'")))
            .build();
    }
}
