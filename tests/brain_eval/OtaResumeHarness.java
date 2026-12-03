package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import com.sun.net.httpserver.HttpServer;
final class OtaResumeHarness {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        byte[] data=new byte[1000000];new Random(19).nextBytes(data);int split=610000;
        String hash=java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        File tmp=Files.createTempDirectory("ota-test").toFile(),part=new File(tmp,"update.part");
        List<String> ranges=new ArrayList<>();int[] mode={0};int[] sent={0};
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/asset",x->{
            String range=x.getRequestHeaders().getFirst("Range");ranges.add(range);
            int offset=range==null?0:Integer.parseInt(range.substring(6,range.length()-1));
            try{
                if(mode[0]==1){x.sendResponseHeaders(200,data.length);return;}
                if(mode[0]==2){x.getResponseHeaders().set("Content-Range","bytes 0-999999/1000000");x.sendResponseHeaders(206,data.length-offset);return;}
                if(mode[0]==3){x.sendResponseHeaders(416,-1);return;}
                if(offset>0)x.getResponseHeaders().set("Content-Range","bytes "+offset+"-"+(data.length-1)+"/"+data.length);
                x.sendResponseHeaders(offset==0?200:206,data.length-offset);
                int count=offset==0?split:data.length-offset;sent[0]+=count;
                x.getResponseBody().write(data,offset,count);
            }finally{x.close();}
        });server.start();
        OtaTransfer.Connect connect=off->{HttpURLConnection c=(HttpURLConnection)new URL("http://127.0.0.1:"+server.getAddress().getPort()+"/asset").openConnection();c.setReadTimeout(2000);c.setConnectTimeout(2000);c.setRequestProperty("Accept-Encoding","identity");if(off>0)c.setRequestProperty("Range","bytes="+off+"-");return c;};
        try{
            try{OtaTransfer.transfer(part,data.length,connect,(n,s)->{},()->false,1,0);throw new AssertionError("expected interruption");}catch(OtaTransfer.Paused expected){}
            check(part.length()==split,"61% preserved");
            // A separate invocation simulates app restart. No initial bytes requested a second time.
            for(int bad=1;bad<=3;bad++){mode[0]=bad;try{OtaTransfer.transfer(part,data.length,connect,(n,s)->{},()->false,1,0);throw new AssertionError("unsafe response accepted");}catch(OtaTransfer.Rejected expected){}check(part.length()==split,"partial unchanged");}
            mode[0]=0;OtaTransfer.transfer(part,data.length,connect,(n,s)->{},()->false,1,0);
            check("bytes=610000-".equals(ranges.get(ranges.size()-1)),"exact resume offset");
            check(sent[0]==data.length,"exactly one APK of payload");check(OtaTransfer.shaMatches(part,data.length,hash),"full SHA verified");
            int requests=ranges.size();OtaTransfer.transfer(part,data.length,connect,(n,s)->{},()->false,1,0);check(ranges.size()==requests,"complete file needs no network");
            try(RandomAccessFile file=new RandomAccessFile(part,"rw")){file.seek(0);file.write(data[0]^1);}
            check(!OtaTransfer.shaMatches(part,data.length,hash),"corrupt old prefix rejected");
            try{OtaTransfer.transfer(part,data.length+1,connect,(n,s)->{},()->true,3,0);throw new AssertionError("pause ignored");}catch(OtaTransfer.Paused expected){}
            check(part.length()==data.length,"manual pause preserves file");
            System.out.println("OTA resume: 61% interruption, restart, HTTP 200/206/416 guards, exact bytes, SHA and pause passed");
        }finally{server.stop(0);part.delete();tmp.delete();}
    }
}
