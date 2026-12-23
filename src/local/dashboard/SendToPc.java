package local.dashboard;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509TrustManager;
import javax.security.auth.x500.X500Principal;

/**
 * Sends one file to a computer on the same Wi-Fi that runs ARLU Receive (desktop/), over the open LocalSend protocol
 * (github.com/localsend/protocol, version 2). Only sends; it never listens for anything.
 */
final class SendToPc {
    private static final int PORT=53317, LARGEST_ANSWER=256*1024;
    private static final String API="/api/localsend/v2/";

    private static final class Device {
        final String address,name,fingerprint;
        Device(String address,String name,String fingerprint) { this.address=address; this.name=name; this.fingerprint=fingerprint; }
    }

    /** A failure whose message is written for the user. */
    private static final class Refused extends IOException {
        Refused(String message) { super(message); }
    }

    private final Activity activity;
    private final Uri file;
    private final String name,type;
    private final SharedPreferences memory;
    private final ExecutorService work=Executors.newFixedThreadPool(48);
    private final LinearLayout body;
    private final TextView status;
    private final LinearLayout devices;
    private final Set<String> shown=new HashSet<>();
    /** A computer was chosen, so those that answer later are not offered. */
    private boolean chosen;
    private volatile boolean closed;
    private volatile HttpURLConnection active;

    /** Tells that a file was saved, and offers the computer or any other app. */
    static void offer(Activity activity,String title,Uri file,String type) {
        String name=nameOf(activity,file);
        Intent send=new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM,file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newUri(activity.getContentResolver(),name,file));
        Popup.show(activity,title,Popup.text(activity,name+"\nIt is in Downloads/ARLU on this phone.",Type.TITLE,Md.ON_SURFACE),640,
            Popup.close("Done"),
            Popup.run("Other apps",Popup.TONAL,()->activity.startActivity(Intent.createChooser(send,"Send "+name))),
            Popup.run("Send to PC",Popup.FILLED,()->new SendToPc(activity,file,name,type).open()));
    }

    /** The name the phone gave it, which differs from the one asked for when that was taken. */
    private static String nameOf(Context context,Uri file) {
        try(Cursor row=context.getContentResolver().query(file,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(row!=null && row.moveToFirst() && row.getString(0)!=null) return row.getString(0);
        }
        return "ARLU file";
    }

    private SendToPc(Activity activity,Uri file,String name,String type) {
        this.activity=activity; this.file=file; this.name=name; this.type=type;
        memory=activity.getSharedPreferences("send-to-pc",Context.MODE_PRIVATE);
        body=new LinearLayout(activity); body.setOrientation(LinearLayout.VERTICAL);
        status=Popup.text(activity,"",Type.TITLE,Md.ON_SURFACE);
        devices=new LinearLayout(activity); devices.setOrientation(LinearLayout.VERTICAL);
        body.addView(status); body.addView(devices);
        // Were the screen to sleep, Android would close the popup and the transfer with it.
        body.setKeepScreenOn(true);
        body.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) { }
            @Override public void onViewDetachedFromWindow(View view) { stop(); }
        });
    }

    private void open() {
        Popup.show(activity,"Send to PC",body,640,Popup.close("Close"));
        search();
    }

    /** Closing the popup ends whatever is going on; a transfer is then dropped by the computer too. */
    private void stop() {
        closed=true;
        HttpURLConnection connection=active;
        // Closing a connection touches the network, which this thread must not.
        new Thread(()->{ if(connection!=null) connection.disconnect(); }).start();
        work.shutdownNow();
    }

    private void say(String message,int color) {
        activity.runOnUiThread(()->{ if(!closed) { status.setText(message); status.setTextColor(color); } });
    }

    // Finding the computer

    private void search() {
        chosen=false; shown.clear(); devices.removeAllViews();
        String own=ownAddress();
        if(own==null) { say("This phone is not on Wi-Fi.",Md.ERROR); again(); return; }
        say("Looking for ARLU Receive on this Wi-Fi…",Md.ON_SURFACE);
        String network=own.substring(0,own.lastIndexOf('.')+1), last=memory.getString("address","");
        List<String> addresses=new ArrayList<>();
        // The computer used last time is asked first.
        if(last.startsWith(network) && !last.equals(own)) addresses.add(last);
        for(int i=1;i<255;i++) if(!(network+i).equals(own) && !(network+i).equals(last)) addresses.add(network+i);
        CountDownLatch left=new CountDownLatch(addresses.size());
        for(String address:addresses) work.execute(()->{
            try {
                Device device=ask(address);
                if(device!=null) activity.runOnUiThread(()->show(device));
            } finally { left.countDown(); }
        });
        new Thread(()->{
            try { left.await(); } catch(InterruptedException ended) { return; }
            activity.runOnUiThread(()->{
                if(closed || !shown.isEmpty()) return;
                say("No computer found. Open ARLU Receive on the PC, check that both are on the same Wi-Fi, and allow it if Windows Firewall asks.",Md.ON_SURFACE);
                again();
            });
        }).start();
    }

    private void again() { choice("Search again",Popup.TONAL,this::search); }

    private void choice(String label,int style,Runnable click) {
        float density=activity.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-2,Math.round(44*density));
        size.setMargins(0,Math.round(Md.GAP*density),0,0);
        devices.addView(Popup.button(activity,label,style,click),size);
    }

    private void show(Device device) {
        if(closed || chosen || !shown.add(device.fingerprint)) return;
        status.setText("Choose the computer:");
        boolean known=memory.getStringSet("known",Collections.emptySet()).contains(device.fingerprint);
        choice(device.name+"  ·  "+device.address+(known?"  ·  used before":""),known?Popup.FILLED:Popup.TONAL,()->{
            chosen=true; devices.removeAllViews();
            work.execute(()->send(device));
        });
    }

    private static String ownAddress() {
        try {
            for(NetworkInterface network:Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if(!network.isUp() || network.isLoopback() || !network.getName().matches("(wlan|swlan|ap|eth).*")) continue;
                for(InetAddress address:Collections.list(network.getInetAddresses()))
                    if(address instanceof Inet4Address && address.isSiteLocalAddress()) return address.getHostAddress();
            }
        } catch(IOException | RuntimeException error) { Log.w("SendToPc","No network",error); }
        return null;
    }

    /** The receiver at this address, or null. Its name is only a label; the certificate is what identifies it. */
    private Device ask(String address) {
        if(closed) return null;
        try(Socket probe=new Socket()) { probe.connect(new InetSocketAddress(address,PORT),700); }
        catch(IOException nobody) { return null; }
        try {
            Pin pin=new Pin(null);
            HttpsURLConnection connection=connect(address,"info",pin);
            connection.setConnectTimeout(3000); connection.setReadTimeout(4000);
            try {
                if(connection.getResponseCode()!=200) return null;
                String label=new JSONObject(text(connection.getInputStream())).optString("alias","").replaceAll("\\p{Cntrl}"," ").trim();
                if(label.length()>40) label=label.substring(0,40);
                return new Device(address,label.isEmpty()?"Computer":label,pin.seen);
            } finally { connection.disconnect(); }
        } catch(IOException | JSONException | RuntimeException error) {
            Log.w("SendToPc","No answer from "+address,error);
            return null;
        }
    }

    // Sending

    private void send(Device device) {
        try {
            say("Waiting for "+device.name+".\nAccept the file on the computer.",Md.ON_SURFACE);
            long size=0; MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=open(file)) {
                byte[] part=new byte[65536];
                for(int count;(count=in.read(part))>0;) { digest.update(part,0,count); size+=count; }
            }
            String id=UUID.randomUUID().toString();
            JSONObject info=new JSONObject().put("alias","ARLU").put("version","2.0").put("deviceModel",Build.MODEL).put("deviceType","mobile")
                .put("fingerprint",Identity.get().fingerprint).put("port",PORT).put("protocol","https").put("download",false);
            JSONObject item=new JSONObject().put("id",id).put("fileName",name).put("size",size).put("fileType",type).put("sha256",hex(digest.digest()));
            byte[] request=new JSONObject().put("info",info).put("files",new JSONObject().put(id,item)).toString().getBytes(StandardCharsets.UTF_8);

            HttpsURLConnection ready=connect(device.address,"prepare-upload",new Pin(device.fingerprint));
            // Someone has to walk to the computer and accept.
            ready.setConnectTimeout(5000); ready.setReadTimeout(180_000);
            ready.setRequestProperty("Content-Type","application/json");
            post(ready,request.length);
            try(OutputStream out=ready.getOutputStream()) { out.write(request); }
            check(ready.getResponseCode());
            JSONObject answer=new JSONObject(text(ready.getInputStream()));
            ready.disconnect();
            String token=answer.getJSONObject("files").optString(id,"");
            if(token.isEmpty()) throw new Refused("The computer did not take the file.");

            HttpsURLConnection upload=connect(device.address,"upload?sessionId="+encode(answer.getString("sessionId"))+"&fileId="+encode(id)+"&token="+encode(token),new Pin(device.fingerprint));
            upload.setConnectTimeout(5000); upload.setReadTimeout(60_000);
            upload.setRequestProperty("Content-Type",type);
            post(upload,size);
            try(InputStream in=open(file); OutputStream out=upload.getOutputStream()) {
                byte[] part=new byte[65536];
                long sent=0; int told=-1;
                for(int count;(count=in.read(part))>0;) {
                    out.write(part,0,count); sent+=count;
                    int percent=(int)(100*sent/Math.max(1,size));
                    if(percent!=told) say("Sending to "+device.name+" · "+(told=percent)+"%",Md.ON_SURFACE);
                }
            }
            check(upload.getResponseCode());
            upload.disconnect();
            Set<String> known=new HashSet<>(memory.getStringSet("known",Collections.emptySet())); known.add(device.fingerprint);
            memory.edit().putStringSet("known",known).putString("address",device.address).apply();
            say("Sent to "+device.name+".",Md.SUCCESS);
        } catch(Refused refused) {
            fail(refused.getMessage(),device);
        } catch(IOException | GeneralSecurityException | JSONException | RuntimeException error) {
            if(closed) return;
            Log.w("SendToPc","Could not send",error);
            fail("The connection to "+device.name+" was lost.",device);
        }
    }

    private void fail(String message,Device device) {
        say(message,Md.ERROR);
        activity.runOnUiThread(()->{
            if(closed) return;
            choice("Try again",Popup.TONAL,()->{ devices.removeAllViews(); work.execute(()->send(device)); });
        });
    }

    private static void check(int code) throws Refused {
        switch(code) {
            case 200: return;
            case 204: throw new Refused("The computer did not need the file.");
            case 401: throw new Refused("The computer asks for a PIN. Turn that off there to send from ARLU.");
            case 403: throw new Refused("Declined on the computer.");
            case 409: throw new Refused("The computer is busy with another transfer.");
            case 422: throw new Refused("The file arrived damaged.");
            default: throw new Refused("The computer could not take the file (error "+code+").");
        }
    }

    private InputStream open(Uri uri) throws IOException {
        InputStream in=activity.getContentResolver().openInputStream(uri);
        if(in==null) throw new Refused("The file is no longer on this phone.");
        return in;
    }

    private static void post(HttpURLConnection connection,long length) throws IOException {
        connection.setRequestMethod("POST"); connection.setDoOutput(true);
        connection.setFixedLengthStreamingMode(length);
    }

    private HttpsURLConnection connect(String address,String path,Pin pin) throws IOException {
        if(closed) throw new IOException("Closed");
        try {
            SSLContext context=SSLContext.getInstance("TLS");
            context.init(new KeyManager[]{Identity.get()},new TrustManager[]{pin},null);
            HttpsURLConnection connection=(HttpsURLConnection)new URL("https",address,PORT,API+path).openConnection();
            connection.setSSLSocketFactory(context.getSocketFactory());
            // The certificate is the computer's own and names no address; Pin checks it instead.
            connection.setHostnameVerifier((host,session)->pin.seen!=null);
            connection.setUseCaches(false); connection.setInstanceFollowRedirects(false);
            if(pin.expected!=null) active=connection;
            return connection;
        } catch(GeneralSecurityException error) { throw new IOException(error); }
    }

    /**
     * This phone's own certificate, which the computer asks every sender for. The key is made once, inside Android's
     * keystore, and cannot leave the phone.
     */
    private static final class Identity extends X509ExtendedKeyManager {
        private static final String ALIAS="send-to-pc";
        private static Identity one;
        final String fingerprint;
        private final PrivateKey key;
        private final X509Certificate certificate;

        static synchronized Identity get() throws IOException, GeneralSecurityException {
            if(one==null) one=new Identity();
            return one;
        }

        private Identity() throws IOException, GeneralSecurityException {
            KeyStore store=KeyStore.getInstance("AndroidKeyStore"); store.load(null);
            if(!store.containsAlias(ALIAS)) {
                KeyPairGenerator generator=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC,"AndroidKeyStore");
                // TLS hashes before it signs, hence DIGEST_NONE; the certificate itself is signed with SHA-256.
                generator.initialize(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(new java.security.spec.ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256)
                    .setCertificateSubject(new X500Principal("CN=ARLU")).build());
                generator.generateKeyPair();
            }
            key=(PrivateKey)store.getKey(ALIAS,null);
            certificate=(X509Certificate)store.getCertificate(ALIAS);
            fingerprint=hex(MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded()));
        }

        // The computer takes any valid certificate, so the issuers it names are no reason to hold this one back.
        @Override public String chooseClientAlias(String[] types,Principal[] issuers,Socket socket) { return ALIAS; }
        @Override public String chooseEngineClientAlias(String[] types,Principal[] issuers,javax.net.ssl.SSLEngine engine) { return ALIAS; }
        @Override public String[] getClientAliases(String type,Principal[] issuers) { return new String[]{ALIAS}; }
        @Override public X509Certificate[] getCertificateChain(String alias) { return new X509Certificate[]{certificate}; }
        @Override public PrivateKey getPrivateKey(String alias) { return key; }
        @Override public String chooseServerAlias(String type,Principal[] issuers,Socket socket) { return null; }
        @Override public String[] getServerAliases(String type,Principal[] issuers) { return null; }
    }

    /** Notes which certificate answered and, once a computer is chosen, takes no other. */
    private static final class Pin implements X509TrustManager {
        final String expected;
        volatile String seen;
        Pin(String expected) { this.expected=expected; }
        @Override public void checkServerTrusted(X509Certificate[] chain,String kind) throws CertificateException {
            if(chain==null || chain.length==0) throw new CertificateException("No certificate");
            String found;
            try { found=hex(MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded())); }
            catch(GeneralSecurityException error) { throw new CertificateException(error); }
            if(expected!=null && !expected.equals(found)) throw new CertificateException("Another computer answered");
            seen=found;
        }
        @Override public void checkClientTrusted(X509Certificate[] chain,String kind) throws CertificateException { throw new CertificateException("Not a server"); }
        @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    }

    private static String text(InputStream stream) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(InputStream in=stream) {
            byte[] part=new byte[8192];
            for(int count;(count=in.read(part))>0;) {
                bytes.write(part,0,count);
                if(bytes.size()>LARGEST_ANSWER) throw new IOException("Answer too long");
            }
        }
        return new String(bytes.toByteArray(),StandardCharsets.UTF_8);
    }

    private static String encode(String value) throws IOException { return URLEncoder.encode(value,"UTF-8"); }

    private static String hex(byte[] bytes) {
        StringBuilder text=new StringBuilder();
        for(byte each:bytes) text.append(String.format("%02x",each));
        return text.toString();
    }
}
