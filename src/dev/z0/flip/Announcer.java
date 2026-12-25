package dev.z0.flip;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import android.util.Log;
import android.widget.Toast;
import java.util.ArrayDeque;
import java.util.Locale;

public final class Announcer extends Service {
    static final String REPLAY = "dev.z0.flip.REPLAY";
    static final String FLIP = "dev.z0.flip.FLIP";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextToSpeech voice;
    private MediaPlayer sound, tumble;
    private boolean ready;
    private boolean landed;
    private boolean speak;
    private boolean spoken;
    private final ArrayDeque<Intent> pending = new ArrayDeque<>();
    private int sequence;
    private int current;
    private int lastId;
    private String word;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        lastId = id;
        pending.add(intent);
        if (current == 0) playNext();
        return START_NOT_STICKY;
    }

    private void playNext() {
        Intent intent = pending.remove();
        int id = ++sequence;
        current = id;
        boolean replay = REPLAY.equals(intent.getAction());
        boolean widget = FLIP.equals(intent.getAction());
        int result = widget ? Draw.pick(intent.getIntExtra("sides", 1)) : intent.getIntExtra("result", 0);
        int other = intent.getIntExtra("other", 0);
        word = Draw.spoken(result, other);
        landed = false;
        spoken = false;

        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("speech", "Spoken results",
                NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "speech")
                .setSmallIcon(R.drawable.sun).setContentTitle(word)
                .setOnlyAlertOnce(true).build());
        if (!replay) Draw.save(this, result, other, intent.getBooleanExtra("gameRoll", false));
        ResultReceiver started = intent.getParcelableExtra("started");
        if (started != null) {
            Bundle data = new Bundle();
            data.putParcelable("landing", new ResultReceiver(handler) {
                @Override protected void onReceiveResult(int code, Bundle extras) {
                    land(id);
                }
            });
            started.send(result, data);
        }
        // Widget taps have no animation. Keep a timeout in case the activity closes mid-toss.
        handler.postDelayed(() -> land(id), replay ? 0 : widget ? 400 : 2400);

        if (!replay && Draw.prefs(this).getBoolean("effects", true)) {
            boolean dice = result >= 2;
            if (dice && tumble == null) tumble = MediaPlayer.create(this, R.raw.tumble);
            if (!dice && sound == null) sound = MediaPlayer.create(this, R.raw.flick);
            MediaPlayer effect = dice ? tumble : sound;
            if (effect != null) {
                effect.setVolume(.45f, .45f);
                effect.seekTo(0);
                effect.start();
            }
        }
        speak = widget || Draw.prefs(this).getBoolean("speech", true);
        if (!speak) return;

        if (voice == null) {
            voice = new TextToSpeech(this, status -> handler.post(() -> {
                if (status != TextToSpeech.SUCCESS || voice == null) return;
                if (voice.setLanguage(Locale.ENGLISH) < 0) return;
                voice.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    public void onStart(String token) { Log.d("Flip", "Speech started " + token); }
                    public void onDone(String token) { handler.post(() -> finish(Integer.parseInt(token))); }
                    public void onError(String token) { handler.post(() -> fallback(Integer.parseInt(token))); }
                });
                ready = true;
                speakWhenReady();
            }));
        }
        handler.postDelayed(() -> fallback(id), 5500);
    }

    private void land(int id) {
        if (current != id || landed) return;
        landed = true;
        if (speak) speakWhenReady();
        else finish(id);
    }

    private void speakWhenReady() {
        if (!ready || !landed || spoken) return;
        spoken = true;
        if (voice.speak(word, TextToSpeech.QUEUE_FLUSH, null, String.valueOf(current)) == TextToSpeech.ERROR)
            fallback(current);
    }

    private void fallback(int id) {
        if (current != id) return;
        Toast.makeText(this, word, Toast.LENGTH_SHORT).show();
        finish(id);
    }

    private void finish(int id) {
        if (current != id) return;
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(() -> {
            if (pending.isEmpty()) {
                current = 0;
                stopSelfResult(lastId);
            } else {
                playNext();
            }
        }, 320);
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (voice != null) voice.shutdown();
        if (sound != null) sound.release();
        if (tumble != null) tumble.release();
        super.onDestroy();
    }
}
