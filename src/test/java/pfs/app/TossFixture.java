package pfs.app;

import java.io.*;
import org.apache.poi.poifs.crypt.*;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

final class TossFixture {
    static byte[] generate(String secret) throws Exception {
        var out=new ByteArrayOutputStream();
        try(var book=new XSSFWorkbook()){
            var sheet=book.createSheet();
            var header=sheet.createRow(8);
            String[] labels={"거래 일시","적요","거래 유형","기타","계좌번호","거래 금액(원)","거래 후 잔액","메모"};
            for(int i=0;i<labels.length;i++)header.createCell(i+1).setCellValue(labels[i]);
            for(int i=0;i<3;i++){
                var row=sheet.createRow(9+i);
                row.createCell(1).setCellValue("2025.12.03 11:22:0"+i);
                row.createCell(2).setCellValue(i==0?"가상카페":"가상내역");
                row.createCell(3).setCellValue(new String[]{"카드결제","입금","기타"}[i]);
                row.createCell(4).setCellValue("PRIVATE");
                row.createCell(5).setCellValue("012345678901");
                row.createCell(6).setCellValue(new int[]{-4500,50000,1200}[i]);
                row.createCell(7).setCellValue(7654321);
                row.createCell(8).setCellValue("NEVER_IMPORT");
            }
            if(secret.isEmpty()){book.write(out);return out.toByteArray();}
            try(var fs=new POIFSFileSystem()){
                var enc=new EncryptionInfo(EncryptionMode.agile).getEncryptor();
                enc.confirmPassword(secret);
                try(var stream=enc.getDataStream(fs)){book.write(stream);}
                fs.writeFilesystem(out);
            }
        }
        return out.toByteArray();
    }
}
