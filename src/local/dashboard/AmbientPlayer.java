package local.dashboard;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.media.VolumeShaper;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.IOException;

/** Plays one ambient sound at a time. It belongs to the app, so it carries on between screens. */
final class AmbientPlayer {
    private static AmbientSynth.Mode playing;
    private static Thread thread;
    private static MediaPlayer recording;
    private static AudioManager audio;
    private static AudioFocusRequest focus;
    private static Runnable listener;

    private AmbientPlayer() { }

    /** The sound now playing, or null. */
    static AmbientSynth.Mode playing() { return playing; }

    /** Told when something else, such as a call or another player, stops the sound. */
    static void onStopped(Runnable changed) { listener=changed; }

    static void play(Context context,AmbientSynth.Mode mode) {
        stop();
        AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        audio=(AudioManager)context.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(change->{
                // Short interruptions that only need us quieter are ducked by Android itself.
                if(change==AudioManager.AUDIOFOCUS_LOSS || change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    stop(); if(listener!=null) listener.run();
                }
            },new Handler(Looper.getMainLooper())).build();
        if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
        playing=mode;
        if(mode.file==null) generate(mode,attributes); else loop(context,mode.file,attributes);
    }

    private static void loop(Context context,String file,AudioAttributes attributes) {
        MediaPlayer player=new MediaPlayer();
        try(AssetFileDescriptor source=context.getAssets().openFd(file)) {
            player.setAudioAttributes(attributes);
            player.setDataSource(source.getFileDescriptor(),source.getStartOffset(),source.getLength());
            player.setLooping(true);
            player.prepare();
        } catch(IOException error) {
            Log.w("AmbientPlayer","Could not open "+file,error);
            player.release(); stop(); return;
        }
        // The same gentle start as the generated sounds.
        VolumeShaper fade=player.createVolumeShaper(new VolumeShaper.Configuration.Builder()
            .setDuration(1500).setCurve(new float[]{0,1},new float[]{0,1}).build());
        player.start();
        fade.apply(VolumeShaper.Operation.PLAY);
        recording=player;
    }

    private static void generate(AmbientSynth.Mode mode,AudioAttributes attributes) {
        AudioFormat format=new AudioFormat.Builder().setSampleRate(AmbientSynth.RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build();
        int size=Math.max(AudioTrack.getMinBufferSize(AmbientSynth.RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT),
            AmbientSynth.RATE);
        AudioTrack track=new AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
            .setBufferSizeInBytes(size).build();
        AmbientSynth synth=new AmbientSynth(mode,System.nanoTime());
        thread=new Thread(()->{
            short[] chunk=new short[AmbientSynth.RATE/10];
            track.play();
            while(!Thread.currentThread().isInterrupted()) {
                synth.fill(chunk);
                if(track.write(chunk,0,chunk.length)<0) break;
            }
            track.pause(); track.flush(); track.release();
        },"ambient");
        thread.start();
    }

    static void stop() {
        if(thread!=null) { thread.interrupt(); thread=null; }
        if(recording!=null) { recording.release(); recording=null; }
        if(audio!=null && focus!=null) audio.abandonAudioFocusRequest(focus);
        focus=null; playing=null;
    }
}
