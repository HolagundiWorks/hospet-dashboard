package local.dashboard;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.AssetManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/**
 * Listens through the microphone and turns speech into words on the phone itself; no sound is stored or sent.
 * One worker thread owns the microphone and the recognisers, and holds the microphone only while there is a mode.
 */
final class VoiceEngine {
    enum Mode {
        OFF,
        /** One sentence, read as a command. */
        COMMAND
    }

    /** Called on the main thread. */
    interface Listener {
        /** The voice files are ready and the microphone is open. */
        void listening();
        /** The words so far, which may still change. */
        void hearing(String words);
        /** The end of what was said: empty if nothing was. */
        void heard(String words,VoiceCommand command);
        void failed(String reason);
    }

    static final int RATE=16000;
    private static final int CHUNK=RATE/10;
    private static final String MODEL="vosk-model-small-en-in-0.4";
    // Tenths of a second: silence before giving up, and before the end of a dictation.
    private static final int PATIENCE=70;
    private static Model model;

    private final Context context;
    private final Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Object change=new Object();
    private Thread worker;
    private Mode mode=Mode.OFF;
    private boolean closed;
    /** Counts the calls to `listen`, so that a result from before the last one is dropped. */
    private int turn;

    VoiceEngine(Context context,Listener listener) { this.context=context.getApplicationContext(); this.listener=listener; }

    /** Changes what is listened for, from the start. */
    void listen(Mode wanted) {
        synchronized(change) {
            if(closed || wanted==Mode.OFF && mode==Mode.OFF) return;
            mode=wanted; turn++;
            if(worker==null) { worker=new Thread(this::work,"voice"); worker.start(); }
            change.notifyAll();
        }
    }

    Mode mode() { synchronized(change) { return mode; } }


    void close() { synchronized(change) { closed=true; mode=Mode.OFF; turn++; change.notifyAll(); } }

    private void tell(int from,Runnable news) {
        main.post(()->{ synchronized(change) { if(closed || from!=turn) return; } news.run(); });
    }

    private void work() {
        Session session=null;
        AudioRecord microphone=null;
        int current=0;
        try {
            while(true) {
                int now;
                synchronized(change) {
                    if(mode==Mode.OFF && !closed) {
                        if(session!=null) { session.close(); session=null; }
                        if(microphone!=null) { microphone.release(); microphone=null; }
                        change.wait();
                        continue;
                    }
                    if(closed) return;
                    now=turn;
                }
                try {
                    if(session==null || now!=current) {
                        if(session!=null) session.close();
                        session=null; current=now;
                        session=new Session(model(context),now);
                        if(microphone==null) microphone=open();
                        tell(now,listener::listening);
                    }
                    short[] sound=new short[CHUNK];
                    int count=microphone.read(sound,0,CHUNK);
                    if(count<0) throw new IOException("Microphone error "+count);
                    session.hear(sound,count);
                } catch(IOException | JSONException | RuntimeException | LinkageError error) {
                    Log.w("Voice","Stopped listening",error);
                    if(session!=null) session.close();
                    session=null;
                    synchronized(change) { if(turn==now) mode=Mode.OFF; }
                    tell(now,()->listener.failed("The microphone or voice files are not available"));
                }
            }
        } catch(InterruptedException stopped) {
            // Only leaves the thread.
        } finally {
            if(session!=null) session.close();
            if(microphone!=null) microphone.release();
        }
    }

    @SuppressLint("MissingPermission")
    private static AudioRecord open() throws IOException {
        int least=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        // Two seconds, so that a slow moment does not lose speech.
        // The plain microphone: on the Galaxy M11 the one meant for voice recognition is about twelve times quieter.
        AudioRecord record=new AudioRecord(MediaRecorder.AudioSource.MIC,RATE,AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,Math.max(least,RATE*4));
        if(record.getState()!=AudioRecord.STATE_INITIALIZED) { record.release(); throw new IOException("No microphone"); }
        record.startRecording();
        if(record.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) { record.release(); throw new IOException("The microphone is in use"); }
        return record;
    }

    /** The voice files, copied out of the app the first time because the recogniser reads them as plain files. */
    static synchronized Model model(Context context) throws IOException {
        if(model==null) {
            LibVosk.setLogLevel(LogLevel.WARNINGS);
            File home=new File(context.getNoBackupFilesDir(),MODEL);
            if(!home.isDirectory()) {
                File part=new File(context.getNoBackupFilesDir(),MODEL+".part");
                copy(context.getAssets(),"voice-model",part);
                if(!part.renameTo(home)) throw new IOException("Could not store the voice files");
            }
            model=new Model(home.getPath());
        }
        return model;
    }

    private static void copy(AssetManager assets,String from,File to) throws IOException {
        String[] inside=assets.list(from);
        if(inside!=null && inside.length>0) {
            if(!to.isDirectory() && !to.mkdirs()) throw new IOException("Could not make "+to);
            for(String name:inside) copy(assets,from+"/"+name,new File(to,name));
            return;
        }
        try(InputStream in=assets.open(from); OutputStream out=new FileOutputStream(to)) {
            byte[] part=new byte[65536];
            for(int count;(count=in.read(part))>0;) out.write(part,0,count);
        }
    }

    /** One turn of listening. Runs on the worker thread only. */
    final class Session {
        private final Model model;
        private final int turn;
        private Recognizer recognizer;
        private int quiet;
        // The sentence so far, to go over again if it makes no sense as free speech.
        private final ByteArrayOutputStream sentence=new ByteArrayOutputStream();

        Session(Model model,int turn) throws IOException {
            this.model=model; this.turn=turn;
            recognizer=new Recognizer(model,RATE);
            recognizer.setWords(true);
            // A pause for thought in the middle of a sentence should not end it.
            recognizer.setEndpointerDelays(5,.9f,30);
        }

        void close() { if(recognizer!=null) { recognizer.close(); recognizer=null; } }

        void hear(short[] sound,int count) throws IOException, JSONException {
            if(recognizer==null || count==0) return;
            keep(sound,count);
            boolean ended=recognizer.acceptWaveForm(sound,count);
            String result=ended?recognizer.getResult():recognizer.getPartialResult();
            String words=text(result,ended?"text":"partial");
            quiet=words.isEmpty()?quiet+1:0;
            if(ended && !words.isEmpty()) answer(words);
            else if(quiet>=PATIENCE) answer("");
            else if(!words.isEmpty()) { String shown=VoiceCommand.clean(words); tell(turn,()->listener.hearing(shown)); }
        }

        private void answer(String words) throws IOException, JSONException {
            VoiceCommand command=null;
            if(!words.isEmpty()) {
                command=VoiceCommand.parse(words);
                if(command==null) command=again();
            }
            close();
            synchronized(change) { if(VoiceEngine.this.turn==turn) VoiceEngine.this.mode=Mode.OFF; }
            VoiceCommand found=command;
            String said=VoiceCommand.clean(words);
            tell(turn,()->listener.heard(said,found));
        }

        /** Hears the same sound once more, this time expecting only commands. */
        private VoiceCommand again() throws IOException, JSONException {
            // Single words, not whole phrases: with the long list of phrases the library crashed about once in 25 times.
            try(Recognizer strict=new Recognizer(model,RATE,grammar(VoiceCommand.vocabulary()))) {
                strict.setWords(true);
                byte[] sound=sentence.toByteArray();
                strict.setEndpointerDelays(10,10,60);
                for(int from=0;from<sound.length;from+=CHUNK*2) {
                    byte[] piece=java.util.Arrays.copyOfRange(sound,from,Math.min(sound.length,from+CHUNK*2));
                    strict.acceptWaveForm(piece,piece.length);
                }
                JSONArray heard=new JSONObject(strict.getFinalResult()).optJSONArray("result");
                if(heard==null) return null;
                // An unknown word, or a doubtful one, means that something else was said there.
                StringBuilder known=new StringBuilder();
                for(int i=0;i<heard.length();i++) {
                    JSONObject word=heard.getJSONObject(i);
                    if(word.getString("word").equals("[unk]") || word.optDouble("conf",1)<.4) return null;
                    known.append(known.length()==0?"":" ").append(word.getString("word"));
                }
                return VoiceCommand.parse(known.toString());
            }
        }

        private void keep(short[] sound,int count) {
            ByteBuffer bytes=ByteBuffer.allocate(count*2).order(ByteOrder.LITTLE_ENDIAN);
            bytes.asShortBuffer().put(sound,0,count);
            sentence.write(bytes.array(),0,count*2);
        }

    }

    private static String grammar(List<String> phrases) { return new JSONArray(phrases).put("[unk]").toString(); }
    private static String text(String json,String key) throws JSONException { return new JSONObject(json).optString(key).trim(); }
}
