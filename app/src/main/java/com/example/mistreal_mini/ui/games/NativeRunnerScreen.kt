package com.example.mistreal_mini.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mistreal_mini.ui.games.components.GameAdStrip
import kotlin.random.Random

/**
 * The app's first genuinely native game — no WebView, no third-party site.
 * A real run-and-gun: a virtual joystick for free horizontal movement
 * (works mid-air too), a dedicated jump button, a dedicated fire button
 * (auto-angles upward when fired mid-air, letting aerial enemies above be
 * hit without a second aim control), destructible cover (some obstacles
 * break after a couple of hits, some are solid and never do), an Air
 * Strike power-up that clears the screen, and difficulty/enemy variety
 * that scales with distance — same adventure skin (shifting sky, weather,
 * story beats) as before. Controls mirror Airforce Assault's existing
 * joystick+fire-button language elsewhere in this app.
 *
 * Frame loop mirrors MarketScreen's TickerRibbon (withFrameNanos + delta
 * time), the one other continuous-animation precedent in this codebase.
 */
private const val GRAVITY = 2600f
private const val JUMP_VELOCITY = -1150f
private const val BASE_SCROLL_SPEED = 260f
private const val MAX_SCROLL_SPEED = 620f
private const val OBSTACLE_MIN_GAP = 320f
private const val OBSTACLE_MAX_GAP = 620f
private const val ENEMY_MIN_GAP_FLOOR = 420f
private const val ENEMY_MAX_GAP_FLOOR = 900f
private const val POWERUP_MIN_GAP = 2600f
private const val POWERUP_MAX_GAP = 4200f
private const val PLAYER_MAX_SPEED = 320f
private const val PLAYER_BULLET_SPEED = 900f
private const val ENEMY_BULLET_SPEED = 480f
// Shared "ground band" height: jumping above this clears both obstacles'
// own height AND any grazing ground-level bullet -- one physical rule for
// both dodges, not two separate mechanics bolted together.
private const val BULLET_HEIGHT = 70f
private const val AERIAL_ENEMY_HEIGHT = 220f
private const val AERIAL_UNLOCK_DISTANCE = 1200f
private const val PLAYER_AIRBORNE_AIM_THRESHOLD = 10f
private const val PLAYER_UP_SHOT_VY = 620f
private const val AERIAL_BULLET_DESCENT_VY = -260f
private const val MAX_HEALTH = 3
private const val INVULNERABLE_MS = 800f
private const val ENEMY_FIRE_RANGE_FRACTION = 0.65f
// Negative = upward, same sign convention as JUMP_VELOCITY -- a shorter hop than the player's own jump.
private const val ENEMY_DODGE_JUMP_VELOCITY = -620f
private const val ENEMY_DODGE_TRIGGER_DISTANCE = 140f
private const val ENEMY_DODGE_CHANCE = 0.55f
private const val FLANKER_UNLOCK_DISTANCE = 1800f
private const val FLANKER_SPEED = 180f
private const val FLANKER_SPAWN_CHANCE = 0.22f

private data class Obstacle(
    var x: Float, val width: Float, val height: Float,
    var health: Int = 1, val isSolid: Boolean = false
)
private data class Collectible(var x: Float, var collected: Boolean = false)
private enum class PowerUpType { AIRSTRIKE }
private data class PowerUp(var x: Float, val type: PowerUpType, var collected: Boolean = false)
private data class Enemy(
    var x: Float, val width: Float = 46f, val height: Float = 70f,
    var hasFired: Boolean = false, var alive: Boolean = true,
    val isAerial: Boolean = false,
    // Ground enemies only: a short reactive hop away from an incoming
    // player bullet, same jump physics as the player (heightAboveGround +
    // velocity under GRAVITY) -- a simple dodge, not real pathing AI.
    var heightAboveGround: Float = 0f,
    var dodgeVelocity: Float = 0f,
    var hasDodged: Boolean = false,
    // Flankers spawn behind the player (off the left edge, screen-space)
    // and close in under their own velocity instead of riding the world
    // scroll like every other enemy -- "something coming from the back."
    val isFlanker: Boolean = false,
    var flankerVx: Float = 0f
)
// heightAboveGround/vy let a bullet travel on a diagonal (player's upward
// shots, aerial enemies' downward ones) instead of a fixed horizontal band.
private data class Bullet(var x: Float, var heightAboveGround: Float, var vy: Float = 0f, var active: Boolean = true)

private data class StoryBeat(val distance: Float, val text: String)

private val STORY_BEATS = listOf(
    StoryBeat(0f, "You leave the last village behind, pack light and road long."),
    StoryBeat(400f, "The path bends into the Whispering Pines."),
    StoryBeat(900f, "Mist rises off the trail — something moved between the trees."),
    StoryBeat(1200f, "The jungle closes in, thick and loud. Keep your eyes up — things come from above here."),
    StoryBeat(1800f, "A storm breaks over the canopy."),
    StoryBeat(2400f, "Night falls over the ridge; the air turns cold and clear."),
    StoryBeat(3200f, "Old stones mark a road older than the kingdom."),
    StoryBeat(4200f, "A distant bell tolls, carried on the wind."),
    StoryBeat(5200f, "The map ends here. The road doesn't."),
    StoryBeat(6500f, "Still walking. Still further than anyone's mapped."),
)

// Distance-indexed world tiers — sky colors AND ground/weather treatment
// shift together so "jungle," "storm," "night" etc. read as real places,
// not just a palette swap. isJungle tints the ground; hasRain draws falling
// streaks; matches the story beats above roughly, not frame-exact.
private data class WorldTier(val sky: Pair<Color, Color>, val ground: Color, val isJungle: Boolean, val hasRain: Boolean)
private val WORLD_TIERS = listOf(
    WorldTier(Color(0xFF8FD3F4) to Color(0xFFFBE8A6), Color(0xFF3E2723), isJungle = false, hasRain = false), // dawn village
    WorldTier(Color(0xFF6FA8DC) to Color(0xFF2E4057), Color(0xFF3E2723), isJungle = false, hasRain = false), // pine shade
    WorldTier(Color(0xFF4F7942) to Color(0xFF1B3B1F), Color(0xFF2E4A1E), isJungle = true, hasRain = false), // jungle
    WorldTier(Color(0xFF546E7A) to Color(0xFF263238), Color(0xFF2E4A1E), isJungle = true, hasRain = true), // storm over canopy
    WorldTier(Color(0xFF1A1A2E) to Color(0xFF0F0F1A), Color(0xFF3E2723), isJungle = false, hasRain = false), // clear night
    WorldTier(Color(0xFFE8734A) to Color(0xFF2E2E3A), Color(0xFF3E2723), isJungle = false, hasRain = false), // ridge sunset
    WorldTier(Color(0xFF1A1A2E) to Color(0xFF0F0F1A), Color(0xFF1A1A1A), isJungle = false, hasRain = false), // old road at night
)

private enum class RunState { READY, PLAYING, OVER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeRunnerScreen(
    title: String,
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit = {}
) {
    var runState by remember { mutableStateOf(RunState.READY) }
    var distance by remember { mutableFloatStateOf(0f) }
    var collectiblesCount by remember { mutableIntStateOf(0) }
    var bestDistance by remember { mutableFloatStateOf(0f) }
    var health by remember { mutableIntStateOf(MAX_HEALTH) }
    var invulnerableMs by remember { mutableFloatStateOf(0f) }
    var airstrikeFlashMs by remember { mutableFloatStateOf(0f) }

    var playerX by remember { mutableFloatStateOf(140f) }
    var playerHeightAboveGround by remember { mutableFloatStateOf(0f) }
    var playerVelocity by remember { mutableFloatStateOf(0f) }
    var fireFlashMs by remember { mutableFloatStateOf(0f) }
    var runCyclePhase by remember { mutableFloatStateOf(0f) }
    // Grounded-only -- a real crouch, not just "standing near cover":
    // shrinks the player's own hit height so ground-level fire that would
    // otherwise hit a standing player passes over them, on top of the
    // existing obstacle-cover absorption that already happens regardless.
    var isCrouching by remember { mutableStateOf(false) }

    // Joystick knob offset from its track's center, clamped to trackRadius —
    // drives playerX's velocity each frame, same "spring back to center on
    // release" feel as a real virtual joystick.
    var joystickOffsetX by remember { mutableFloatStateOf(0f) }

    val obstacles = remember { mutableStateListOf<Obstacle>() }
    val collectibles = remember { mutableStateListOf<Collectible>() }
    val powerUps = remember { mutableStateListOf<PowerUp>() }
    val enemies = remember { mutableStateListOf<Enemy>() }
    val playerBullets = remember { mutableStateListOf<Bullet>() }
    val enemyBullets = remember { mutableStateListOf<Bullet>() }
    var nextObstacleSpawnGap by remember { mutableFloatStateOf(0f) }
    var nextEnemySpawnGap by remember { mutableFloatStateOf(900f) }
    var nextFlankerSpawnGap by remember { mutableFloatStateOf(1800f) }
    var nextPowerUpSpawnGap by remember { mutableFloatStateOf(POWERUP_MIN_GAP) }

    var storyBannerText by remember { mutableStateOf<String?>(STORY_BEATS.first().text) }
    var storyBannerUntilMs by remember { mutableFloatStateOf(3500f) }
    var nextBeatIndex by remember { mutableIntStateOf(1) }

    fun reset() {
        distance = 0f
        collectiblesCount = 0
        health = MAX_HEALTH
        invulnerableMs = 0f
        airstrikeFlashMs = 0f
        playerX = 140f
        playerHeightAboveGround = 0f
        playerVelocity = 0f
        fireFlashMs = 0f
        obstacles.clear()
        collectibles.clear()
        powerUps.clear()
        enemies.clear()
        playerBullets.clear()
        enemyBullets.clear()
        nextObstacleSpawnGap = 900f
        nextEnemySpawnGap = 900f
        nextFlankerSpawnGap = 1800f
        nextPowerUpSpawnGap = POWERUP_MIN_GAP
        nextBeatIndex = 1
        storyBannerText = STORY_BEATS.first().text
        storyBannerUntilMs = 3500f
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") } }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(runState) {
                        // Only start/retry taps here -- jump/fire are their
                        // own dedicated buttons below, not a whole-screen tap.
                        if (runState != RunState.PLAYING) {
                            detectTapGestures(onTap = {
                                if (runState == RunState.OVER) reset()
                                runState = RunState.PLAYING
                            })
                        }
                    }
            ) {
                val groundFraction = 0.74f
                val playerWidthPx = 36f
                val playerHeightPx = 64f
                val density = androidx.compose.ui.platform.LocalDensity.current
                val canvasWidthPx = with(density) { maxWidth.toPx() }
                val spawnXPx = canvasWidthPx + 120f
                val playerMinX = 16f
                val playerMaxX = canvasWidthPx * 0.42f
                val joystickTrackRadiusPx = with(density) { 40.dp.toPx() }

                LaunchedEffect(runState) {
                    if (runState != RunState.PLAYING) return@LaunchedEffect
                    var lastFrameNanos = 0L
                    while (runState == RunState.PLAYING) {
                        val frameNanos = withFrameNanos { it }
                        if (lastFrameNanos != 0L) {
                            val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceAtMost(0.05f)

                            // Player physics — horizontal (joystick) + vertical (jump).
                            val speedFraction = (joystickOffsetX / joystickTrackRadiusPx).coerceIn(-1f, 1f)
                            playerX = (playerX + speedFraction * PLAYER_MAX_SPEED * dt).coerceIn(playerMinX, playerMaxX)
                            val isMoving = kotlin.math.abs(speedFraction) > 0.05f
                            if (isMoving) runCyclePhase += dt * 8f

                            playerVelocity += GRAVITY * dt
                            playerHeightAboveGround = (playerHeightAboveGround - playerVelocity * dt).coerceAtLeast(0f)
                            if (playerHeightAboveGround <= 0f) playerVelocity = 0f

                            if (fireFlashMs > 0f) fireFlashMs -= dt * 1000f
                            if (invulnerableMs > 0f) invulnerableMs -= dt * 1000f
                            if (airstrikeFlashMs > 0f) airstrikeFlashMs -= dt * 1000f

                            // The world no longer advances on its own at all —
                            // pushing the joystick forward (right) is what
                            // moves you forward, same stick that steers
                            // left/right; centered or pulled back, the world
                            // genuinely stops, not just eases off. Ceiling
                            // still climbs with distance so the game still
                            // gets harder/faster the further you've actually
                            // chosen to go, never because it's dragging you.
                            val forwardFraction = speedFraction.coerceAtLeast(0f)
                            val scrollSpeed = forwardFraction * (BASE_SCROLL_SPEED + distance * 0.04f).coerceAtMost(MAX_SCROLL_SPEED)
                            distance += scrollSpeed * dt

                            STORY_BEATS.getOrNull(nextBeatIndex)?.let { beat ->
                                if (distance >= beat.distance) {
                                    storyBannerText = beat.text
                                    storyBannerUntilMs = 3500f
                                    nextBeatIndex++
                                }
                            }
                            if (storyBannerUntilMs > 0f) storyBannerUntilMs -= dt * 1000f
                            if (storyBannerUntilMs <= 0f) storyBannerText = null

                            // World scroll — the static scenery (obstacles,
                            // enemies, collectibles) moves; bullets have
                            // their own independent screen-space velocity
                            // instead, added separately below.
                            val dx = scrollSpeed * dt
                            for (o in obstacles) o.x -= dx
                            for (c in collectibles) c.x -= dx
                            for (p in powerUps) p.x -= dx
                            // Flankers chase under their own speed regardless
                            // of how fast the world is currently scrolling
                            // (that's what makes them "coming from behind"
                            // rather than just another thing drifting past)
                            // -- everything else still rides the world scroll.
                            for (e in enemies) {
                                if (e.isFlanker) e.x += e.flankerVx * dt else e.x -= dx
                            }
                            // Ground-enemy dodge: a short reactive hop away
                            // from an incoming player bullet, same jump
                            // physics as the player. Simple, not real pathing.
                            for (en in enemies) {
                                if (!en.alive || en.isAerial || en.hasDodged) continue
                                val incoming = playerBullets.any { b ->
                                    b.active && b.x < en.x && (en.x - b.x) < ENEMY_DODGE_TRIGGER_DISTANCE
                                }
                                if (incoming && Random.nextFloat() < ENEMY_DODGE_CHANCE) {
                                    en.dodgeVelocity = ENEMY_DODGE_JUMP_VELOCITY
                                    en.hasDodged = true
                                }
                            }
                            for (en in enemies) {
                                if (en.heightAboveGround > 0f || en.dodgeVelocity != 0f) {
                                    en.dodgeVelocity += GRAVITY * dt
                                    en.heightAboveGround = (en.heightAboveGround - en.dodgeVelocity * dt).coerceAtLeast(0f)
                                    if (en.heightAboveGround <= 0f) en.dodgeVelocity = 0f
                                }
                            }
                            obstacles.removeAll { it.x + it.width < 0f }
                            collectibles.removeAll { it.x < -40f }
                            powerUps.removeAll { it.x < -40f }
                            enemies.removeAll { (!it.isFlanker && it.x < -80f) || (it.isFlanker && it.x > canvasWidthPx + 60f) || !it.alive }

                            for (b in playerBullets) {
                                b.x += PLAYER_BULLET_SPEED * dt
                                b.heightAboveGround = (b.heightAboveGround + b.vy * dt).coerceAtLeast(0f)
                            }
                            for (b in enemyBullets) {
                                b.x -= ENEMY_BULLET_SPEED * dt
                                b.heightAboveGround = (b.heightAboveGround + b.vy * dt).coerceAtLeast(0f)
                            }
                            playerBullets.removeAll { !it.active || it.x > canvasWidthPx + 40f }
                            enemyBullets.removeAll { !it.active || it.x < -40f || it.heightAboveGround <= 0f && it.vy < 0f }

                            // Difficulty ramps with distance: obstacles stay
                            // on their original cadence, but enemy spacing
                            // tightens toward a floor instead of staying
                            // fixed, and power-ups stay rare throughout.
                            nextObstacleSpawnGap -= dx
                            if (nextObstacleSpawnGap <= 0f) {
                                val width = Random.nextInt(34, 56).toFloat()
                                val height = Random.nextInt(48, 96).toFloat()
                                // ~1 in 4 obstacles is solid cover that bullets
                                // can never break; the rest take 1-2 hits.
                                val isSolid = Random.nextFloat() < 0.25f
                                obstacles.add(Obstacle(x = spawnXPx, width = width, height = height, health = if (isSolid) 99 else Random.nextInt(1, 3), isSolid = isSolid))
                                if (Random.nextFloat() < 0.5f) {
                                    collectibles.add(Collectible(x = spawnXPx + Random.nextInt(-80, 80)))
                                }
                                nextObstacleSpawnGap = Random.nextInt(OBSTACLE_MIN_GAP.toInt(), OBSTACLE_MAX_GAP.toInt()).toFloat()
                            }
                            nextEnemySpawnGap -= dx
                            if (nextEnemySpawnGap <= 0f) {
                                // Gap shrinks toward a floor as distance grows
                                // -- more enemies the further you get, capped
                                // so it never becomes unfair/unbeatable.
                                val difficultyEase = (distance / 4000f).coerceIn(0f, 1f)
                                val minGap = (700f - difficultyEase * (700f - ENEMY_MIN_GAP_FLOOR))
                                val maxGap = (1400f - difficultyEase * (1400f - ENEMY_MAX_GAP_FLOOR))
                                val canBeAerial = distance >= AERIAL_UNLOCK_DISTANCE
                                enemies.add(Enemy(x = spawnXPx, isAerial = canBeAerial && Random.nextFloat() < 0.35f))
                                nextEnemySpawnGap = Random.nextInt(minGap.toInt(), maxGap.toInt().coerceAtLeast(minGap.toInt() + 1)).toFloat()
                            }
                            nextFlankerSpawnGap -= dx
                            if (nextFlankerSpawnGap <= 0f) {
                                if (distance >= FLANKER_UNLOCK_DISTANCE && Random.nextFloat() < FLANKER_SPAWN_CHANCE) {
                                    enemies.add(Enemy(x = -60f, isFlanker = true, flankerVx = FLANKER_SPEED))
                                }
                                nextFlankerSpawnGap = Random.nextInt(1400, 2600).toFloat()
                            }
                            nextPowerUpSpawnGap -= dx
                            if (nextPowerUpSpawnGap <= 0f) {
                                powerUps.add(PowerUp(x = spawnXPx, type = PowerUpType.AIRSTRIKE))
                                nextPowerUpSpawnGap = Random.nextInt(POWERUP_MIN_GAP.toInt(), POWERUP_MAX_GAP.toInt()).toFloat()
                            }

                            // Enemies fire once they've closed to within
                            // range — single shot each, not a repeating gun.
                            // Aerial ones fire a bullet that descends toward
                            // the ground; ground ones fire level.
                            for (en in enemies) {
                                if (en.alive && !en.isFlanker && !en.hasFired && en.x < canvasWidthPx * ENEMY_FIRE_RANGE_FRACTION) {
                                    en.hasFired = true
                                    val startHeight = if (en.isAerial) AERIAL_ENEMY_HEIGHT else BULLET_HEIGHT
                                    val vy = if (en.isAerial) AERIAL_BULLET_DESCENT_VY else 0f
                                    enemyBullets.add(Bullet(x = en.x, heightAboveGround = startHeight, vy = vy))
                                }
                            }

                            // Cover: any NON-solid obstacle a bullet reaches
                            // absorbs it (and takes a point of damage,
                            // breaking once health runs out) before it can
                            // continue -- the same obstacles you jump over
                            // double as cover from enemy fire. Solid
                            // obstacles block fire too but never take
                            // damage. Only ground-level bullets are blocked
                            // this way (aerial fire passes over cover).
                            for (b in enemyBullets) {
                                if (!b.active || b.heightAboveGround > BULLET_HEIGHT * 1.5f) continue
                                for (o in obstacles) {
                                    if (b.x in o.x..(o.x + o.width)) {
                                        b.active = false
                                        if (!o.isSolid) o.health -= 1
                                        break
                                    }
                                }
                            }
                            obstacles.removeAll { !it.isSolid && it.health <= 0 }

                            // Player bullet vs enemy (ground or aerial —
                            // vertical overlap is checked via each bullet's
                            // own heightAboveGround against the enemy's).
                            for (b in playerBullets) {
                                if (!b.active) continue
                                for (en in enemies) {
                                    if (!en.alive) continue
                                    // A dodging ground enemy's hit band moves
                                    // up with its hop -- that's the whole
                                    // point of the dodge actually working.
                                    val enemyBaseHeight = if (en.isAerial) AERIAL_ENEMY_HEIGHT else en.heightAboveGround
                                    val verticalHit = b.heightAboveGround in enemyBaseHeight..(enemyBaseHeight + en.height)
                                    if (verticalHit && b.x in en.x..(en.x + en.width)) {
                                        en.alive = false
                                        b.active = false
                                        break
                                    }
                                }
                            }
                            // Player bullet vs non-solid obstacle — same
                            // destructible-cover rule enemy fire already
                            // uses, just from the other direction.
                            for (b in playerBullets) {
                                if (!b.active || b.heightAboveGround > BULLET_HEIGHT * 1.5f) continue
                                for (o in obstacles) {
                                    if (b.x in o.x..(o.x + o.width)) {
                                        b.active = false
                                        if (!o.isSolid) o.health -= 1
                                        break
                                    }
                                }
                            }
                            obstacles.removeAll { !it.isSolid && it.health <= 0 }

                            // Player vs obstacle — costs a heart, not an
                            // instant game-over, now that there's a real
                            // health pool to fit a run-and-gun's feel.
                            if (invulnerableMs <= 0f) {
                                for (o in obstacles) {
                                    val overlapsX = playerX + playerWidthPx > o.x && playerX < o.x + o.width
                                    val verticalClear = playerHeightAboveGround >= o.height
                                    if (overlapsX && !verticalClear) {
                                        health -= 1
                                        invulnerableMs = INVULNERABLE_MS
                                        break
                                    }
                                }
                            }
                            // Player vs flanker — a direct melee hit once it
                            // closes the distance, not a ranged shot (it has
                            // no bullet direction of its own since it's
                            // approaching from the opposite side everything
                            // else does). Goes down after landing the hit,
                            // same "one real threat, then gone" shape as a
                            // thrown punch rather than a repeating gun.
                            if (invulnerableMs <= 0f) {
                                for (en in enemies) {
                                    if (!en.alive || !en.isFlanker) continue
                                    val overlapsX = playerX + playerWidthPx > en.x && playerX < en.x + en.width
                                    if (overlapsX) {
                                        health -= 1
                                        invulnerableMs = INVULNERABLE_MS
                                        en.alive = false
                                        break
                                    }
                                }
                            }
                            // Player vs enemy bullet — overlap against the
                            // bullet's OWN current height, not a fixed band,
                            // now that bullets can be airborne/descending.
                            // Crouching (grounded only) halves the exposed
                            // hit height -- a real reason to crouch behind
                            // cover, not just stand near it.
                            if (invulnerableMs <= 0f) {
                                val effectiveHeight = if (isCrouching && playerHeightAboveGround <= 0.5f) playerHeightPx * 0.5f else playerHeightPx
                                for (b in enemyBullets) {
                                    if (!b.active) continue
                                    val overlapsX = playerX + playerWidthPx > b.x && playerX < b.x + 10f
                                    val playerBodyTop = playerHeightAboveGround + effectiveHeight
                                    val verticalHit = b.heightAboveGround in playerHeightAboveGround..playerBodyTop
                                    if (overlapsX && verticalHit) {
                                        health -= 1
                                        invulnerableMs = INVULNERABLE_MS
                                        b.active = false
                                        break
                                    }
                                }
                            }
                            if (health <= 0) {
                                bestDistance = maxOf(bestDistance, distance)
                                runState = RunState.OVER
                            }

                            for (c in collectibles) {
                                if (!c.collected && playerX + playerWidthPx > c.x && playerX < c.x + 36f && playerHeightAboveGround < 90f) {
                                    c.collected = true
                                    collectiblesCount++
                                }
                            }
                            collectibles.removeAll { it.collected }

                            // Air Strike power-up — clears every enemy and
                            // enemy bullet currently on screen, not just a
                            // point bonus, plus a brief screen flash.
                            for (p in powerUps) {
                                if (!p.collected && playerX + playerWidthPx > p.x && playerX < p.x + 36f) {
                                    p.collected = true
                                    enemies.forEach { it.alive = false }
                                    enemyBullets.forEach { it.active = false }
                                    airstrikeFlashMs = 350f
                                }
                            }
                            powerUps.removeAll { it.collected }
                        }
                        lastFrameNanos = frameNanos
                    }
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRunnerScene(
                        distance = distance,
                        groundFraction = groundFraction,
                        playerX = playerX,
                        playerWidthPx = playerWidthPx,
                        playerHeightPx = playerHeightPx,
                        playerHeightAboveGround = playerHeightAboveGround,
                        runCyclePhase = runCyclePhase,
                        isCrouching = isCrouching && playerHeightAboveGround <= 0.5f,
                        isFiring = fireFlashMs > 0f,
                        isInvulnerable = invulnerableMs > 0f,
                        obstacles = obstacles,
                        collectibles = collectibles,
                        powerUps = powerUps,
                        enemies = enemies,
                        playerBullets = playerBullets,
                        enemyBullets = enemyBullets
                    )
                    if (airstrikeFlashMs > 0f) {
                        drawRect(color = Color.White.copy(alpha = (airstrikeFlashMs / 350f) * 0.6f), size = size)
                    }
                }

                storyBannerText?.let { text ->
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 16.dp, start = 24.dp, end = 24.dp)
                    ) {
                        Text(
                            text,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(MAX_HEALTH) { i ->
                            Icon(
                                if (i < health) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null,
                                tint = Color(0xFFEF5350)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("${distance.toInt()}m", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text("✦ $collectiblesCount", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                }

                when (runState) {
                    RunState.READY -> CenteredPrompt("Tap to set out")
                    RunState.OVER -> CenteredPrompt(
                        "The road ends here.\n${distance.toInt()}m walked, $collectiblesCount gathered.\n" +
                            "Best: ${bestDistance.toInt()}m\n\nTap to try again"
                    )
                    RunState.PLAYING -> {
                        // Joystick (bottom-left) — drives playerX's velocity
                        // while held, springs back to center on release.
                        // Fire (bottom-right) and jump (just above fire) —
                        // same visual language as Airforce Assault's own
                        // joystick+fire controls elsewhere in this app.
                        // Firing while airborne auto-angles the shot upward
                        // (see PLAYER_UP_SHOT_VY) so aerial enemies are
                        // reachable without a second aim control — jump,
                        // then fire, to shoot up; stay grounded to shoot
                        // level, same single button either way.
                        var knobOffset by remember { mutableStateOf(Offset.Zero) }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(24.dp)
                                .size(96.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val trackRadiusPx = 48.dp.toPx()
                                            val next = knobOffset + dragAmount
                                            val clampedLen = next.getDistance().coerceAtMost(trackRadiusPx)
                                            knobOffset = if (next.getDistance() > 0f) next * (clampedLen / next.getDistance()) else Offset.Zero
                                            joystickOffsetX = knobOffset.x
                                        },
                                        onDragEnd = { knobOffset = Offset.Zero; joystickOffsetX = 0f },
                                        onDragCancel = { knobOffset = Offset.Zero; joystickOffsetX = 0f }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .offset { androidx.compose.ui.unit.IntOffset(knobOffset.x.toInt(), 0) }
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.35f))
                            )
                        }

                        Column(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FilledIconButton(
                                onClick = {
                                    if (playerHeightAboveGround <= 0.5f && !isCrouching) playerVelocity = JUMP_VELOCITY
                                },
                                modifier = Modifier.size(64.dp)
                            ) { Text("JUMP", style = MaterialTheme.typography.labelSmall) }
                            FilledIconButton(
                                onClick = { isCrouching = !isCrouching },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = if (isCrouching) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondaryContainer
                                ),
                                modifier = Modifier.size(56.dp)
                            ) { Text("CROUCH", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp) }
                            FilledIconButton(
                                onClick = {
                                    val isAirborne = playerHeightAboveGround > PLAYER_AIRBORNE_AIM_THRESHOLD
                                    playerBullets.add(
                                        Bullet(
                                            x = playerX + playerWidthPx,
                                            heightAboveGround = playerHeightAboveGround + playerHeightPx / 2f,
                                            vy = if (isAirborne) PLAYER_UP_SHOT_VY else 0f
                                        )
                                    )
                                    fireFlashMs = 90f
                                },
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.size(72.dp)
                            ) { Text("FIRE", style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
            }
            GameAdStrip(modifier = Modifier.padding(8.dp), onOpenBrowser = onOpenBrowser)
        }
    }
}

@Composable
private fun BoxScope.CenteredPrompt(text: String) {
    Surface(color = Color.Black.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.Center)) {
        Text(
            text,
            color = Color.White,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(24.dp)
        )
    }
}

private fun DrawScope.drawRunnerScene(
    distance: Float,
    groundFraction: Float,
    playerX: Float,
    playerWidthPx: Float,
    playerHeightPx: Float,
    playerHeightAboveGround: Float,
    runCyclePhase: Float,
    isCrouching: Boolean,
    isFiring: Boolean,
    isInvulnerable: Boolean,
    obstacles: List<Obstacle>,
    collectibles: List<Collectible>,
    powerUps: List<PowerUp>,
    enemies: List<Enemy>,
    playerBullets: List<Bullet>,
    enemyBullets: List<Bullet>
) {
    val tierIndex = (distance / 900f).toInt().coerceIn(0, WORLD_TIERS.size - 1)
    val tier = WORLD_TIERS[tierIndex]
    drawRect(
        brush = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(tier.sky.first, tier.sky.second)),
        size = size
    )

    val groundY = size.height * groundFraction
    drawRect(
        color = tier.ground,
        topLeft = Offset(0f, groundY),
        size = androidx.compose.ui.geometry.Size(size.width, size.height - groundY)
    )
    drawLine(
        color = Color(0xFF8D6E63),
        start = Offset(0f, groundY),
        end = Offset(size.width, groundY),
        strokeWidth = 4f
    )

    if (tier.hasRain) {
        // Simple falling streaks, position derived from distance so they
        // drift without needing their own separate particle state.
        val rainOffset = (distance * 3f) % 60f
        var rx = -rainOffset
        while (rx < size.width) {
            drawLine(
                color = Color.White.copy(alpha = 0.25f),
                start = Offset(rx, 0f),
                end = Offset(rx - 18f, groundY * 0.4f),
                strokeWidth = 2f
            )
            rx += 40f
        }
    }

    for (o in obstacles) {
        // Fades as it takes damage (non-solid only) so a near-broken
        // obstacle reads visually different from a fresh one.
        val alpha = if (o.isSolid) 1f else (0.5f + 0.5f * (o.health / 2f)).coerceIn(0.5f, 1f)
        drawRect(
            color = (if (o.isSolid) Color(0xFF455A64) else Color(0xFF5D4037)).copy(alpha = alpha),
            topLeft = Offset(o.x, groundY - o.height),
            size = androidx.compose.ui.geometry.Size(o.width, o.height)
        )
    }
    for (c in collectibles) {
        drawCircle(
            color = Color(0xFFFFD54F),
            radius = 16f,
            center = Offset(c.x + 18f, groundY - 90f)
        )
    }
    for (p in powerUps) {
        drawCircle(color = Color(0xFF00E5FF), radius = 20f, center = Offset(p.x + 20f, groundY - 100f))
        drawCircle(color = Color.White, radius = 10f, center = Offset(p.x + 20f, groundY - 100f))
    }
    for (en in enemies) {
        if (!en.alive) continue
        if (en.isAerial) {
            // A real platform under aerial enemies instead of leaving them
            // floating in empty space -- a thin ledge roughly their own
            // width, drawn at the same height they stand at.
            drawRect(
                color = Color(0xFF37474F),
                topLeft = Offset(en.x - 14f, groundY - AERIAL_ENEMY_HEIGHT),
                size = androidx.compose.ui.geometry.Size(en.width + 28f, 14f)
            )
        }
        val baseGroundY = if (en.isAerial) groundY - AERIAL_ENEMY_HEIGHT else groundY
        drawHumanoid(
            x = en.x, groundY = baseGroundY, width = en.width, height = en.height,
            heightAboveGround = en.heightAboveGround, runPhase = 0f,
            bodyColor = if (en.isAerial) Color(0xFF6A1B9A) else Color(0xFF8B2E2E),
            headColor = Color(0xFFC7A27A), isFiring = false, isInvulnerable = false,
            facingRight = en.isFlanker, isSoldier = true
        )
    }
    for (b in playerBullets) {
        drawCircle(color = Color(0xFFFFD54F), radius = 5f, center = Offset(b.x, groundY - b.heightAboveGround))
    }
    for (b in enemyBullets) {
        drawCircle(color = Color(0xFFFF5252), radius = 5f, center = Offset(b.x, groundY - b.heightAboveGround))
    }

    drawHumanoid(
        x = playerX, groundY = groundY, width = playerWidthPx,
        height = if (isCrouching) playerHeightPx * 0.5f else playerHeightPx,
        heightAboveGround = playerHeightAboveGround, runPhase = runCyclePhase,
        bodyColor = Color(0xFF3F51B5), headColor = Color(0xFFD7CCC8),
        isFiring = isFiring, isInvulnerable = isInvulnerable, facingRight = true
    )
}

/**
 * Vector-drawn humanoid (head/torso/legs/gun-arm) — a running-leg cycle
 * (two legs swinging opposite phase), a jump pose (legs tucked while
 * airborne), and a muzzle flash when firing. No bitmap assets anywhere in
 * this game, so "a real character" means built from primitives, same as
 * everything else on this canvas.
 */
private fun DrawScope.drawHumanoid(
    x: Float,
    groundY: Float,
    width: Float,
    height: Float,
    heightAboveGround: Float,
    runPhase: Float,
    bodyColor: Color,
    headColor: Color,
    isFiring: Boolean,
    isInvulnerable: Boolean,
    facingRight: Boolean,
    // Enemies only: a helmet silhouette instead of a bare head, and the
    // off-arm tucked at the side rather than swinging freely -- reads as a
    // soldier at a glance rather than a recolor of the player.
    isSoldier: Boolean = false
) {
    val alpha = if (isInvulnerable && (runPhase * 10).toInt() % 2 == 0) 0.4f else 1f
    val baseY = groundY - heightAboveGround
    val headRadius = width * 0.3f
    val torsoHeight = height * 0.55f
    val legHeight = height * 0.35f
    val torsoTop = baseY - height
    val torsoBottom = torsoTop + torsoHeight
    val neckY = torsoTop - headRadius * 0.4f
    val headCenterY = torsoTop - headRadius * 1.1f

    // Legs — tucked while airborne, swinging while grounded and moving.
    val legSwing = if (heightAboveGround > 1f) 0f else kotlin.math.sin(runPhase) * (width * 0.25f)
    val legY = if (heightAboveGround > 1f) torsoBottom + legHeight * 0.4f else baseY
    drawLine(bodyColor.copy(alpha = alpha), Offset(x + width * 0.3f, torsoBottom), Offset(x + width * 0.3f - legSwing, legY), strokeWidth = width * 0.22f)
    drawLine(bodyColor.copy(alpha = alpha), Offset(x + width * 0.7f, torsoBottom), Offset(x + width * 0.7f + legSwing, legY), strokeWidth = width * 0.22f)

    // Off-arm — swings opposite the legs while running, a simple bent
    // tuck near the hip while airborne; purely cosmetic (no gameplay role,
    // unlike the gun arm below) but a single-armed figure reads as a stick
    // holding a stick, not a person.
    val offArmSwing = if (heightAboveGround > 1f) width * 0.15f else -legSwing * 0.8f
    val offArmShoulderX = if (facingRight) x + width * 0.15f else x + width * 0.85f
    drawLine(
        bodyColor.copy(alpha = alpha),
        Offset(offArmShoulderX, torsoTop + torsoHeight * 0.15f),
        Offset(offArmShoulderX + offArmSwing, torsoTop + torsoHeight * 0.85f),
        strokeWidth = width * 0.16f
    )

    // Torso
    drawRoundRect(
        color = bodyColor.copy(alpha = alpha),
        topLeft = Offset(x, torsoTop),
        size = androidx.compose.ui.geometry.Size(width, torsoHeight),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(width * 0.25f)
    )

    // Neck — closes the gap between torso and head so the two don't read
    // as separately floating shapes.
    drawLine(
        headColor.copy(alpha = alpha),
        Offset(x + width / 2f, torsoTop),
        Offset(x + width / 2f, neckY),
        strokeWidth = width * 0.22f
    )

    // Gun arm — extends in the facing direction, brightens on fire.
    val armY = torsoTop + torsoHeight * 0.4f
    val armLength = width * 0.9f
    val armEndX = if (facingRight) x + width + armLength else x - armLength
    drawLine(
        color = if (isFiring) Color(0xFFFFEB3B) else bodyColor.copy(alpha = alpha),
        start = Offset(if (facingRight) x + width else x, armY),
        end = Offset(armEndX, armY),
        strokeWidth = width * 0.14f
    )
    if (isFiring) {
        drawCircle(color = Color(0xFFFFEB3B), radius = width * 0.22f, center = Offset(armEndX, armY))
    }

    // Head
    drawCircle(color = headColor.copy(alpha = alpha), radius = headRadius, center = Offset(x + width / 2f, headCenterY))
    if (isSoldier) {
        // Helmet — a dark dome over the top half of the head plus a brim,
        // drawn on top of the plain head circle above.
        drawArc(
            color = bodyColor.copy(alpha = alpha * 0.85f),
            startAngle = 180f, sweepAngle = 180f, useCenter = true,
            topLeft = Offset(x + width / 2f - headRadius, headCenterY - headRadius),
            size = androidx.compose.ui.geometry.Size(headRadius * 2f, headRadius * 2f)
        )
        drawLine(
            color = bodyColor.copy(alpha = alpha * 0.85f),
            start = Offset(x + width / 2f - headRadius * 1.15f, headCenterY),
            end = Offset(x + width / 2f + headRadius * 1.15f, headCenterY),
            strokeWidth = headRadius * 0.3f
        )
    }
}
