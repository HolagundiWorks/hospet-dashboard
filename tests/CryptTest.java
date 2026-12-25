package local.dashboard;

import java.security.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;

public final class CryptTest {
    static int wrong;
    static void yes(String what,boolean so) { if(!so) { wrong++; System.out.println("WRONG "+what); } }
    interface Work { Object run() throws Exception; }
    static void no(String what,Work work) { try { work.run(); yes(what,false); } catch(GeneralSecurityException right) { } catch(Exception other) { yes(what+" "+other,false); } }
    public static void main(String[] none) throws Exception {
        SecretKeySpec key=new SecretKeySpec(Crypt.random(32),"AES"),other=new SecretKeySpec(Crypt.random(32),"AES"); String text="Wall 4.50 × 3.00 − ₹1,200 ಕನ್ನಡ";
        String sealed=Crypt.seal(key,"notes/1",text); yes("opens",Crypt.open(key,"notes/1",sealed).equals(text)); yes("never the same twice",!sealed.equals(Crypt.seal(key,"notes/1",text))); yes("empty",Crypt.open(key,"a",Crypt.seal(key,"a","")).isEmpty());
        no("other key",()->Crypt.open(other,"notes/1",sealed)); no("moved to another entry",()->Crypt.open(key,"notes/2",sealed)); no("not base64",()->Crypt.open(key,"notes/1","***")); no("too short",()->Crypt.open(key,"notes/1","AAAA"));
        byte[] bytes=Base64.getDecoder().decode(sealed); for(int i=0;i<bytes.length;i++) { byte[] changed=bytes.clone(); changed[i]^=1; no("changed at "+i,()->Crypt.open(key,"notes/1",changed)); }
        String plain="{\"app\":\"ARLU\",\"notes\":\""+text+"\"}",locked=Crypt.lock("ARLU","correct horse",plain);
        yes("locked is told",Crypt.locked(locked) && !Crypt.locked(plain) && !Crypt.locked("") && Crypt.appOf(locked).equals("ARLU")); yes("nothing to read",!locked.contains("notes")); yes("unlocks",Crypt.unlock("correct horse",locked).equals(plain));
        no("wrong password",()->Crypt.unlock("correct hors",locked)); no("another app's",()->Crypt.unlock("correct horse",locked.replace("ARLU","ARTO"))); no("cut short",()->Crypt.unlock("correct horse",locked.substring(0,60))); no("too many rounds",()->Crypt.unlock("correct horse",locked.replace("200000","2000000000")));
        System.out.println(wrong==0?"CryptTest: all right":"CryptTest: "+wrong+" WRONG"); if(wrong>0) System.exit(1);
    }
}
