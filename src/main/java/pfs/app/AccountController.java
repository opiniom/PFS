package pfs.app;

import java.security.SecureRandom;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class AccountController {
    private final Accounts accounts; private final Devices devices; private final PasswordEncoder encoder;
    public AccountController(Accounts accounts,Devices devices,PasswordEncoder encoder){this.accounts=accounts;this.devices=devices;this.encoder=encoder;}
    public record Registration(String email,String password,String name){}
    public record AccountView(Long id,String email,String name){}
    @GetMapping("/health") public Map<String,String> health(){return Map.of("status","UP");}
    @GetMapping("/auth/csrf") public Map<String,String> csrf(CsrfToken csrf){return Map.of("headerName",csrf.getHeaderName(),"token",csrf.getToken());}
    @PostMapping("/auth/register") @ResponseStatus(HttpStatus.CREATED)
    public AccountView register(@RequestBody Registration request){
        String email=Checks.text(request.email(),254,"이메일").toLowerCase(Locale.ROOT);
        if(!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw Checks.bad("이메일 형식을 확인해주세요.");
        if(request.password()==null || request.password().length()<10 || request.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) throw Checks.bad("비밀번호는 10자 이상, UTF-8 기준 72바이트 이하여야 합니다.");
        Models.Account a=new Models.Account();a.email=email;a.displayName=Checks.text(request.name(),60,"이름");a.passwordHash=encoder.encode(request.password());
        try {a=accounts.saveAndFlush(a);} catch(DataIntegrityViolationException ex){throw new ResponseStatusException(HttpStatus.CONFLICT,"이미 사용 중인 이메일입니다.");}
        return new AccountView(a.id,a.email,a.displayName);
    }
    @GetMapping("/auth/me") public AccountView me(@AuthenticationPrincipal UserPrincipal user){var a=accounts.findById(user.id()).orElseThrow(Checks::missing);return new AccountView(a.id,a.email,a.displayName);}
    public record DeviceRequest(String name){}
    public record DeviceView(Long id,String name,boolean revoked){}
    public record DeviceCreated(Long id,String name,String token){}
    @GetMapping("/devices") public List<DeviceView> devices(@AuthenticationPrincipal UserPrincipal user){return devices.findByOwnerIdOrderByIdDesc(user.id()).stream().map(d->new DeviceView(d.id,d.name,d.revoked)).toList();}
    @PostMapping("/devices") public DeviceCreated create(@AuthenticationPrincipal UserPrincipal user,@RequestBody DeviceRequest request){
        byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var d=new Models.Device();d.ownerId=user.id();d.name=Checks.text(request.name(),60,"기기 이름");d.tokenHash=Checks.hash(token);d=devices.saveAndFlush(d);
        return new DeviceCreated(d.id,d.name,token);
    }
    @DeleteMapping("/devices/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal UserPrincipal user,@PathVariable Long id){var d=devices.findByIdAndOwnerId(id,user.id()).orElseThrow(Checks::missing);d.revoked=true;devices.saveAndFlush(d);}
}
