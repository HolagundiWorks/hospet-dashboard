package local.dashboard;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.VolumeShaper;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.IOException;

/** Plays one music track at a time, on repeat. It belongs to the app, so it carries on between screens. */
final class AmbientPlayer {
    /** The tracks, in pairs: work, jazz, meditation. All are by Kevin MacLeod; see assets/Sounds-LICENSE.md. */
    enum Track {
        DREAMER("Work · Dreamer","Dreamer","music-dreamer.mp3"), FRETLESS("Work · Fretless","Fretless","music-fretless.mp3"),
        LOBBY("Jazz · Lobby Time","Lobby Time","music-lobby.mp3"), BOSSA("Jazz · Bossa","Bossa Antigua","music-bossa.mp3"),
        PIANO("Meditate · Piano","Meditation Impromptu 01","music-impromptu.mp3"),
        CALM("Meditate · Calm","Deliberate Thought","music-thought.mp3");
        final String title,piece,file;
        Track(String title,String piece,String file) { this.title=title; this.piece=piece; this.file=file; }
    }

    private static Track playing;
    private static MediaPlayer recording;
    private static AudioManager audio;
    private static AudioFocusRequest focus;
    private static Runnable listener;

    private AmbientPlayer() { }

    /** The track now playing, or null. */
    static Track playing() { return playing; }

    /** Turns the music down while ARLU is listening. */
    static void quiet(boolean on) { if(recording!=null) recording.setVolume(on?.12f:1,on?.12f:1); }

    /** Told when the music changes other than by a tap on its dial. */
    static void changed() { if(listener!=null) listener.run(); }

    /** Told when something else, such as a call or another player, stops the sound. */
    static void onStopped(Runnable changed) { listener=changed; }

    static void play(Context context,Track track) {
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
        playing=track;
        loop(context,track.file,attributes);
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
        // Start gently.
        VolumeShaper fade=player.createVolumeShaper(new VolumeShaper.Configuration.Builder()
            .setDuration(1500).setCurve(new float[]{0,1},new float[]{0,1}).build());
        player.start();
        fade.apply(VolumeShaper.Operation.PLAY);
        recording=player;
    }

    static void stop() {
        if(recording!=null) { recording.release(); recording=null; }
        if(audio!=null && focus!=null) audio.abandonAudioFocusRequest(focus);
        focus=null; playing=null;
    }
}
