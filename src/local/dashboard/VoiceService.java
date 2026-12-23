package local.dashboard;

import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

/**
 * Runs the listening in a process of its own, so that a crash in the speech library cannot take the home screen down,
 * and its memory goes when ARLU leaves the screen.
 */
public final class VoiceService extends Service {
    private static final int LISTEN=1, FINISH=2;
    private static final int LISTENING=10, HEARING=11, HEARD=12, FAILED=13;

    private VoiceEngine engine;
    private Messenger client;
    private int turn;

    private final Messenger inbox=new Messenger(new Handler(Looper.getMainLooper(),message->{
        if(message.what==LISTEN) {
            client=message.replyTo; turn=message.arg2;
            engine.listen(VoiceEngine.Mode.values()[message.arg1]);
        } else if(message.what==FINISH) engine.finish();
        return true;
    }));

    @Override public void onCreate() {
        super.onCreate();
        engine=new VoiceEngine(this,new VoiceEngine.Listener() {
            @Override public void listening() { tell(LISTENING,null); }
            @Override public void hearing(String words) { tell(HEARING,words); }
            @Override public void heard(String words,VoiceCommand command) {
                // The command crosses over as plain words and is read again there.
                Bundle data=new Bundle(); data.putString("words",words);
                if(command!=null) { data.putString("act",command.act.name()); data.putString("text",command.text); }
                send(HEARD,data);
            }
            @Override public void failed(String reason) { tell(FAILED,reason); }
        });
        // Reading the voice files takes a few seconds, so that is done before the button is pressed. The microphone stays off.
        new Thread(()->{
            try { VoiceEngine.model(this); }
            catch(java.io.IOException | RuntimeException | LinkageError later) { android.util.Log.w("Voice","Voice files not ready",later); }
        },"voice-files").start();
    }
    @Override public IBinder onBind(Intent intent) { return inbox.getBinder(); }
    @Override public boolean onUnbind(Intent intent) { engine.listen(VoiceEngine.Mode.OFF); return false; }
    @Override public void onDestroy() { engine.close(); super.onDestroy(); }

    private void tell(int what,String words) { Bundle data=new Bundle(); data.putString("words",words); send(what,data); }
    private void send(int what,Bundle data) {
        if(client==null) return;
        Message message=Message.obtain(null,what,turn,0); message.setData(data);
        try { client.send(message); } catch(RemoteException gone) { engine.listen(VoiceEngine.Mode.OFF); }
    }

    /** The other end, in the launcher's process; it has the engine's own methods. */
    static final class Client implements ServiceConnection {
        private final Context context;
        private final VoiceEngine.Listener listener;
        private final Messenger inbox;
        private Messenger service;
        private boolean bound;
        private VoiceEngine.Mode mode=VoiceEngine.Mode.OFF;
        /** Counts the calls to `listen`, so that news from before the last one is dropped. */
        private int turn;

        Client(Context context,VoiceEngine.Listener listener) {
            this.context=context; this.listener=listener;
            inbox=new Messenger(new Handler(Looper.getMainLooper(),message->{ if(message.arg1==turn) receive(message); return true; }));
        }

        VoiceEngine.Mode mode() { return mode; }

        void listen(VoiceEngine.Mode wanted) {
            if(wanted==VoiceEngine.Mode.OFF && mode==VoiceEngine.Mode.OFF) return;
            mode=wanted; turn++;
            if(!bound) prepare();
            else if(service!=null) send(LISTEN,mode.ordinal());
        }
        /** Starts the other process, so that the next `listen` begins at once. */
        void prepare() {
            if(!bound) bound=context.bindService(new Intent(context,VoiceService.class),this,Context.BIND_AUTO_CREATE|Context.BIND_INCLUDE_CAPABILITIES);
        }
        void finish() {
            if(service!=null) { send(FINISH,0); return; }
            // Done was tapped before the other process was ready, so nothing has been said.
            if(mode==VoiceEngine.Mode.OFF) return;
            mode=VoiceEngine.Mode.OFF; turn++; listener.heard("",null);
        }

        /** Ends the other process's work; the next `listen` starts it again. */
        void close() {
            mode=VoiceEngine.Mode.OFF; turn++; service=null;
            if(bound) { bound=false; context.unbindService(this); }
        }

        private void send(int what,int value) {
            Message message=Message.obtain(null,what,value,turn); message.replyTo=inbox;
            try { service.send(message); } catch(RemoteException gone) { onServiceDisconnected(null); }
        }

        private void receive(Message message) {
            Bundle data=message.getData();
            String words=data.getString("words");
            switch(message.what) {
                case LISTENING: listener.listening(); break;
                case HEARING: listener.hearing(words); break;
                case HEARD:
                    mode=VoiceEngine.Mode.OFF;
                    String act=data.getString("act");
                    listener.heard(words,act==null?null:VoiceCommand.of(VoiceCommand.Act.valueOf(act),data.getString("text")));
                    break;
                case FAILED: mode=VoiceEngine.Mode.OFF; listener.failed(words); break;
            }
        }

        @Override public void onServiceConnected(ComponentName name,IBinder binder) {
            if(!bound) return;
            service=new Messenger(binder);
            if(mode!=VoiceEngine.Mode.OFF) send(LISTEN,mode.ordinal());
        }

        /** The other process crashed. Android starts it again; what was being said is lost. */
        @Override public void onServiceDisconnected(ComponentName name) {
            service=null;
            if(mode==VoiceEngine.Mode.OFF) return;
            mode=VoiceEngine.Mode.OFF; turn++;
            listener.failed("Listening stopped. Please try again.");
        }
    }
}
