package pfs.app;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class DeviceTokenFilter extends OncePerRequestFilter {
    private final Devices devices;
    private final Accounts accounts;
    public DeviceTokenFilter(Devices devices,Accounts accounts){this.devices=devices;this.accounts=accounts;}
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        String authorization=request.getHeader("Authorization");
        if(authorization!=null && authorization.startsWith("Bearer ") && authorization.length()<200) {
            var device=devices.findByTokenHashAndRevokedFalse(Checks.hash(authorization.substring(7)));
            if(device.isPresent()) {
                var d=device.get();
                accounts.findById(d.ownerId).ifPresent(a->{
                    var auth=new UsernamePasswordAuthenticationToken(new UserPrincipal(a.id,a.email,""),null,List.of(new SimpleGrantedAuthority("ROLE_DEVICE")));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                    request.setAttribute("deviceId",d.id);
                });
            }
        }
        chain.doFilter(request,response);
    }
}
