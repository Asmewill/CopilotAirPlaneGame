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

    private final Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint overlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint buttonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint buttonTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackPlayerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackEnemyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackBulletPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF player = new RectF();
    private final RectF restartButton = new RectF();

    private final List<Entity> bullets = new ArrayList<>();
    private final List<Entity> enemies = new ArrayList<>();
    private final Random random = new Random();

    private Drawable backgroundDrawable;
    private Drawable playerDrawable;
    private Drawable enemyDrawable;
    private Drawable bulletDrawable;

    private float playerWidth;
    private float playerHeight;
    private float bulletWidth;
    private float bulletHeight;
    private float enemyWidth;
    private float enemyHeight;
    private float bulletSpeed;

    private boolean initialized;
    private boolean gameOver;
    private boolean draggingPlayer;

    private float dragOffsetX;

    private int score;
    private int level;

    private long lastFrameTime;
    private long lastFireTime;
    private long lastSpawnTime;
    private long spawnIntervalMs = BASE_SPAWN_INTERVAL_MS;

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

        loadSprites();
        updateScaledSizes();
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

        gameOver = false;
        draggingPlayer = false;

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
        if (!gameOver) {
            update(now);
        }

        drawEnemies(canvas);
        drawBullets(canvas);
        drawPlayer(canvas);
        drawHud(canvas);

        if (gameOver) {
            drawGameOverPanel(canvas);
        } else {
            postInvalidateOnAnimation();
        }
    }

    private void update(long now) {
        float delta = Math.min((now - lastFrameTime) / 16.67f, 2.5f);
        lastFrameTime = now;

        if (now - lastFireTime >= FIRE_INTERVAL_MS) {
            fireBullet();
            lastFireTime = now;
        }

        if (now - lastSpawnTime >= spawnIntervalMs) {
            spawnEnemy();
            lastSpawnTime = now;
        }

        updateBullets(delta);
        updateEnemies(delta);
        handleCollisions();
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
        bullets.add(new Entity(bulletRect, bulletSpeed));
    }

    private void spawnEnemy() {
        float maxX = Math.max(getWidth() - enemyWidth, 1f);
        float left = random.nextFloat() * maxX;
        RectF enemyRect = new RectF(left, -enemyHeight, left + enemyWidth, 0f);

        float speed = dp(5.8f) + (level - 1) * dp(0.55f) + random.nextFloat() * dp(1.2f);
        enemies.add(new Entity(enemyRect, speed));
    }

    private void updateBullets(float delta) {
        Iterator<Entity> iterator = bullets.iterator();
        while (iterator.hasNext()) {
            Entity bullet = iterator.next();
            bullet.bounds.offset(0f, -bullet.speedY * delta);
            if (bullet.bounds.bottom < 0f) {
                iterator.remove();
            }
        }
    }

    private void updateEnemies(float delta) {
        Iterator<Entity> iterator = enemies.iterator();
        while (iterator.hasNext()) {
            Entity enemy = iterator.next();
            enemy.bounds.offset(0f, enemy.speedY * delta);

            if (RectF.intersects(enemy.bounds, player)) {
                gameOver = true;
                draggingPlayer = false;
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
            Entity bullet = bullets.get(i);
            for (int j = enemies.size() - 1; j >= 0; j--) {
                Entity enemy = enemies.get(j);
                if (RectF.intersects(bullet.bounds, enemy.bounds)) {
                    bullets.remove(i);
                    enemies.remove(j);
                    score += 10;
                    destroyed++;
                    break;
                }
            }
        }

        if (destroyed > 0) {
            updateDifficulty();
        }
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
        drawSprite(canvas, playerDrawable, player, fallbackPlayerPaint);
    }

    private void drawBullets(Canvas canvas) {
        for (Entity bullet : bullets) {
            drawSprite(canvas, bulletDrawable, bullet.bounds, fallbackBulletPaint);
        }
    }

    private void drawEnemies(Canvas canvas) {
        for (Entity enemy : enemies) {
            drawSprite(canvas, enemyDrawable, enemy.bounds, fallbackEnemyPaint);
        }
    }

    private void drawSprite(Canvas canvas, @Nullable Drawable drawable, RectF rect, Paint fallbackPaint) {
        if (drawable != null) {
            drawable.setBounds((int) rect.left, (int) rect.top, (int) rect.right, (int) rect.bottom);
            drawable.draw(canvas);
        } else {
            canvas.drawRoundRect(rect, dp(8f), dp(8f), fallbackPaint);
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

        if (gameOver) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && restartButton.contains(x, event.getY())) {
                resetGame();
            }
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

    private static final class Entity {
        final RectF bounds;
        final float speedY;

        Entity(RectF bounds, float speedY) {
            this.bounds = bounds;
            this.speedY = speedY;
        }
    }
}
