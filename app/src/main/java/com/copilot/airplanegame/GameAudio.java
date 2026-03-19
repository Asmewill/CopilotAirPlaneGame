package com.copilot.airplanegame;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import androidx.annotation.Nullable;

/**
 * 负责管理游戏内短音效。
 * 使用 SoundPool 可以在高频事件下快速触发击中与坠毁音效。
 */
public final class GameAudio {

    private final Context appContext;

    @Nullable
    private SoundPool soundPool;

    private int enemyHitSoundId;
    private int playerCrashSoundId;
    private int pendingLoadCount;
    private boolean soundsLoaded;

    public GameAudio(Context context) {
        appContext = context.getApplicationContext();
        ensureLoaded();
    }

    public void onResume() {
        ensureLoaded();
        if (soundPool != null) {
            soundPool.autoResume();
        }
    }

    public void onPause() {
        if (soundPool != null) {
            soundPool.autoPause();
        }
    }

    public void playEnemyHit() {
        if (soundPool != null && soundsLoaded && enemyHitSoundId != 0) {
            soundPool.play(enemyHitSoundId, 0.72f, 0.72f, 1, 0, 1.08f);
        }
    }

    public void playPlayerCrash() {
        if (soundPool != null && soundsLoaded && playerCrashSoundId != 0) {
            soundPool.play(playerCrashSoundId, 0.95f, 0.95f, 1, 0, 0.92f);
        }
    }

    public void release() {
        if (soundPool != null) {
            soundPool.release();
            soundPool = null;
        }
        enemyHitSoundId = 0;
        playerCrashSoundId = 0;
        pendingLoadCount = 0;
        soundsLoaded = false;
    }

    private void ensureLoaded() {
        if (soundPool != null) {
            return;
        }

        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        soundPool = new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(audioAttributes)
                .build();

        soundsLoaded = false;
        pendingLoadCount = 2;
        soundPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
            if (status == 0) {
                pendingLoadCount = Math.max(0, pendingLoadCount - 1);
                soundsLoaded = pendingLoadCount == 0;
            }
        });

        enemyHitSoundId = soundPool.load(appContext, R.raw.sfx_enemy_hit, 1);
        playerCrashSoundId = soundPool.load(appContext, R.raw.sfx_player_crash, 1);
    }
}

