package com.copilot.airplanegame;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class GameView extends View {

    private static final long FIRE_INTERVAL_MS = 180L;
    private static final long BASE_SPAWN_INTERVAL_MS = 760L;
    private static final long EXPLOSION_DURATION_MS = 260L;
    private static final long ENEMY_HIT_EFFECT_MS = 110L;
    private static final long PLAYER_CRASH_DURATION_MS = 820L;
    private static final long[] PLAYER_CRASH_BLAST_DELAYS_MS = {0L, 120L, 240L, 360L, 520L};

    private final Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint overlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint buttonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint buttonTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackPlayerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackEnemyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackBulletPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint explosionCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint explosionRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint explosionFlashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint enemyFlashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF player = new RectF();
    private final RectF restartButton = new RectF();

    private final List<Bullet> bullets = new ArrayList<>();
    private final List<Enemy> enemies = new ArrayList<>();
    private final List<Explosion> explosions = new ArrayList<>();
    private final Random random = new Random();

    private Drawable backgroundDrawable;
    private Drawable playerDrawable;
    private Drawable enemyDrawable;
    private Drawable bulletDrawable;

    private GameAudio gameAudio;

    private float playerWidth;
    private float playerHeight;
    private float bulletWidth;
    private float bulletHeight;
    private float enemyWidth;
    private float enemyHeight;
    private float bulletSpeed;

    private boolean initialized;
    private boolean draggingPlayer;
    private boolean viewActive = true;

    private float dragOffsetX;

    private int score;
    private int level;
    private int nextPlayerCrashBlastIndex;

    private long crashElapsedMs;
    private long lastFrameTime;
    private long lastFireTime;
    private long lastSpawnTime;
    private long spawnIntervalMs = BASE_SPAWN_INTERVAL_MS;

    private PlayerState playerState = PlayerState.ALIVE;

    public GameView(Context context) {
        super(context);
        init();
    }

    public GameView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public GameView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setFocusable(true);
        setClickable(true);

        hudPaint.setColor(Color.WHITE);
        hudPaint.setTextSize(dp(20f));

        hintPaint.setColor(Color.WHITE);
        hintPaint.setTextSize(dp(30f));

        overlayPaint.setColor(0x9A000000);

        buttonPaint.setColor(Color.parseColor("#2E7D32"));

        buttonTextPaint.setColor(Color.WHITE);
        buttonTextPaint.setTextSize(dp(18f));

        fallbackPlayerPaint.setColor(Color.parseColor("#4FC3F7"));
        fallbackEnemyPaint.setColor(Color.parseColor("#EF5350"));
        fallbackBulletPaint.setColor(Color.parseColor("#FFE082"));

        explosionCorePaint.setStyle(Paint.Style.FILL);
        explosionFlashPaint.setStyle(Paint.Style.FILL);
        explosionRingPaint.setStyle(Paint.Style.STROKE);
        explosionRingPaint.setStrokeWidth(dp(2.5f));
        enemyFlashPaint.setStyle(Paint.Style.FILL);

        loadSprites();
        updateScaledSizes();
        gameAudio = new GameAudio(getContext());
    }

    private void loadSprites() {
        backgroundDrawable = AppCompatResources.getDrawable(getContext(), R.drawable.bg_game_sky);
        playerDrawable = AppCompatResources.getDrawable(getContext(), R.drawable.sprite_plane_player);
        enemyDrawable = AppCompatResources.getDrawable(getContext(), R.drawable.sprite_plane_enemy);
        bulletDrawable = AppCompatResources.getDrawable(getContext(), R.drawable.sprite_bullet);
    }

    private void updateScaledSizes() {
        float density = getResources().getDisplayMetrics().density;
        playerWidth = 72f * density;
        playerHeight = 78f * density;
        bulletWidth = 7f * density;
        bulletHeight = 22f * density;
        enemyWidth = 62f * density;
        enemyHeight = 58f * density;
        bulletSpeed = 20f * density;
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        resetGame();
    }

    private void resetGame() {
        bullets.clear();
        enemies.clear();
        explosions.clear();

        draggingPlayer = false;
        playerState = PlayerState.ALIVE;
        crashElapsedMs = 0L;
        nextPlayerCrashBlastIndex = 0;

        score = 0;
        level = 1;
        spawnIntervalMs = BASE_SPAWN_INTERVAL_MS;

        float startX = (getWidth() - playerWidth) / 2f;
        float startY = getHeight() - playerHeight - dp(24f);
        player.set(startX, startY, startX + playerWidth, startY + playerHeight);

        float buttonWidth = Math.min(getWidth() * 0.56f, dp(220f));
        float buttonHeight = dp(48f);
        float buttonLeft = (getWidth() - buttonWidth) / 2f;
        float buttonTop = getHeight() / 2f + dp(42f);
        restartButton.set(buttonLeft, buttonTop, buttonLeft + buttonWidth, buttonTop + buttonHeight);

        long now = System.currentTimeMillis();
        lastFrameTime = now;
        lastFireTime = now;
        lastSpawnTime = now;

        initialized = true;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        if (!initialized) {
            return;
        }

        drawBackground(canvas);

        long now = System.currentTimeMillis();
        if (viewActive) {
            update(now);
        } else {
            lastFrameTime = now;
        }

        drawEnemies(canvas);
        drawExplosions(canvas);
        drawBullets(canvas);
        drawPlayer(canvas);
        drawHud(canvas);

        if (playerState == PlayerState.GAME_OVER) {
            drawGameOverPanel(canvas);
        }

        if (viewActive && (playerState != PlayerState.GAME_OVER || !explosions.isEmpty())) {
            postInvalidateOnAnimation();
        }
    }

    private void update(long now) {
        float delta = Math.min((now - lastFrameTime) / 16.67f, 2.5f);
        long deltaMs = Math.min(now - lastFrameTime, 48L);
        lastFrameTime = now;

        if (playerState == PlayerState.ALIVE && now - lastFireTime >= FIRE_INTERVAL_MS) {
            fireBullet();
            lastFireTime = now;
        }

        if (playerState == PlayerState.ALIVE && now - lastSpawnTime >= spawnIntervalMs) {
            spawnEnemy();
            lastSpawnTime = now;
        }

        if (playerState == PlayerState.ALIVE) {
            updateBullets(delta);
            updateEnemies(delta, deltaMs);
            handleCollisions();
        } else if (playerState == PlayerState.CRASHING) {
            updatePlayerCrash(deltaMs);
        }

        updateExplosions(deltaMs);
    }

    private void fireBullet() {
        float centerX = player.centerX();
        float bulletLeft = centerX - bulletWidth / 2f;
        RectF bulletRect = new RectF(
                bulletLeft,
                player.top - bulletHeight,
                bulletLeft + bulletWidth,
                player.top
        );
        bullets.add(new Bullet(bulletRect, bulletSpeed));
    }

    private void spawnEnemy() {
        float maxX = Math.max(getWidth() - enemyWidth, 1f);
        float left = random.nextFloat() * maxX;
        RectF enemyRect = new RectF(left, -enemyHeight, left + enemyWidth, 0f);

        float speed = dp(5.8f) + (level - 1) * dp(0.55f) + random.nextFloat() * dp(1.2f);
        enemies.add(new Enemy(enemyRect, speed));
    }

    private void updateBullets(float delta) {
        Iterator<Bullet> iterator = bullets.iterator();
        while (iterator.hasNext()) {
            Bullet bullet = iterator.next();
            bullet.bounds.offset(0f, -bullet.speedY * delta);
            if (bullet.bounds.bottom < 0f) {
                iterator.remove();
            }
        }
    }

    private void updateEnemies(float delta, long deltaMs) {
        Iterator<Enemy> iterator = enemies.iterator();
        while (iterator.hasNext()) {
            Enemy enemy = iterator.next();

            if (enemy.hit) {
                enemy.hitElapsedMs += deltaMs;
                if (enemy.hitElapsedMs >= ENEMY_HIT_EFFECT_MS) {
                    iterator.remove();
                }
                continue;
            }

            enemy.bounds.offset(0f, enemy.speedY * delta);

            if (RectF.intersects(enemy.bounds, player)) {
                startPlayerCrash(enemy);
                return;
            }

            if (enemy.bounds.top > getHeight()) {
                iterator.remove();
            }
        }
    }

    private void handleCollisions() {
        int destroyed = 0;
        for (int i = bullets.size() - 1; i >= 0; i--) {
            Bullet bullet = bullets.get(i);
            for (int j = enemies.size() - 1; j >= 0; j--) {
                Enemy enemy = enemies.get(j);
                if (enemy.hit) {
                    continue;
                }
                if (RectF.intersects(bullet.bounds, enemy.bounds)) {
                    bullets.remove(i);
                    enemy.hit = true;
                    enemy.hitElapsedMs = 0L;
                    score += 10;
                    destroyed++;

                    // 先显示一帧短促的闪白与抖动，再由更新逻辑延迟移除敌机。
                    createEnemyExplosion(enemy.bounds);
                    break;
                }
            }
        }

        if (destroyed > 0) {
            updateDifficulty();
            gameAudio.playEnemyHit();
        }
    }

    private void startPlayerCrash(Enemy enemy) {
        if (playerState != PlayerState.ALIVE) {
            return;
        }

        playerState = PlayerState.CRASHING;
        draggingPlayer = false;
        crashElapsedMs = 0L;
        nextPlayerCrashBlastIndex = 0;

        bullets.clear();
        enemies.clear();

        createEnemyExplosion(enemy.bounds);
        gameAudio.playPlayerCrash();
        spawnPendingPlayerCrashBursts();
    }

    private void updatePlayerCrash(long deltaMs) {
        crashElapsedMs += deltaMs;
        spawnPendingPlayerCrashBursts();

        if (crashElapsedMs >= PLAYER_CRASH_DURATION_MS) {
            playerState = PlayerState.GAME_OVER;
        }
    }

    private void spawnPendingPlayerCrashBursts() {
        while (nextPlayerCrashBlastIndex < PLAYER_CRASH_BLAST_DELAYS_MS.length
                && crashElapsedMs >= PLAYER_CRASH_BLAST_DELAYS_MS[nextPlayerCrashBlastIndex]) {
            float spreadX = (random.nextFloat() - 0.5f) * player.width() * 0.75f;
            float spreadY = (random.nextFloat() - 0.5f) * player.height() * 0.65f;
            float scale = 1.1f + nextPlayerCrashBlastIndex * 0.18f;
            createPlayerExplosion(player.centerX() + spreadX, player.centerY() + spreadY, scale);
            nextPlayerCrashBlastIndex++;
        }
    }

    private void updateExplosions(long deltaMs) {
        Iterator<Explosion> iterator = explosions.iterator();
        while (iterator.hasNext()) {
            Explosion explosion = iterator.next();
            explosion.elapsedMs += deltaMs;
            if (explosion.elapsedMs >= explosion.durationMs) {
                iterator.remove();
            }
        }
    }

    private void createEnemyExplosion(RectF bounds) {
        float maxRadius = Math.max(bounds.width(), bounds.height()) * 0.72f;
        explosions.add(new Explosion(
                bounds.centerX(),
                bounds.centerY(),
                dp(8f),
                maxRadius,
                EXPLOSION_DURATION_MS,
                Color.rgb(255, 214, 64),
                Color.rgb(255, 112, 67),
                Color.rgb(255, 245, 157)
        ));
    }

    private void createPlayerExplosion(float centerX, float centerY, float scale) {
        explosions.add(new Explosion(
                centerX,
                centerY,
                dp(10f) * scale,
                dp(34f) * scale,
                EXPLOSION_DURATION_MS + 140L,
                Color.rgb(255, 171, 64),
                Color.rgb(244, 67, 54),
                Color.rgb(255, 241, 118)
        ));
    }

    private void updateDifficulty() {
        level = 1 + score / 100;
        spawnIntervalMs = Math.max(220L, BASE_SPAWN_INTERVAL_MS - (long) (level - 1) * 36L);
    }

    private void drawBackground(Canvas canvas) {
        if (backgroundDrawable != null) {
            backgroundDrawable.setBounds(0, 0, getWidth(), getHeight());
            backgroundDrawable.draw(canvas);
            return;
        }
        canvas.drawColor(Color.parseColor("#0D1B2A"));
    }

    private void drawPlayer(Canvas canvas) {
        if (playerState == PlayerState.GAME_OVER) {
            return;
        }

        int alpha = 255;
        if (playerState == PlayerState.CRASHING) {
            boolean visible = crashElapsedMs < 140L || (crashElapsedMs / 65L) % 2L == 0L;
            if (!visible) {
                return;
            }
            float progress = Math.min(1f, crashElapsedMs / (float) PLAYER_CRASH_DURATION_MS);
            alpha = (int) (255 * (1f - progress * 0.75f));
        }

        drawSprite(canvas, playerDrawable, player, fallbackPlayerPaint, alpha);
    }

    private void drawBullets(Canvas canvas) {
        for (Bullet bullet : bullets) {
            drawSprite(canvas, bulletDrawable, bullet.bounds, fallbackBulletPaint, 255);
        }
    }

    private void drawEnemies(Canvas canvas) {
        for (Enemy enemy : enemies) {
            RectF drawBounds = enemy.getRenderBounds(dp(6f));
            drawSprite(canvas, enemyDrawable, drawBounds, fallbackEnemyPaint, 255);

            if (enemy.hit) {
                float progress = enemy.hitElapsedMs / (float) ENEMY_HIT_EFFECT_MS;
                int flashAlpha = (int) (180 * (1f - Math.min(1f, progress)));
                enemyFlashPaint.setColor(Color.argb(flashAlpha, 255, 255, 255));
                canvas.drawRoundRect(drawBounds, dp(14f), dp(14f), enemyFlashPaint);
            }
        }
    }

    private void drawExplosions(Canvas canvas) {
        for (Explosion explosion : explosions) {
            float progress = explosion.getProgress();
            int alpha = (int) (190 * (1f - progress));

            explosionCorePaint.setColor(withAlpha(explosion.coreColor, alpha));
            explosionRingPaint.setColor(withAlpha(explosion.ringColor, Math.min(255, alpha + 30)));
            explosionFlashPaint.setColor(withAlpha(explosion.flashColor, Math.min(255, alpha + 40)));

            float coreRadius = explosion.startRadius + (explosion.endRadius - explosion.startRadius) * progress;
            float ringRadius = coreRadius * 1.35f;

            canvas.drawCircle(explosion.centerX, explosion.centerY, coreRadius, explosionCorePaint);
            canvas.drawCircle(explosion.centerX, explosion.centerY, ringRadius, explosionRingPaint);
            canvas.drawCircle(explosion.centerX, explosion.centerY, coreRadius * 0.45f, explosionFlashPaint);
        }
    }

    private int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private void drawSprite(Canvas canvas, @Nullable Drawable drawable, RectF rect, Paint fallbackPaint, int alpha) {
        if (drawable != null) {
            drawable.setBounds((int) rect.left, (int) rect.top, (int) rect.right, (int) rect.bottom);
            drawable.setAlpha(alpha);
            drawable.draw(canvas);
            drawable.setAlpha(255);
        } else {
            int originalAlpha = fallbackPaint.getAlpha();
            fallbackPaint.setAlpha(alpha);
            canvas.drawRoundRect(rect, dp(8f), dp(8f), fallbackPaint);
            fallbackPaint.setAlpha(originalAlpha);
        }
    }

    private void drawHud(Canvas canvas) {
        String scoreText = getResources().getString(R.string.score_format, score);
        String levelText = getResources().getString(R.string.level_format, level);

        canvas.drawText(scoreText, dp(14f), dp(34f), hudPaint);
        canvas.drawText(levelText, dp(14f), dp(58f), hudPaint);
    }

    private void drawGameOverPanel(Canvas canvas) {
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), overlayPaint);

        String title = getResources().getString(R.string.game_over_title);
        String finalScore = getResources().getString(R.string.final_score_format, score);
        String restartLabel = getResources().getString(R.string.restart_label);
        String restartHint = getResources().getString(R.string.restart_hint);

        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;

        float titleWidth = hintPaint.measureText(title);
        float scoreWidth = hudPaint.measureText(finalScore);
        canvas.drawText(title, centerX - titleWidth / 2f, centerY - dp(36f), hintPaint);
        canvas.drawText(finalScore, centerX - scoreWidth / 2f, centerY - dp(8f), hudPaint);

        canvas.drawRoundRect(restartButton, dp(12f), dp(12f), buttonPaint);

        float buttonTextWidth = buttonTextPaint.measureText(restartLabel);
        float buttonTextY = restartButton.centerY() - (buttonTextPaint.descent() + buttonTextPaint.ascent()) / 2f;
        canvas.drawText(restartLabel, restartButton.centerX() - buttonTextWidth / 2f, buttonTextY, buttonTextPaint);

        float hintWidth = hudPaint.measureText(restartHint);
        canvas.drawText(restartHint, centerX - hintWidth / 2f, restartButton.bottom + dp(26f), hudPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!initialized) {
            return true;
        }

        float x = event.getX();

        if (playerState == PlayerState.GAME_OVER) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && restartButton.contains(x, event.getY())) {
                resetGame();
            }
            return true;
        }

        if (playerState != PlayerState.ALIVE) {
            return true;
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                performClick();
                draggingPlayer = true;
                dragOffsetX = player.contains(x, event.getY()) ? x - player.left : playerWidth / 2f;
                updatePlayerX(x - dragOffsetX);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (draggingPlayer) {
                    updatePlayerX(x - dragOffsetX);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                draggingPlayer = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void updatePlayerX(float left) {
        float clampedLeft = Math.max(0f, Math.min(left, getWidth() - playerWidth));
        player.offsetTo(clampedLeft, player.top);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    public void onHostResume() {
        viewActive = true;
        long now = System.currentTimeMillis();
        lastFrameTime = now;
        lastFireTime = now;
        lastSpawnTime = now;
        gameAudio.onResume();
        if (initialized) {
            invalidate();
        }
    }

    public void onHostPause() {
        viewActive = false;
        draggingPlayer = false;
        gameAudio.onPause();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        gameAudio.release();
    }

    private enum PlayerState {
        ALIVE,
        CRASHING,
        GAME_OVER
    }

    private static final class Bullet {
        final RectF bounds;
        final float speedY;

        Bullet(RectF bounds, float speedY) {
            this.bounds = bounds;
            this.speedY = speedY;
        }
    }

    private static final class Enemy {
        final RectF bounds;
        final float speedY;

        boolean hit;
        long hitElapsedMs;

        Enemy(RectF bounds, float speedY) {
            this.bounds = bounds;
            this.speedY = speedY;
        }

        RectF getRenderBounds(float maxShakeOffset) {
            if (!hit) {
                return new RectF(bounds);
            }

            float progress = Math.min(1f, hitElapsedMs / (float) ENEMY_HIT_EFFECT_MS);
            float shakeOffset = (float) (Math.sin(hitElapsedMs * 0.42f) * maxShakeOffset * (1f - progress));
            RectF drawBounds = new RectF(bounds);
            drawBounds.offset(shakeOffset, 0f);
            return drawBounds;
        }
    }

    private static final class Explosion {
        final float centerX;
        final float centerY;
        final float startRadius;
        final float endRadius;
        final long durationMs;
        final int coreColor;
        final int ringColor;
        final int flashColor;

        long elapsedMs;

        Explosion(float centerX, float centerY, float startRadius, float endRadius,
                  long durationMs, int coreColor, int ringColor, int flashColor) {
            this.centerX = centerX;
            this.centerY = centerY;
            this.startRadius = startRadius;
            this.endRadius = endRadius;
            this.durationMs = durationMs;
            this.coreColor = coreColor;
            this.ringColor = ringColor;
            this.flashColor = flashColor;
        }

        float getProgress() {
            return Math.min(1f, elapsedMs / (float) durationMs);
        }
    }
}
