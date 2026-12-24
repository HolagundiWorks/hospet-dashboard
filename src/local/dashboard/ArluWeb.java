package local.dashboard;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * ARLU's page for a PC's browser, served from the phone over the local network. Nothing is answered without the code
 * that the phone shows; the browser then holds a secret for as long as the server runs.
 */
final class ArluWeb {
    private static final int FIRST_PORT=App.PORT, LAST_PORT=App.PORT+9, LARGEST=128*1024, TRIES=5;

    /** A browser keeps cookies by the phone's address alone, so each app has one by its own name. */
    private static final String COOKIE=App.NAME.toLowerCase(Locale.ROOT);

    private static final class Refused extends Exception {
        final int code; Refused(int code,String message) { super(message); this.code=code; }
    }
    private static final class Answer {
        int code=200; String type="application/json; charset=utf-8"; byte[] body=new byte[0]; String extra="";
    }

    private final Context context;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable changed;
    private final ServerSocket server;
    private final ExecutorService work=new ThreadPoolExecutor(2,16,30,TimeUnit.SECONDS,new SynchronousQueue<>(),new ThreadPoolExecutor.AbortPolicy());
    private final SecureRandom random=new SecureRandom();
    private final String secret;
    private final Tls tls;
    private String code;
    private int wrong;
    private volatile boolean paired;
    volatile long lastUse=System.currentTimeMillis();

    /** Starts listening. `changed` runs, on any thread, when the code or the connection state changes. */
    ArluWeb(Context context,Runnable changed) throws IOException {
        this.context=context; this.changed=changed;
        byte[] bytes=new byte[24]; random.nextBytes(bytes);
        StringBuilder hex=new StringBuilder(); for(byte b:bytes) hex.append(String.format(Locale.US,"%02x",b)); secret=hex.toString();
        newCode(); tls=new Tls(context,App.NAME,address());
        ServerSocket open=null;
        for(int port=FIRST_PORT;open==null;port++) {
            ServerSocket socket=new ServerSocket();
            try { socket.setReuseAddress(true); socket.bind(new InetSocketAddress(port),16); open=socket; }
            catch(IOException taken) { socket.close(); if(port==LAST_PORT) throw taken; }
        }
        server=open;
        new Thread(this::listen,"arlu-web").start();
    }

    int port() { return server.getLocalPort(); }
    synchronized String code() { return code; }
    boolean paired() { return paired; }
    String fingerprint() { return tls.fingerprint; }
    void stop() { try { server.close(); } catch(IOException ignored) { } work.shutdownNow(); }

    private synchronized void newCode() { code=String.format(Locale.US,"%06d",random.nextInt(1000000)); wrong=0; }

    /** This phone's address on the local network, or null. */
    static String address() {
        String found=null;
        try {
            for(NetworkInterface network:Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if(!network.isUp() || network.isLoopback()) continue;
                for(InetAddress address:Collections.list(network.getInetAddresses()))
                    if(address instanceof Inet4Address && address.isSiteLocalAddress() && (found==null || network.getName().startsWith("wlan"))) found=address.getHostAddress();
            }
        } catch(IOException | RuntimeException none) { }
        return found;
    }

    private void listen() {
        while(!server.isClosed()) try {
            Socket socket=server.accept();
            try { work.execute(()->serve(socket)); } catch(RuntimeException busy) { socket.close(); }
        } catch(IOException error) { if(!server.isClosed()) Log.w("ARLU","Could not accept",error); }
    }

    private void serve(Socket socket) {
        try(Socket open=socket) {
            open.setSoTimeout(10000);
            Socket secure=tls.secure(open); if(secure==null) return;
            Answer answer;
            try { answer=handle(new BufferedInputStream(secure.getInputStream())); }
            catch(Refused refused) { answer=say(refused.code,refused.getMessage()); }
            catch(IllegalArgumentException | ArithmeticException bad) { answer=say(422,readable(bad)); }
            catch(JSONException bad) { answer=say(400,"Bad request"); }
            OutputStream out=secure.getOutputStream();
            out.write(("HTTP/1.1 "+answer.code+" "+(answer.code==200?"OK":"Refused")+"\r\nContent-Type: "+answer.type+"\r\nContent-Length: "+answer.body.length
                +"\r\nConnection: close\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\n"
                +"Content-Security-Policy: default-src 'none'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; font-src 'self'; img-src 'self' data:; connect-src 'self'; form-action 'none'; base-uri 'none'\r\n"
                +(answer.extra.contains("Cache-Control")?"":"Cache-Control: no-store\r\n")+answer.extra+"\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(answer.body); out.flush(); secure.close();
        } catch(IOException gone) { /* The browser left. */ }
        catch(RuntimeException error) { Log.w("ARLU","Could not answer",error); }
    }

    private static String readable(RuntimeException error) { return error instanceof No?error.getMessage():"That is not a figure or a calculation"; }
    /** Something asked for that cannot be done, in words for the user. */
    private static final class No extends IllegalArgumentException { No(String message) { super(message); } }

    private static Answer say(int code,String message) {
        Answer answer=new Answer(); answer.code=code;
        try { answer.body=new JSONObject().put("error",message).toString().getBytes(StandardCharsets.UTF_8); } catch(JSONException impossible) { }
        return answer;
    }
    private static Answer json(JSONObject value) { Answer answer=new Answer(); answer.body=value.toString().getBytes(StandardCharsets.UTF_8); return answer; }

    private static String line(InputStream in,int[] left) throws IOException, Refused {
        ByteArrayOutputStream line=new ByteArrayOutputStream();
        for(int c;(c=in.read())!='\n';) {
            if(c<0) throw new IOException("Closed");
            if(--left[0]<0) throw new Refused(431,"Request too long");
            if(c!='\r') line.write(c);
        }
        return line.toString("ISO-8859-1");
    }

    private Answer handle(InputStream in) throws IOException, Refused, JSONException {
        int[] left={16384};
        String[] first=line(in,left).split(" ");
        if(first.length!=3) throw new Refused(400,"Bad request");
        Map<String,String> headers=new HashMap<>();
        for(String line;!(line=line(in,left)).isEmpty();) { int colon=line.indexOf(':'); if(colon>0) headers.put(line.substring(0,colon).trim().toLowerCase(Locale.ROOT),line.substring(colon+1).trim()); }
        // Asked for by a name instead of its address, it may be another site's page trying to reach in.
        String host=headers.getOrDefault("host","");
        if(!host.matches("(\\d{1,3}(\\.\\d{1,3}){3}|localhost)(:\\d+)?")) throw new Refused(403,"Open "+App.NAME+" by the address the phone shows");
        String path=first[1],query=""; int mark=path.indexOf('?');
        if(mark>=0) { query=path.substring(mark+1); path=path.substring(0,mark); }
        if(first[0].equals("GET")) {
            if(path.equals("/")) return page();
            if(path.equals("/font.ttf")) return asset("IBMPlexSans.ttf","font/ttf",true);
        }
        boolean known=false;
        for(String cookie:headers.getOrDefault("cookie","").split(";")) known|=MessageDigest.isEqual(cookie.trim().getBytes(StandardCharsets.UTF_8),(COOKIE+"="+secret).getBytes(StandardCharsets.UTF_8));
        JSONObject body=null;
        if(first[0].equals("POST")) {
            String origin=headers.get("origin");
            if(origin!=null && !origin.equals("https://"+host)) throw new Refused(403,"Another page asked");
            if(!headers.getOrDefault("content-type","").startsWith("application/json")) throw new Refused(415,"Bad request");
            int length;
            try { length=Integer.parseInt(headers.getOrDefault("content-length","")); } catch(NumberFormatException none) { throw new Refused(411,"Length required"); }
            if(length<0 || length>LARGEST) throw new Refused(413,"Too large");
            byte[] bytes=new byte[length];
            for(int at=0,count;at<length;at+=count) { count=in.read(bytes,at,length-at); if(count<0) throw new IOException("Closed"); }
            body=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            if(path.equals("/api/pair")) return pair(body.getString("code"));
        } else if(!first[0].equals("GET")) throw new Refused(405,"Bad request");
        if(!known) throw new Refused(401,"Enter the code on the phone");
        // A page left open asks what is new by itself, which is not use.
        if(!query.contains("quiet")) lastUse=System.currentTimeMillis();
        if(!paired) { paired=true; changed.run(); }
        if(body!=null) {
            JSONObject asked=body;
            if(path.equals("/api/do")) return json(onMain(()->act(asked)));
            if(path.equals("/api/calc")) return json(calculate(asked.getString("text")));
            throw new Refused(404,"Not found");
        }
        switch(path) {
            case "/api/state": return json(onMain(this::state));
            case "/api/note": { String id=query(query,"id"); return json(onMain(()->note(found(store().find(id))))); }
            case "/api/files": return json(new JSONObject().put("files",files()));
            case "/file": return file(query(query,"id"));
            case "/pdf": {
                String id=query(query,"id"); NoteStore.Note note=onMain(()->found(store().find(id)));
                ByteArrayOutputStream out=new ByteArrayOutputStream(); NotePdf.write(note,out);
                return attached(NotePdf.fileName(note),"application/pdf",out.toByteArray());
            }
            case "/moon": {
                android.graphics.Bitmap moon=found(onMain(()->home().moon())); ByteArrayOutputStream out=new ByteArrayOutputStream(); moon.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
                Answer answer=new Answer(); answer.type="image/png"; answer.body=out.toByteArray(); return answer;
            }
            default: throw new Refused(404,"Not found");
        }
    }

    private static Answer attached(String name,String type,byte[] body) throws IOException {
        Answer answer=new Answer(); answer.type=type; answer.body=body;
        answer.extra="Content-Disposition: attachment; filename*=UTF-8''"+java.net.URLEncoder.encode(name,"UTF-8").replace("+","%20")+"\r\n";
        return answer;
    }

    private static String query(String query,String name) throws IOException {
        for(String part:query.split("&")) if(part.startsWith(name+"=")) return URLDecoder.decode(part.substring(name.length()+1),"UTF-8");
        return "";
    }
    private static <T> T found(T thing) throws Refused { if(thing==null) throw new Refused(404,"It is no longer there"); return thing; }

    /** Made for ARLU; another app puts its own name and logo there. */
    private Answer page() throws IOException {
        Answer answer=asset("web.html","text/html; charset=utf-8",false);
        if(!App.LOGO.isEmpty()) answer.body=new String(answer.body,StandardCharsets.UTF_8).replaceFirst("(?s)<svg class=\"logo\".*?</svg>",java.util.regex.Matcher.quoteReplacement(App.LOGO)).replace("The Architect’s Launcher",App.MOTTO).replace("ARLU",App.NAME).getBytes(StandardCharsets.UTF_8);
        return answer;
    }

    private Answer asset(String name,String type,boolean keep) throws IOException {
        Answer answer=new Answer(); answer.type=type;
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(); byte[] part=new byte[16384];
        try(InputStream in=context.getAssets().open(name)) { for(int count;(count=in.read(part))>0;) bytes.write(part,0,count); }
        answer.body=bytes.toByteArray();
        if(keep) answer.extra="Cache-Control: private, max-age=604800\r\n";
        return answer;
    }

    private synchronized Answer pair(String typed) throws Refused, JSONException {
        if(!MessageDigest.isEqual(typed.trim().getBytes(StandardCharsets.UTF_8),code.getBytes(StandardCharsets.UTF_8))) {
            // A few guesses, then the code is another one.
            if(++wrong>=TRIES) { newCode(); changed.run(); throw new Refused(403,"Wrong too often. The phone now shows a new code."); }
            throw new Refused(403,"That is not the code on the phone");
        }
        newCode(); paired=true; lastUse=System.currentTimeMillis(); changed.run();
        Answer answer=json(new JSONObject().put("done",true));
        answer.extra="Set-Cookie: "+COOKIE+"="+secret+"; Path=/; Secure; HttpOnly; SameSite=Strict\r\n";
        return answer;
    }

    // Notes, plans and the home screen belong to the main thread, so whatever touches them is done there, one after another.

    private <T> T onMain(Callable<T> what) throws IOException, Refused, JSONException {
        FutureTask<T> task=new FutureTask<>(what); main.post(task);
        try { return task.get(9,TimeUnit.SECONDS); }
        catch(InterruptedException | TimeoutException late) { task.cancel(false); throw new Refused(503,"The phone is busy. Try again."); }
        catch(ExecutionException error) {
            Throwable cause=error.getCause();
            if(cause instanceof Refused) throw (Refused)cause;
            if(cause instanceof JSONException) throw (JSONException)cause;
            if(cause instanceof RuntimeException) throw (RuntimeException)cause;
            throw new IOException(cause);
        }
    }
    private static Host home() throws Refused { Host live=App.host; if(live==null) throw new Refused(503,"Open "+App.NAME+" on the phone first"); return live; }
    private NoteStore store() { return new NoteStore(context); }

    // What the page shows. All arithmetic is done here, so that the PC and the phone cannot disagree.

    private JSONObject state() throws JSONException, Refused {
        PersonalData plan=new PersonalData(context); JSONArray events=new JSONArray(),notes=new JSONArray();
        for(PersonalData.Entry one:plan.appointments()) events.put(new JSONObject().put("id",one.id).put("text",one.text).put("time",one.time));
        for(NoteStore.Note one:store().all()) {
            String text=one.text.trim().replaceAll("\\s+"," ");
            notes.put(new JSONObject().put("id",one.id).put("kind",one.kind.name()).put("title",one.title).put("created",one.created)
                .put("detail",one.kind!=NoteStore.Kind.BLANK?one.rows.size()+(one.rows.size()==1?" row":" rows"):text.length()>120?text.substring(0,120)+"…":text));
        }
        JSONArray kinds=new JSONArray(); for(NoteStore.Kind kind:NoteStore.Kind.values()) kinds.put(new JSONObject().put("kind",kind.name()).put("name",kind.title));
        PomodoroTimer.State timer=PomodoroTimer.state(context);
        String version=""; try { version=context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName; } catch(android.content.pm.PackageManager.NameNotFoundException unlikely) { }
        JSONObject state=new JSONObject().put("version",version).put("day",home().day()).put("events",events).put("tasks",list(plan,plan.tasks())).put("follow",list(plan,plan.followUps())).put("notes",notes).put("kinds",kinds)
            .put("timer",new JSONObject().put("focus",timer.focus).put("running",timer.running).put("left",timer.remaining).put("minutes",PomodoroTimer.minutes(context)).put("done",PomodoroTimer.completedToday(context)));
        if(App.HEALTH) state.put("water",new JSONObject().put("count",HydrationReminder.glassesToday(context)).put("goal",DashboardSettings.hydrationGoal(DashboardSettings.store(context))));
        return state;
    }
    private static JSONArray list(PersonalData plan,java.util.List<PersonalData.Entry> entries) throws JSONException {
        JSONArray all=new JSONArray(); for(PersonalData.Entry one:entries) all.put(new JSONObject().put("id",one.id).put("text",one.text).put("done",plan.done(one.id))); return all;
    }

    private static JSONObject note(NoteStore.Note note) throws JSONException {
        JSONArray rows=new JSONArray(); Map<String,BigDecimal> sums=new LinkedHashMap<>();
        for(int i=0;i<note.rows.size();i++) {
            rows.put(new JSONObject().put("raw",new JSONArray(Arrays.asList(note.rows.get(i)))).put("shown",new JSONArray(Arrays.asList(NotesView.shown(note,i)))));
            if(note.kind==NoteStore.Kind.MEASURE) { Measurement.Total total=NotesView.total(note.rows.get(i),note.imperial); if(total!=null) sums.merge(total.uom,total.quantity,BigDecimal::add); }
        }
        JSONArray totals=new JSONArray(); for(Map.Entry<String,BigDecimal> sum:sums.entrySet()) totals.put(ArchiCalc.number(sum.getValue())+" "+sum.getKey());
        return new JSONObject().put("id",note.id).put("kind",note.kind.name()).put("name",note.kind.title).put("title",note.title).put("text",note.text).put("imperial",note.imperial).put("created",note.created)
            .put("file",NotePdf.fileName(note)).put("rows",rows).put("totals",totals);
    }

    // What the page changes

    private static String words(JSONObject body,String name,int most) throws JSONException {
        String text=body.getString(name).trim(); if(text.length()>most) throw new No("That is too long: "+most+" characters at most"); return text;
    }
    private static String needed(JSONObject body,String name) throws JSONException { String text=words(body,name,500); if(text.isEmpty()) throw new No("Write something first"); return text; }

    private JSONObject act(JSONObject body) throws JSONException, Refused {
        String act=body.getString("act"),id=body.isNull("id")?null:body.optString("id"); PersonalData plan=new PersonalData(context); JSONObject done=new JSONObject().put("done",true);
        switch(act) {
            case "event": plan.appointment(id,needed(body,"text"),body.getLong("time")); break;
            case "dropEvent": plan.removeAppointment(id); break;
            case "task": plan.task(id,needed(body,"text")); break;
            case "follow": plan.followUp(id,needed(body,"text")); break;
            case "tick": plan.done(id,body.getBoolean("on")); break;
            case "dropTask": plan.removeTask(id); break;
            case "dropFollow": plan.removeFollowUp(id); break;
            case "water": HydrationReminder.logGlass(context,false); break;
            case "timer": if(PomodoroTimer.state(context).running!=body.getBoolean("on")) PomodoroTimer.toggle(context); break;
            case "timerReset": PomodoroTimer.reset(context); break;
            case "minutes": { int minutes=body.getInt("value"); if(minutes<1 || minutes>TimerDial.MAX_MINUTES) throw new No("Between 1 and "+TimerDial.MAX_MINUTES+" minutes"); PomodoroTimer.setDuration(context,minutes); break; }
            case "newNote": {
                NoteStore.Note note=store().create(NoteStore.Kind.valueOf(body.getString("kind"))); note.title=needed(body,"title"); store().save(note); home().noteChanged(note.id); return done.put("id",note.id);
            }
            default: return change(act,found(store().find(id)),body);
        }
        home().planChanged();
        return done;
    }

    private JSONObject change(String act,NoteStore.Note note,JSONObject body) throws JSONException, Refused {
        if(!home().free(note.id)) throw new Refused(409,"This note is being typed in on the phone. Finish there first.");
        NoteStore store=store();
        switch(act) {
            case "note": {
                boolean title=body.getString("field").equals("title"); String now=title?note.title:note.text, value=body.getString("value");
                if(value.length()>100000) throw new No("That is too long");
                if(!now.equals(body.getString("was"))) throw new Refused(409,"This was changed on the phone meanwhile. Look at it there, then store yours again.");
                if(title) note.title=value; else note.text=value;
                if(note.empty()) throw new No("A note needs a name or something in it. To remove it, use Delete.");
                break;
            }
            case "unit": note.imperial=body.getBoolean("imperial"); store.rememberUnit(note.imperial); break;
            case "cell": {
                String[] row=row(note,body,true); cell(note,row,body.getInt("column"),body.getString("value").trim());
                boolean blank=true; for(String cell:row) if(!cell.isEmpty()) blank=false;
                int index=body.getInt("index"); if(index<note.rows.size()) note.rows.set(index,row); else if(!blank) note.rows.add(row);
                break;
            }
            case "dropRow": row(note,body,false); note.rows.remove(body.getInt("index")); if(note.empty()) throw new No("A note needs a name or something in it. To remove it, use Delete."); break;
            case "deleteNote": store.delete(note); home().noteChanged(note.id); return new JSONObject().put("done",true);
            default: throw new Refused(404,"Not found");
        }
        store.save(note); home().noteChanged(note.id);
        return new JSONObject().put("done",true);
    }

    /** A copy of the row the page means, as long as it is still what the page last saw there. */
    private static String[] row(NoteStore.Note note,JSONObject body,boolean orNew) throws JSONException, Refused {
        int index=body.getInt("index"); JSONArray was=body.optJSONArray("was");
        if(was==null && orNew && index==note.rows.size() && note.kind!=NoteStore.Kind.BLANK) { String[] fresh=new String[note.kind.columns]; Arrays.fill(fresh,""); return fresh; }
        if(was==null || index<0 || index>=note.rows.size() || !new JSONArray(Arrays.asList(note.rows.get(index))).toString().equals(was.toString())) throw new Refused(409,"This row was changed on the phone meanwhile. It is shown as it is now.");
        return note.rows.get(index).clone();
    }

    private static final String[] SIZES={"Length","Breadth","Height/Depth"};
    /** Puts what was typed into one cell; a size worked out has its calculation noted in the description, as on the phone. */
    private static void cell(NoteStore.Note note,String[] row,int column,String typed) {
        if(column<0 || column>=row.length) throw new No("No such column");
        if(typed.length()>500) throw new No("That is too long");
        if(note.kind==NoteStore.Kind.MEASURE && column>0) {
            typed=figures(typed);
            if(column==1) Measurement.count(typed);
            else { BigDecimal value=Measurement.length(typed,note.imperial); if(value!=null && value.signum()<0) throw new No("A size cannot be less than nothing. For a deduction, put −1 under Nos."); row[0]=Measurement.noted(row[0],SIZES[column-2],typed); typed=value==null?"":value.toPlainString(); }
        }
        row[column]=typed;
        if(note.kind==NoteStore.Kind.MEASURE) NotesView.total(row,note.imperial);
    }
    /** What a PC's keyboard has for × ÷ and −; the hyphen between feet and inches stays. */
    static String figures(String typed) { return typed.trim().replaceAll("[xX*]","×").replaceAll("^-|(?<!['′’])\\s*-\\s*|(?<=['′’])\\s+-\\s+","−"); }

    private static JSONObject calculate(String text) throws JSONException {
        ArchiCalc.Measure result=ArchiCalc.measure(figures(text));
        return new JSONObject().put("metric",ArchiCalc.number(result.metric)+" "+result.metricUnit())
            .put("imperial",result.dimensions==1?ArchiCalc.feetAndInches(result.feet()):ArchiCalc.number(result.feet())+" "+result.feetUnit());
    }

    // The files ARLU saved in Downloads/ARLU

    private static final String FOLDER="Download/"+App.NAME+"/";
    private JSONArray files() throws JSONException {
        JSONArray all=new JSONArray(); if(android.os.Build.VERSION.SDK_INT<29) return all;
        try(Cursor rows=context.getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,new String[]{"_id","_display_name","_size","date_modified"},"relative_path=?",new String[]{FOLDER},"date_modified DESC")) {
            while(rows!=null && rows.moveToNext()) all.put(new JSONObject().put("id",rows.getString(0)).put("name",rows.getString(1)).put("size",rows.getLong(2)).put("time",rows.getLong(3)*1000));
        }
        return all;
    }
    private Answer file(String id) throws IOException, Refused {
        if(android.os.Build.VERSION.SDK_INT<29 || !id.matches("\\d{1,18}")) throw new Refused(404,"Not found");
        String name,type; Uri at=ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI,Long.parseLong(id));
        try(Cursor row=context.getContentResolver().query(at,new String[]{"_display_name","mime_type"},"relative_path=?",new String[]{FOLDER},null)) {
            if(row==null || !row.moveToFirst()) throw new Refused(404,"It is no longer there");
            name=row.getString(0); type=row.getString(1);
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(); byte[] part=new byte[16384];
        try(InputStream in=context.getContentResolver().openInputStream(at)) { for(int count;(count=in.read(part))>0;) bytes.write(part,0,count); }
        return attached(name,type==null || !type.matches("[\\w.+/-]+")?"application/octet-stream":type,bytes.toByteArray());
    }
}
