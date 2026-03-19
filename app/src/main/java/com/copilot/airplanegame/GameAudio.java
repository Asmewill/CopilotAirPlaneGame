package com.copilot.airplanegame;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.ToneGenerator;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 负责管理游戏内短音效。
 * 这里改用 MediaPlayer 播放器池，优先保证在更多设备上稳定出声。
 */
public final class GameAudio {

    private static final int ENEMY_HIT_POOL_SIZE = 3;

    private final Context appContext;
    private final AudioAttributes audioAttributes;
    private final List<MediaPlayer> enemyHitPlayers = new ArrayList<>();

    @Nullable
    private MediaPlayer playerCrashPlayer;

    @Nullable
    private ToneGenerator toneGenerator;

    private int enemyHitCursor;

    public GameAudio(Context context) {
        appContext = context.getApplicationContext();
        audioAttributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        ensurePlayers();
    }

    public void onResume() {
        ensurePlayers();
    }

    public void onPause() {
        for (MediaPlayer mediaPlayer : enemyHitPlayers) {
            pauseAndReset(mediaPlayer);
        }
        pauseAndReset(playerCrashPlayer);
    }

    public void playEnemyHit() {
        ensurePlayers();
        MediaPlayer mediaPlayer = obtainEnemyHitPlayer();
        if (mediaPlayer == null) {
            playFallbackHitTone();
            return;
        }
        restart(mediaPlayer, 0.85f);
    }

    public void playPlayerCrash() {
        ensurePlayers();
        if (playerCrashPlayer == null) {
            playFallbackCrashTone();
            return;
        }
        restart(playerCrashPlayer, 1.0f);
    }

    public void release() {
        for (MediaPlayer mediaPlayer : enemyHitPlayers) {
            mediaPlayer.release();
        }
        enemyHitPlayers.clear();

        if (playerCrashPlayer != null) {
            playerCrashPlayer.release();
            playerCrashPlayer = null;
        }

        if (toneGenerator != null) {
            toneGenerator.release();
            toneGenerator = null;
        }

        enemyHitCursor = 0;
    }

    private void ensurePlayers() {
        if (!enemyHitPlayers.isEmpty() && playerCrashPlayer != null) {
            return;
        }

        if (enemyHitPlayers.isEmpty()) {
            for (int i = 0; i < ENEMY_HIT_POOL_SIZE; i++) {
                MediaPlayer mediaPlayer = createPlayer(R.raw.sfx_enemy_hit);
                if (mediaPlayer != null) {
                    enemyHitPlayers.add(mediaPlayer);
                }
            }
        }

        if (playerCrashPlayer == null) {
            playerCrashPlayer = createPlayer(R.raw.sfx_player_crash);
        }
    }

    @Nullable
    private MediaPlayer createPlayer(int resId) {
        MediaPlayer mediaPlayer = MediaPlayer.create(appContext, resId, audioAttributes, 0);
        if (mediaPlayer != null) {
            mediaPlayer.setLooping(false);
            mediaPlayer.setOnCompletionListener(mp -> mp.seekTo(0));
        }
        return mediaPlayer;
    }

    @Nullable
    private MediaPlayer obtainEnemyHitPlayer() {
        if (enemyHitPlayers.isEmpty()) {
            return null;
        }

        for (MediaPlayer mediaPlayer : enemyHitPlayers) {
            if (!mediaPlayer.isPlaying()) {
                return mediaPlayer;
            }
        }

        MediaPlayer mediaPlayer = enemyHitPlayers.get(enemyHitCursor);
        enemyHitCursor = (enemyHitCursor + 1) % enemyHitPlayers.size();
        return mediaPlayer;
    }

    private void restart(@Nullable MediaPlayer mediaPlayer, float volume) {
        if (mediaPlayer == null) {
            return;
        }

        try {
            mediaPlayer.setVolume(volume, volume);
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.seekTo(0);
            } else {
                mediaPlayer.seekTo(0);
                mediaPlayer.start();
            }
        } catch (IllegalStateException ignored) {
            if (mediaPlayer == playerCrashPlayer) {
                playFallbackCrashTone();
            } else {
                playFallbackHitTone();
            }
        }
    }

    private void pauseAndReset(@Nullable MediaPlayer mediaPlayer) {
        if (mediaPlayer == null) {
            return;
        }

        try {
            if (mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
            }
            mediaPlayer.seekTo(0);
        } catch (IllegalStateException ignored) {
            // 播放器已无效时忽略，后续 release/onResume 会重新整理资源。
        }
    }

    private void playFallbackHitTone() {
        ToneGenerator generator = ensureToneGenerator();
        if (generator != null) {
            generator.startTone(ToneGenerator.TONE_PROP_BEEP2, 70);
        }
    }

    private void playFallbackCrashTone() {
        ToneGenerator generator = ensureToneGenerator();
        if (generator != null) {
            generator.startTone(ToneGenerator.TONE_CDMA_ABBR_INTERCEPT, 180);
        }
    }

    @Nullable
    private ToneGenerator ensureToneGenerator() {
        if (toneGenerator != null) {
            return toneGenerator;
        }

        try {
            toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, 85);
        } catch (RuntimeException ignored) {
            toneGenerator = null;
        }
        return toneGenerator;
    }
}

