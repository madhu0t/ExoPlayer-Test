package com.exotest.app;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

/**
 * A bare test bench for Google's ExoPlayer (AndroidX Media3):
 * open an audio file, then change speed and pitch separately with
 * ExoPlayer's own setPlaybackParameters(speed, pitch).
 */
public class MainActivity extends Activity {
    private static final int PICK_AUDIO = 1001;
    private static final int SPEED_MIN = 30, SPEED_MAX = 200;   // percent

    private ExoPlayer player;
    private TextView songTxt, timeTxt, speedTxt, pitchTxt;
    private SeekBar posBar, speedBar, pitchBar;
    private Button playBtn, loopBtn;
    private int speedPct = 100, semis = 0;
    private boolean dragging = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { updatePosition(); handler.postDelayed(this, 200); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        player = new ExoPlayer.Builder(this).build();
        player.addListener(new Player.Listener() {
            @Override public void onIsPlayingChanged(boolean isPlaying) {
                playBtn.setText(isPlaying ? "Pause" : "Play");
            }
            @Override public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) playBtn.setText("Play");
            }
        });
        buildUi();
        handler.post(tick);
    }

    // ---------- UI (built in code, no layout files) ----------
    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private TextView label(String text, float sizeSp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(0, dp(14), 0, dp(4));
        return t;
    }

    private Button button(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout row(View... views) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (View v : views) r.addView(v, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));

        root.addView(label("ExoPlayer Test", 26, true));
        TextView sub = label("Google's Media3 ExoPlayer: speed and pitch, changed separately.", 14, false);
        sub.setPadding(0, 0, 0, dp(10));
        root.addView(sub);

        root.addView(button("Open audio file", v -> pickAudio()));

        songTxt = label("No file loaded", 18, true);
        root.addView(songTxt);

        posBar = new SeekBar(this);
        posBar.setMax(1000);
        posBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) timeTxt.setText(fmt(durationMs() * p / 1000) + " / " + fmt(durationMs()));
            }
            @Override public void onStartTrackingTouch(SeekBar s) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                dragging = false;
                if (durationMs() > 0) player.seekTo(durationMs() * s.getProgress() / 1000);
            }
        });
        root.addView(posBar);
        timeTxt = new TextView(this);
        timeTxt.setGravity(Gravity.END);
        timeTxt.setText("0:00 / 0:00");
        root.addView(timeTxt);

        playBtn = button("Play", v -> {
            if (player.isPlaying()) player.pause();
            else {
                if (player.getPlaybackState() == Player.STATE_ENDED) player.seekTo(0);
                player.play();
            }
        });
        Button back = button("−5 s", v -> player.seekTo(Math.max(0, player.getCurrentPosition() - 5000)));
        Button fwd = button("+5 s", v -> player.seekTo(player.getCurrentPosition() + 5000));
        root.addView(row(back, playBtn, fwd));
        loopBtn = button("Repeat: off", v -> {
            boolean on = player.getRepeatMode() != Player.REPEAT_MODE_ONE;
            player.setRepeatMode(on ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
            loopBtn.setText(on ? "Repeat: on" : "Repeat: off");
        });
        root.addView(loopBtn);

        // speed
        speedTxt = label("", 18, true);
        root.addView(speedTxt);
        speedBar = new SeekBar(this);
        speedBar.setMax(SPEED_MAX - SPEED_MIN);
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) { if (fromUser) setSpeed(p + SPEED_MIN); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        root.addView(speedBar);
        root.addView(row(
                button("−5%", v -> setSpeed(speedPct - 5)),
                button("−1%", v -> setSpeed(speedPct - 1)),
                button("+1%", v -> setSpeed(speedPct + 1)),
                button("+5%", v -> setSpeed(speedPct + 5)),
                button("100%", v -> setSpeed(100))));

        // pitch
        pitchTxt = label("", 18, true);
        root.addView(pitchTxt);
        pitchBar = new SeekBar(this);
        pitchBar.setMax(24);
        pitchBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) { if (fromUser) setSemis(p - 12); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        root.addView(pitchBar);
        root.addView(row(
                button("♭ −1", v -> setSemis(semis - 1)),
                button("♯ +1", v -> setSemis(semis + 1)),
                button("0", v -> setSemis(0))));

        TextView note = label("Speed changes keep the pitch; key changes keep the speed. "
                + "Compare the same song here and in Audio Deck at the same settings.", 13, false);
        root.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        refreshLabels();
    }

    // ---------- playback ----------
    private void pickAudio() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        try { startActivityForResult(i, PICK_AUDIO); } catch (Exception ignored) { }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_AUDIO || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        songTxt.setText(displayName(uri));
        player.setMediaItem(MediaItem.fromUri(uri));
        player.prepare();
        applyParams();
        player.play();
    }

    private void setSpeed(int pct) {
        speedPct = Math.max(SPEED_MIN, Math.min(SPEED_MAX, pct));
        applyParams();
    }

    private void setSemis(int s) {
        semis = Math.max(-12, Math.min(12, s));
        applyParams();
    }

    private void applyParams() {
        float speed = speedPct / 100f;
        float pitch = (float) Math.pow(2.0, semis / 12.0);
        player.setPlaybackParameters(new PlaybackParameters(speed, pitch));
        refreshLabels();
    }

    private void refreshLabels() {
        speedTxt.setText("Speed: " + speedPct + "%");
        pitchTxt.setText("Key: " + (semis > 0 ? "+" : "") + semis + " semitones");
        speedBar.setProgress(speedPct - SPEED_MIN);
        pitchBar.setProgress(semis + 12);
    }

    private long durationMs() {
        long d = player.getDuration();
        return d == C.TIME_UNSET || d < 0 ? 0 : d;
    }

    private void updatePosition() {
        if (player == null || dragging) return;
        long d = durationMs(), p = player.getCurrentPosition();
        posBar.setProgress(d > 0 ? (int) (p * 1000 / d) : 0);
        timeTxt.setText(fmt(p) + " / " + fmt(d));
    }

    private static String fmt(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + String.format(java.util.Locale.US, "%02d", s % 60);
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null) return n.replaceFirst("\\.[^.]+$", "");
            }
        } catch (Exception ignored) { }
        return "Audio file";
    }

    // Back sends the app to the background so music keeps playing.
    @Override
    public void onBackPressed() { moveTaskToBack(true); }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(tick);
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }
}
