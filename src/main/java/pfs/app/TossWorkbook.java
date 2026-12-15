package pfs.app;

import java.io.*;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.zip.*;
import org.apache.poi.poifs.crypt.*;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.web.server.ResponseStatusException;
import pfs.app.StatementParser.Row;

final class TossWorkbook {
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("uuuu.MM.dd HH:mm:ss")
        .withResolverStyle(ResolverStyle.STRICT);
    private static final int MAX=2*1024*1024;
    private TossWorkbook(){}

    static List<Row> parse(byte[] bytes,String password,String alias){
        if(bytes.length<8 || bytes.length>MAX || password.length()>256)
            throw Checks.bad("엑셀 크기나 열기 암호를 확인하세요.");
        String institution="토스 · "+Row.alias(alias,30);
        try{
            byte[] data=unpack(bytes,password);
            try {
                checkZip(data);
                try(var book=new XSSFWorkbook(new ByteArrayInputStream(data))){
                    return rows(book.getSheetAt(0),institution);
                }
            } finally {Arrays.fill(data,(byte)0);}
        }catch(ResponseStatusException ex){throw ex;}
        catch(Exception ex){throw Checks.bad("토스 XLSX 파일 또는 열기 암호를 확인하세요.");}
        finally{Arrays.fill(bytes,(byte)0);}
    }

    private static byte[] unpack(byte[] bytes,String password)throws Exception{
        if(bytes[0]=='P' && bytes[1]=='K')return bytes;
        try(var fs=new POIFSFileSystem(new ByteArrayInputStream(bytes))){
            var info=new EncryptionInfo(fs);
            if(info.getHeader().getKeySize()>256 || info.getVerifier().getSpinCount()>1000000)
                throw Checks.bad("지원하지 않는 암호화 형식입니다.");
            var decoder=Decryptor.getInstance(info);
            if(password.isEmpty() || !decoder.verifyPassword(password))
                throw Checks.bad("엑셀 열기 암호를 확인하세요.");
            try(var stream=decoder.getDataStream(fs)){
                byte[] data=stream.readNBytes(MAX+1);
                if(data.length>MAX)throw Checks.bad("압축 파일이 너무 큽니다.");
                return data;
            }
        }
    }

    private static void checkZip(byte[] data)throws IOException{
        int count=0,total=0;
        try(var zip=new ZipInputStream(new ByteArrayInputStream(data))){
            var buffer=new byte[8192];
            for(ZipEntry entry;(entry=zip.getNextEntry())!=null;){
                String path=entry.getName().toLowerCase(Locale.ROOT);
                if(++count>200 || path.contains("vbaproject") || path.contains("externallinks/") ||
                        path.contains("embeddings/") || path.contains("../"))
                    throw Checks.bad("외부 연결이나 첨부 개체가 없는 XLSX를 사용하세요.");
                for(int n;(n=zip.read(buffer))!=-1;){
                    total+=n;
                    if(total>16*1024*1024)throw Checks.bad("엑셀 압축 해제 용량을 초과했습니다.");
                }
            }
        }
    }

    private static String text(org.apache.poi.ss.usermodel.Row row,int col){
        var cell=row.getCell(col);
        if(cell==null || cell.getCellType()==CellType.BLANK)return "";
        if(cell.getCellType()!=CellType.STRING)throw Checks.bad((row.getRowNum()+1)+"행의 문자 형식을 확인하세요.");
        return cell.getStringCellValue().strip();
    }

    private static List<Row> rows(Sheet sheet,String institution){
        var h=sheet.getRow(8);
        var headers=Map.of(1,"거래일시",2,"적요",3,"거래유형",5,"계좌번호",6,"거래금액",7,"거래후잔액",8,"메모");
        for(var pair:headers.entrySet()){
            if(h==null || !text(h,pair.getKey()).replaceAll("[\\s/·]","").replace("(원)","").equals(pair.getValue()))
                throw Checks.bad("첫 시트 9행이 지원하는 토스 거래내역서 양식과 다릅니다.");
        }
        List<Row> result=new ArrayList<>();
        for(var r:sheet){
            if(r.getRowNum()<9)continue;
            int line=r.getRowNum()+1;
            String when=text(r,1);
            Cell value=r.getCell(6);
            if(when.isEmpty() && (value==null || value.getCellType()==CellType.BLANK) &&
                text(r,2).isEmpty() && text(r,3).isEmpty())continue;
            if(result.size()>=500)throw Checks.bad("기간을 나눠 500건 이하로 다시 발급해주세요.");
            if(value==null || value.getCellType()!=CellType.NUMERIC)
                throw Checks.bad(line+"행의 거래금액은 숫자여야 합니다.");
            var amount=BigDecimal.valueOf(value.getNumericCellValue());
            LocalDateTime time;
            try{time=LocalDateTime.parse(when,DATE);}
            catch(DateTimeException ex){throw Checks.bad(line+"행의 거래일시를 확인하세요.");}
            String type=text(r,3);
            boolean debit=amount.signum()<0 || type.equals("출금");
            boolean unknown=amount.signum()>0 && !type.equals("출금") && !type.equals("입금")
                || amount.signum()<0 && type.equals("입금");
            String memo=text(r,2);
            String merchant=memo.replaceAll("[\\p{Cc}\\p{Cf}]"," ").replaceAll("[\\p{Nd}][\\p{Nd} -]*[\\p{Nd}]","*").strip();
            if(merchant.isEmpty() || merchant.length()>100 || merchant.matches("^[=+@-].*"))merchant="거래처 확인";
            String kind=debit?"EXPENSE":"INCOME";
            if(type.contains("이체") || type.contains("송금"))kind=debit?"REMIT_OUT":"REMIT_IN";
            if(debit && type.contains("저축"))kind="SAVING";
            if(debit && type.contains("투자"))kind="INVESTMENT";
            if(type.contains("본인"))kind=debit?"OWN_OUT":"OWN_IN";
            String cat=SyntheticCsv.suggest(merchant);
            var row=new Row(line,institution,"",time,amount.abs(),merchant,debit?"OUT":"IN",kind,cat).checked();
            result.add(unknown?new Row(line,institution,"",time,row.amount(),merchant,"REVIEW","",cat):row);
        }
        if(result.isEmpty())throw Checks.bad("거래가 없습니다.");
        return List.copyOf(result);
    }
}
