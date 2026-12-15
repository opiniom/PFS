package pfs.app;

import jakarta.servlet.http.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.time.*;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import pfs.app.StatementParser.Row;

@RestController
@RequestMapping("/api/statements")
public class StatementController {
    private static final int LIMIT=512*1024;
    private static final String SLOT="pfs.statement";
    private final List<StatementParser> parsers;
    private final Entries entries;
    private final Accounts accounts;

    public StatementController(List<StatementParser> parsers,Entries entries,Accounts accounts){
        this.parsers=parsers; this.entries=entries; this.accounts=accounts;
    }

    record Draft(UUID id, Long owner, Instant expires, Map<Integer,String> keys,Map<Integer,String> bindings,Map<String,String> originals){}
    private static String binding(Row r){
        return Checks.hash(r.institution()+"|"+r.reference()+"|"+r.direction());
    }
    public record Preview(UUID id,List<Row> rows,Set<Integer> duplicates){}
    public record Confirmation(UUID id,boolean confirmed,List<Row> rows){}
    public record Receipt(int added,int duplicates){}

    @PostMapping(value="/preview",consumes="text/csv")
    public Preview preview(@AuthenticationPrincipal UserPrincipal user,HttpServletRequest request) throws IOException {
        if(request.getContentLengthLong()>LIMIT) throw Checks.bad("파일은 512 KiB 이하여야 합니다.");
        byte[] input=request.getInputStream().readNBytes(LIMIT+1);
        if(input.length>LIMIT) throw Checks.bad("파일은 512 KiB 이하여야 합니다.");
        String csv;
        try { csv=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(input)).toString(); }
        catch(CharacterCodingException invalid){throw Checks.bad("UTF-8 CSV 파일만 지원합니다.");}
        var lines=csv.replaceFirst("^\uFEFF","").lines().limit(502).toList();
        if(lines.size()<2 || lines.size()>501) throw Checks.bad("제목 행 아래에 거래 1~500건을 넣어주세요.");
        var parser=parsers.stream().filter(p->p.accepts(lines.get(0))).findFirst()
            .orElseThrow(()->Checks.bad("지원하지 않는 양식입니다. 가상 CSV 예시를 확인하세요."));
        var rows=parser.parse(lines);
        return prepare(user,request,rows);
    }

    @PostMapping(value="/preview",consumes="multipart/form-data")
    public Preview excel(@AuthenticationPrincipal UserPrincipal user,HttpServletRequest request,
            @RequestPart("file") org.springframework.web.multipart.MultipartFile file,
            @RequestPart("unlock") org.springframework.web.multipart.MultipartFile unlock,
            @RequestPart("alias") String alias) throws IOException {
        if(file.getSize()>2097152 || unlock.getSize()>1024 || file.getOriginalFilename()==null ||
                !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx"))
            throw Checks.bad("2 MiB 이하의 토스 XLSX를 선택하세요.");
        byte[] secret=unlock.getBytes().clone();
        try{
            return prepare(user,request,TossWorkbook.parse(file.getBytes().clone(),new String(secret,StandardCharsets.UTF_8),alias));
        }finally{Arrays.fill(secret,(byte)0);}
    }

    private Preview prepare(UserPrincipal user,HttpServletRequest request,List<Row> rows){
        var keys=new HashMap<Integer,String>();
        var bindings=new HashMap<Integer,String>();
        var duplicates=new HashSet<Integer>();
        var seen=new HashSet<String>();
        var existing=entries.findByOwnerIdAndDedupKeyIn(user.id(),rows.stream().map(r->r.key(user.id())).toList());
        var originals=new HashMap<String,String>();
        existing.forEach(e->{seen.add(e.dedupKey);originals.put(e.dedupKey,e.payloadHash);});
        for(Row row:rows){
            String key=row.key(user.id());
            keys.put(row.line(),key);
            bindings.put(row.line(),binding(row));
            String fingerprint=row.fingerprint();
            String prior=originals.putIfAbsent(key,fingerprint);
            if(prior!=null && !prior.equals(fingerprint))
                throw Checks.bad(row.line()+"행의 참조값이 다른 거래에 사용되었습니다. 원본을 확인하세요.");
            if(!seen.add(key)) duplicates.add(row.line());
        }
        var draft=new Draft(UUID.randomUUID(),user.id(),Instant.now().plusSeconds(900),Map.copyOf(keys),Map.copyOf(bindings),Map.copyOf(originals));
        request.getSession().setAttribute(SLOT,draft);
        return new Preview(draft.id(),rows,duplicates);
    }

    @PostMapping("/confirm")
    @Transactional
    public Receipt confirm(@AuthenticationPrincipal UserPrincipal user,HttpSession session,@RequestBody Confirmation request){
        if(!(session.getAttribute(SLOT) instanceof Draft draft) || !draft.owner().equals(user.id())
                || !draft.id().equals(request.id()) || !draft.expires().isAfter(Instant.now()))
            throw Checks.bad("미리보기가 만료되었습니다. 파일을 다시 선택하세요.");
        if(!request.confirmed() || request.rows()==null || request.rows().isEmpty()
                || request.rows().size()>draft.keys().size()) throw Checks.bad("저장할 거래를 확인하세요.");
        accounts.lockForImport(user.id()).orElseThrow(Checks::missing);
        var seen=new HashSet<String>();
        for(var existing:entries.findByOwnerIdAndDedupKeyIn(user.id(),draft.keys().values())){
            if(!Objects.equals(existing.payloadHash,draft.originals().get(existing.dedupKey)))
                throw Checks.bad("저장 중 동일 참조값에 다른 거래가 발견되었습니다.");
            seen.add(existing.dedupKey);
        }
        var lines=new HashSet<Integer>();
        var batch=new ArrayList<Models.Entry>();
        for(var raw:request.rows()){
            if(raw==null || !lines.add(raw.line()) || !draft.keys().containsKey(raw.line()))
                throw Checks.bad("미리보기 행 번호를 확인하세요.");
            var row=raw.checked();
            String expected=draft.bindings().get(row.line());
            if(!expected.equals(binding(row)) && !expected.equals(Checks.hash(row.institution()+"|"+row.reference()+"|REVIEW"))) throw Checks.bad("원본 식별 정보가 변경되었습니다.");
            String key=draft.keys().get(row.line());
            if(!seen.add(key)) continue;
            var e=new Models.Entry();
            e.ownerId=user.id(); e.source="STATEMENT"; e.institution=row.institution();
            e.amount=row.amount(); e.merchant=row.merchant(); e.kind=row.kind(); e.category=row.category();
            e.occurredAt=row.time().atZone(LedgerService.ZONE).toInstant(); e.receivedAt=LedgerService.now();
            e.dedupKey=key; e.payloadHash=draft.originals().get(key);
            batch.add(e);
        }
        entries.saveAllAndFlush(batch);
        return new Receipt(batch.size(),request.rows().size()-batch.size());
    }
}
