package pfs.app;

import java.time.*;
import java.time.format.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
class SyntheticCsv implements StatementParser {
    static final String HEADER="institution,reference,time,amount,merchant,direction,kind,category";
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
        .withResolverStyle(ResolverStyle.STRICT);

    public boolean accepts(String header) { return HEADER.equals(header); }

    public List<Row> parse(List<String> lines) {
        List<Row> result=new ArrayList<>();
        for(int i=1;i<lines.size();i++){
            try {
                var c=fields(lines.get(i));
                if(c.size()!=8 || !c.get(3).matches("[1-9][0-9]{0,11}")) throw new IllegalArgumentException();
                String direction=c.get(5);
                String kind=c.get(6).isEmpty()?("IN".equals(direction)?"INCOME":"EXPENSE"):c.get(6);
                String category=c.get(7).isEmpty()?suggest(c.get(4)):c.get(7);
                result.add(new Row(i+1,c.get(0),c.get(1),LocalDateTime.parse(c.get(2),TIME),
                    new BigDecimal(c.get(3)),c.get(4),direction,kind,category).checked());
            } catch (RuntimeException invalid) {
                throw Checks.bad((i+1)+"행을 확인하세요. 일시·원 단위 금액·유형·별칭 형식이 맞지 않습니다.");
            }
        }
        return List.copyOf(result);
    }

    private String suggest(String name) {
        if(name.contains("카페")) return "CAFE";
        if(name.contains("식당")) return "FOOD";
        if(name.contains("교통")) return "TRANSPORT";
        if(name.contains("급여")) return "SALARY";
        return "OTHER";
    }

    // The test format allows escaped quotes and commas, but not multiline fields.
    private List<String> fields(String line) {
        if(line.length()>1000) throw new IllegalArgumentException();
        List<String> cells=new ArrayList<>();
        StringBuilder cell=new StringBuilder();
        boolean quoted=false, closed=false;
        for(int i=0;i<line.length();i++){
            char ch=line.charAt(i);
            if(quoted){
                if(ch!='"') cell.append(ch);
                else if(i+1<line.length() && line.charAt(i+1)=='"'){cell.append(ch);i++;}
                else {quoted=false;closed=true;}
            } else if(ch==','){
                cells.add(cell.toString().strip());cell.setLength(0);closed=false;
            } else if(closed) throw new IllegalArgumentException();
            else if(ch=='"' && cell.isEmpty()) quoted=true;
            else if(ch=='"') throw new IllegalArgumentException();
            else cell.append(ch);
        }
        if(quoted) throw new IllegalArgumentException();
        cells.add(cell.toString().strip());
        return cells;
    }
}
