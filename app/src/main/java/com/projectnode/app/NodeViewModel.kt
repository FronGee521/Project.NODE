package com.projectnode.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor
import kotlin.math.pow
import kotlin.random.Random

class NodeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NodeRepository(app)
    private val catalog = repo.loadQuestCatalog(app).quests
    private val _state = MutableStateFlow(repo.load())
    val state: StateFlow<NodeState> = _state.asStateFlow()
    private var effectJob: Job? = null
    private var foregroundActive = true

    init {
        applyOfflineProgress()
        refreshQuestsIfNeeded()
        updateDailyLogin()
        viewModelScope.launch {
            while (isActive) {
                delay(60_000L)
                if (foregroundActive) tick(1)
            }
        }
    }

    private fun dayKey(date: LocalDate = LocalDate.now()): String = date.format(DateTimeFormatter.ISO_LOCAL_DATE)

    private fun commit(transform: (NodeState) -> NodeState) {
        val updated = transform(_state.value)
        _state.value = updated
        repo.save(updated)
    }

    private fun appendLog(old: NodeState, message: String): NodeState =
        old.copy(logs = (old.logs + "> $message").takeLast(100))

    private fun log(message: String) = commit { appendLog(it, message) }

    private fun progressQuest(type: String, amount: Int = 1) {
        if (amount <= 0) return
        commit { old ->
            old.copy(quests = old.quests.map { quest ->
                if (!quest.claimed && quest.type == type) {
                    quest.copy(progress = (quest.progress + amount).coerceAtMost(quest.target.coerceAtLeast(1)))
                } else quest
            })
        }
    }

    private fun applyOfflineProgress() {
        val now = System.currentTimeMillis()
        val previous = _state.value.lastActiveMillis
        if (previous > 0L && now > previous && !_state.value.dead) {
            // Deliberately cap offline simulation to 12 hours to avoid destructive jumps.
            val minutes = ((now - previous) / 60_000L).toInt().coerceIn(0, 720)
            if (minutes > 0) {
                tick(minutes, offline = true)
                log("Offline simulation complete: ${minutes} minute(s) processed.")
            }
        }
        commit { it.copy(lastActiveMillis = now) }
    }

    /** Called by the Activity when it enters the foreground. */
    fun onAppForeground() {
        if (foregroundActive) return
        applyOfflineProgress()
        refreshQuestsIfNeeded()
        updateDailyLogin()
        foregroundActive = true
    }

    /** Stops live simulation while backgrounded so WorkManager can detect true inactivity. */
    fun onAppBackground() {
        if (!foregroundActive) return
        foregroundActive = false
        commit { it.copy(lastActiveMillis = System.currentTimeMillis()) }
    }

    private fun refreshQuestsIfNeeded() {
        val today = dayKey()
        if (_state.value.questDay == today && _state.value.quests.isNotEmpty()) return
        val fallback = listOf(
            QuestDefinition("feed_3", "Feed the planet 3 times", "feed", 3, 20),
            QuestDefinition("clean_2", "Clean the planet 2 times", "clean", 2, 18),
            QuestDefinition("console_stat", "Run /stat in terminal", "console", 1, 15),
            QuestDefinition("earn_50", "Earn 50 credits", "credits", 50, 25),
            QuestDefinition("treat_1", "Use an antivirus", "antivirus", 1, 22),
            QuestDefinition("terminal_open", "Open the terminal", "terminal_open", 1, 10),
            QuestDefinition("flip_1", "Rotate the planet", "flip", 1, 12),
            QuestDefinition("shake_1", "Disperse dust by shaking", "shake", 1, 15)
        )
        val source = catalog.ifEmpty { fallback }
        val selected = source.shuffled().take(3).map {
            QuestProgress(it.id, it.text, it.type, it.target.coerceAtLeast(1), reward = it.reward.coerceAtLeast(0))
        }
        commit { it.copy(questDay = today, quests = selected) }
    }

    private fun updateDailyLogin() {
        val today = LocalDate.now()
        var rewardToTrack = 0
        var loggedIn = false
        commit { old ->
            if (old.lastLoginDay == dayKey(today)) old
            else {
                val previousDate = runCatching { LocalDate.parse(old.lastLoginDay) }.getOrNull()
                val dayGap = previousDate?.let { ChronoUnit.DAYS.between(it, today).toInt() } ?: Int.MAX_VALUE
                // One freeze token covers exactly one missed calendar day, not a longer absence.
                val protected = dayGap == 2 && old.streakFreezeTokens > 0
                val nextStreak = when {
                    dayGap == 1 -> old.streak + 1
                    protected -> old.streak + 1
                    else -> 1
                }
                rewardToTrack = minOf(10 + nextStreak * 2, 50)
                loggedIn = true
                val message = when {
                    dayGap <= 0 -> "Daily sync complete. Streak: $nextStreak day(s)."
                    protected -> "Streak freeze consumed. Your $nextStreak-day streak is preserved."
                    dayGap > 1 -> "A new cycle has started. Streak reset to 1."
                    else -> "Daily sync complete. Streak: $nextStreak day(s)."
                }
                appendLog(old.copy(
                    streak = nextStreak,
                    streakFreezeTokens = if (protected) old.streakFreezeTokens - 1 else old.streakFreezeTokens,
                    lastLoginDay = dayKey(today),
                    credits = old.credits + rewardToTrack,
                    totalCreditsEarned = old.totalCreditsEarned + rewardToTrack,
                    affinity = (old.affinity + 1).coerceAtMost(100)
                ), message)
            }
        }
        if (loggedIn && rewardToTrack > 0) progressQuest("credits", rewardToTrack)
    }

    private fun awardXp(amount: Int) {
        if (amount <= 0) return
        var levelCredits = 0
        commit { old ->
            var xp = old.xp + amount
            var level = old.level.coerceAtLeast(1)
            while (xp >= level * 100) {
                xp -= level * 100
                level++
                levelCredits += 25
            }
            var updated = old.copy(xp = xp, level = level)
            if (levelCredits > 0) {
                updated = updated.copy(
                    credits = updated.credits + levelCredits,
                    totalCreditsEarned = updated.totalCreditsEarned + levelCredits
                )
                updated = appendLog(updated, "LEVEL UP. Operator rank is now $level. +$levelCredits CR.")
            }
            updated
        }
        if (levelCredits > 0) progressQuest("credits", levelCredits)
    }

    fun tick(minutes: Int = 1, offline: Boolean = false) {
        if (_state.value.dead || minutes <= 0) return
        val s = _state.value
        val efficiency = (s.upgrades["efficiency"] ?: 0).coerceIn(0, 5)
        val autoClean = (s.upgrades["auto_clean"] ?: 0).coerceIn(0, 5)
        val firewall = (s.upgrades["firewall"] ?: 0).coerceIn(0, 5)
        val glacier = s.selectedSkin == "Glacier"
        val volcano = s.selectedSkin == "Volcano"

        val energyRate = (if (glacier) 0.54f else 0.45f) * (1f - efficiency * 0.08f)
        val pollutionRate = (if (glacier) 0.096f else 0.12f) * (1f - autoClean * 0.12f)
        val energyTotal = if (s.energy > 0) s.energyDrainRemainder + minutes * energyRate else 0f
        val pollutionTotal = if (s.trash < 100) s.pollutionRemainder + minutes * pollutionRate else 0f
        val energyLoss = floor(energyTotal).toInt()
        val trashGain = floor(pollutionTotal).toInt()
        val newEnergy = (s.energy - energyLoss).coerceAtLeast(0)
        val newTrash = (s.trash + trashGain).coerceAtMost(100)

        // Infection risk scales with actual pollution. Firewall reduces total risk by up to 30%.
        val riskPollution = (s.trash + newTrash) / 2f
        val perMinuteRisk = (riskPollution / 100f * 0.025f * (1f - firewall * 0.06f) * (if (volcano) 1.25f else 1f))
            .coerceIn(0f, 0.08f)
        var infections = 0
        repeat(minutes.coerceAtMost(720)) {
            if (Random.nextFloat() < perMinuteRisk) infections++
        }
        val newVirus = (s.virus + infections).coerceAtMost(100)

        val damageRate = (if (newEnergy < 15) 0.08f else 0f) + (if (newVirus > 35) 0.07f else 0f)
        val healingRate = if (damageRate == 0f && newVirus == 0 && newEnergy > 55 && newTrash < 25) 0.045f else 0f
        val damageTotal = s.healthDrainRemainder + minutes * damageRate
        val healingTotal = s.healthHealRemainder + minutes * healingRate
        val healthLoss = floor(damageTotal).toInt()
        val healthGain = floor(healingTotal).toInt()
        val newHealth = (s.health - healthLoss + healthGain).coerceIn(0, 100)
        val died = newHealth <= 0

        var volcanoRemainder = s.volcanoCreditRemainderSafe()
        var volcanoCredits = 0
        if (volcano) {
            volcanoRemainder += minutes * 0.1f
            volcanoCredits = floor(volcanoRemainder).toInt()
            volcanoRemainder -= volcanoCredits
        } else volcanoRemainder = 0f

        // A perfect-care bonus is intentionally rare: all four primary conditions must hold.
        val perfect = newEnergy == 100 && newTrash == 0 && newVirus == 0 && newHealth == 100
        var perfectRemainder = s.perfectCareRemainderSafe()
        var perfectCredits = 0
        if (perfect && !offline) {
            perfectRemainder += minutes.toFloat()
            perfectCredits = floor(perfectRemainder).toInt()
            perfectRemainder -= perfectCredits
        } else if (!perfect) perfectRemainder = 0f

        var next = s.copy(
            energy = newEnergy,
            trash = newTrash,
            virus = newVirus,
            health = newHealth,
            energyDrainRemainder = if (newEnergy > 0) energyTotal - energyLoss else 0f,
            pollutionRemainder = if (newTrash < 100) pollutionTotal - trashGain else 0f,
            healthDrainRemainder = if (damageRate > 0f) damageTotal - healthLoss else 0f,
            healthHealRemainder = if (healingRate > 0f) healingTotal - healthGain else 0f,
            volcanoCreditRemainder = volcanoRemainder,
            perfectCareRemainder = perfectRemainder,
            credits = s.credits + volcanoCredits + perfectCredits,
            totalCreditsEarned = s.totalCreditsEarned + volcanoCredits + perfectCredits,
            totalPlayMinutes = s.totalPlayMinutes + minutes,
            dead = died,
            lastActiveMillis = System.currentTimeMillis()
        )

        // Rare passive events: neutral, helpful, or mildly disruptive.
        val eventChance = 1.0 - (1.0 - 0.00045).pow(minutes.coerceAtMost(720).toDouble())
        if (!died && Random.nextDouble() < eventChance) {
            val event = when (Random.nextInt(4)) {
                0 -> {
                    next = next.copy(trash = (next.trash + 5).coerceAtMost(100), energy = (next.energy - 2).coerceAtLeast(0))
                    "MICROMETEORITE: debris detected in sector 3."
                }
                1 -> {
                    next = next.copy(trash = (next.trash - 5).coerceAtLeast(0), affinity = (next.affinity + 1).coerceAtMost(100))
                    "DATA BLOOM: a clean signal pattern neutralized 5 pollution."
                }
                2 -> {
                    next = next.copy(virus = (next.virus + 2).coerceAtMost(100))
                    "UNKNOWN PACKET: firewall registered a suspicious payload."
                }
                else -> {
                    next = next.copy(energy = (next.energy + 5).coerceAtMost(100), affinity = (next.affinity + 1).coerceAtMost(100))
                    "SOLAR WIND: energy harvested from the orbital stream."
                }
            }
            next = appendLog(next.copy(randomEventCount = next.randomEventCount + 1, lastEvent = event), event)
        }
        if (died) next = appendLog(next, "CRITICAL: Planet integrity lost. Emergency reboot required.")
        commit { next }
        val earned = volcanoCredits + perfectCredits
        if (earned > 0) progressQuest("credits", earned)
    }

    private fun NodeState.volcanoCreditRemainderSafe(): Float = volcanoCreditRemainder.coerceIn(0f, 0.999f)
    private fun NodeState.perfectCareRemainderSafe(): Float = perfectCareRemainder.coerceIn(0f, 0.999f)

    private fun grantCredits(amount: Int, trackQuest: Boolean = true) {
        if (amount <= 0) return
        commit { old -> old.copy(credits = old.credits + amount, totalCreditsEarned = old.totalCreditsEarned + amount) }
        if (trackQuest) progressQuest("credits", amount)
    }

    private fun spendCredits(amount: Int): Boolean {
        if (amount < 0 || _state.value.credits < amount) return false
        commit { old -> old.copy(credits = old.credits - amount, totalCreditsSpent = old.totalCreditsSpent + amount) }
        return true
    }

    fun feed() {
        if (_state.value.dead) return
        commit { old ->
            val restore = if (old.selectedSkin == "Glacier") 18 else 22
            old.copy(
                energy = (old.energy + restore - 2).coerceIn(0, 100),
                trash = (old.trash + 2).coerceAtMost(100),
                affinity = (old.affinity + 1).coerceAtMost(100),
                totalActions = old.totalActions + 1
            )
        }
        progressQuest("feed")
        awardXp(5)
        log("Energy cells transferred. Energy restored; minor exhaust recorded.")
    }

    fun clean() {
        if (_state.value.dead) return
        val reduction = 22 + (_state.value.upgrades["auto_clean"] ?: 0).coerceIn(0, 5) * 3
        commit { old -> old.copy(
            energy = (old.energy - 3).coerceAtLeast(0),
            trash = (old.trash - reduction).coerceAtLeast(0),
            totalActions = old.totalActions + 1
        ) }
        progressQuest("clean")
        awardXp(4)
        log("Sector cleanup complete. Pollution reduced.")
    }

    fun antivirus() {
        val s = _state.value
        if (s.dead) { log("System unavailable. Emergency reboot required."); return }
        if (s.virus == 0) { log("No active infection detected."); return }
        if (s.credits < 15) { log("Antivirus routine requires 15 CR."); return }
        spendCredits(15)
        commit { old -> old.copy(
            energy = (old.energy - 2).coerceAtLeast(0),
            virus = (old.virus - 45).coerceAtLeast(0),
            affinity = (old.affinity + 2).coerceAtMost(100),
            totalActions = old.totalActions + 1
        ) }
        progressQuest("antivirus")
        awardXp(8)
        log("Antivirus routine completed. Infection load reduced.")
    }

    fun buyEnergy() {
        val s = _state.value
        if (s.dead) { log("System unavailable."); return }
        if (s.energy >= 100) { log("Energy capacity already reached."); return }
        if (!spendCredits(10)) { log("Energy package requires 10 CR."); return }
        commit { it.copy(energy = (it.energy + 35).coerceAtMost(100)) }
        log("Energy package acquired. +35 energy (capacity limited).")
    }

    fun claimQuest(id: String) {
        val quest = _state.value.quests.firstOrNull { it.id == id } ?: return
        if (quest.claimed || quest.progress < quest.target) return
        commit { old ->
            old.copy(
                credits = old.credits + quest.reward,
                totalCreditsEarned = old.totalCreditsEarned + quest.reward,
                quests = old.quests.map { if (it.id == id) it.copy(claimed = true) else it }
            )
        }
        awardXp(10)
        progressQuest("credits", quest.reward)
        log("Task reward received: +${quest.reward} CR.")
    }

    fun buyUpgrade(id: String) {
        val basePrices = mapOf("auto_clean" to 60, "efficiency" to 75, "firewall" to 80)
        val basePrice = basePrices[id] ?: return
        val currentLevel = (_state.value.upgrades[id] ?: 0).coerceIn(0, 5)
        if (currentLevel >= 5) { log("Upgrade already at maximum level."); return }
        val price = basePrice + currentLevel * 35
        if (!spendCredits(price)) { log("$id upgrade requires $price CR."); return }
        commit { old -> old.copy(upgrades = old.upgrades + (id to currentLevel + 1)) }
        log("Upgrade installed: $id [${currentLevel + 1}/5].")
    }

    fun buySkin(skin: String) {
        val prices = mapOf("Luna" to 0, "Glacier" to 120, "Volcano" to 150)
        val price = prices[skin] ?: return
        if (skin in _state.value.unlockedSkins) {
            commit { it.copy(selectedSkin = skin) }
            log("Planet profile switched: $skin.")
            return
        }
        if (!spendCredits(price)) { log("$skin profile requires $price CR."); return }
        commit { old -> old.copy(unlockedSkins = old.unlockedSkins + skin, selectedSkin = skin) }
        log("New planet profile unlocked: $skin.")
    }


    fun buyDebrisSkin(style: String) {
        val prices = mapOf("Dust" to 0, "Scrap" to 45, "Static" to 70)
        val price = prices[style] ?: return
        if (style in _state.value.unlockedDebrisSkins) {
            commit { it.copy(selectedDebrisSkin = style) }
            log("Debris appearance switched: $style.")
            return
        }
        if (!spendCredits(price)) { log("$style debris skin requires $price CR."); return }
        commit { old -> old.copy(unlockedDebrisSkins = old.unlockedDebrisSkins + style, selectedDebrisSkin = style) }
        log("Debris appearance unlocked: $style.")
    }

    fun freezeStreak() {
        if (!spendCredits(40)) { log("Streak freeze requires 40 CR."); return }
        commit { it.copy(streakFreezeTokens = it.streakFreezeTokens + 1) }
        log("Streak protection token stored. Inventory: ${_state.value.streakFreezeTokens}.")
    }

    fun reboot() {
        val current = _state.value
        if (!current.dead && current.health > 10) {
            log("Emergency reboot is locked until planetary integrity is critical.")
            return
        }
        if (!current.dead && current.credits < 20) {
            log("Emergency reboot requires 20 CR while the core is still online.")
            return
        }
        // A dead save can always recover, even with zero credits, to prevent a permanent soft-lock.
        val cost = if (current.dead) minOf(20, current.credits) else 20
        commit { old ->
            old.copy(
                energy = 70,
                trash = 15,
                virus = 0,
                health = 65,
                healthDrainRemainder = 0f,
                healthHealRemainder = 0f,
                dead = false,
                credits = (old.credits - cost).coerceAtLeast(0),
                totalCreditsSpent = old.totalCreditsSpent + cost,
                logs = (old.logs + "> Emergency reboot completed. Recovery mode active. Cost: $cost CR.").takeLast(100),
                systemEffect = "",
                systemEffectUntil = 0L
            )
        }
    }

    fun shakeClean() {
        val s = _state.value
        if (s.dead) return
        val reduction = 12 + (s.upgrades["auto_clean"] ?: 0).coerceAtMost(5) * 2
        commit { old -> old.copy(
            energy = (old.energy - 2).coerceAtLeast(0),
            trash = (old.trash - reduction).coerceAtLeast(0),
            totalActions = old.totalActions + 1
        ) }
        progressQuest("shake")
        awardXp(3)
        if (Random.nextInt(100) < 12) {
            val event = "METEOR SHOWER: orbital dust scattered across the surface."
            commit { old -> appendLog(old.copy(
                trash = (old.trash + 4).coerceAtMost(100),
                randomEventCount = old.randomEventCount + 1,
                lastEvent = event
            ), event) }
        } else log("Motion sensor: surface dust dispersed.")
    }

    fun setTilt(tilt: Float) {
        val safeTilt = tilt.coerceIn(-18f, 18f)
        if (kotlin.math.abs(_state.value.planetTilt - safeTilt) < 0.7f) return
        _state.value = _state.value.copy(planetTilt = safeTilt)
    }

    fun rotateByGyroscope(deltaDegrees: Float) {
        if (deltaDegrees == 0f || _state.value.dead || !_state.value.motionEnabled) return
        val delta = deltaDegrees.coerceIn(-3f, 3f)
        val old = _state.value
        _state.value = old.copy(planetRotation = old.planetRotation + delta)
    }

    fun rotatePlanet() {
        if (_state.value.dead) return
        if (_state.value.energy < 1) { log("Insufficient energy for orbital adjustment."); return }
        commit { it.copy(energy = (it.energy - 1).coerceAtLeast(0), planetRotation = it.planetRotation + 360f, totalActions = it.totalActions + 1) }
        progressQuest("flip")
        awardXp(2)
        log("Manual orbital adjustment registered.")
    }

    private fun triggerSystemEffect(effect: String, durationMillis: Long) {
        effectJob?.cancel()
        val until = System.currentTimeMillis() + durationMillis
        commit { it.copy(systemEffect = effect, systemEffectUntil = until) }
        effectJob = viewModelScope.launch {
            delay(durationMillis)
            commit { old -> if (old.systemEffect == effect) old.copy(systemEffect = "", systemEffectUntil = 0L) else old }
        }
    }

    fun openTerminal() = progressQuest("terminal_open")

    fun runCommand(raw: String) {
        val line = raw.trim()
        if (line.isBlank()) return
        val normalized = line.lowercase(Locale.ROOT)
        if (normalized.startsWith("/sudo rm -rf")) {
            log("ACCESS DENIED. Nice try, human.")
            return
        }
        val parts = line.split(Regex("\\s+"), limit = 2)
        val command = parts.first().lowercase(Locale.ROOT)
        val arg = parts.getOrNull(1).orEmpty()
        when (command) {
            "/help" -> log("Commands: /help /stat /flip /feed /clean /code <key> /ping /lag /bsod /about /clear // Easter egg: /sudo rm -rf /*")
            "/stat" -> {
                val current = _state.value
                log("ENERGY ${current.energy}% | TRASH ${current.trash}% | VIRUS ${current.virus}% | HEALTH ${current.health}% | CR ${current.credits}")
                progressQuest("console")
            }
            "/feed" -> feed()
            "/clean" -> clean()
            "/flip" -> rotatePlanet()
            "/ping" -> log("Pong! Latency: 12ms. Planet is stable.")
            "/lag" -> { log("SIMULATED LATENCY: visual lag for 5 seconds."); triggerSystemEffect("LAG", 5_000L) }
            "/bsod" -> { log("SYSTEM DIAGNOSTIC: monochrome crash screen invoked."); triggerSystemEffect("BSOD", 3_000L) }
            "/code" -> redeemCode(arg)
            "/sudo" -> log("ACCESS DENIED. Nice try, human.")
            "/about" -> log("PROJECT NODE v0.3.0 // A small planet-care simulator running locally.")
            "/clear" -> clearLogs()
            "/whoami" -> log("OPERATOR // AFFINITY ${_state.value.affinity}% // ACCESS LEVEL ${_state.value.level}")
            "/orbit" -> { rotatePlanet(); log("Hidden command accepted. Orbit recalibrated.") }
            "/dance" -> { triggerSystemEffect("DANCE", 2_500L); log("Planet animation routine started.") }
            else -> log("Unknown command: $command. Type /help.")
        }
    }

    private fun redeemCode(code: String) {
        val normalized = code.trim().uppercase(Locale.ROOT)
        val rewards = mapOf("NODE2026" to 100, "HELLOOPERATOR" to 50, "PIXELPLANET" to 75)
        if (normalized.isBlank()) { log("Usage: /code <promo>"); return }
        if (normalized in _state.value.promoCodes) { log("Promo code already used."); return }
        val reward = rewards[normalized]
        if (reward == null) log("Invalid promo code.")
        else {
            commit { old -> old.copy(promoCodes = old.promoCodes + normalized) }
            grantCredits(reward)
            log("Promo accepted. +$reward CR.")
        }
    }

    fun setCrtEnabled(enabled: Boolean) = commit { it.copy(crtEnabled = enabled) }
    fun setMotionEnabled(enabled: Boolean) = commit { it.copy(motionEnabled = enabled) }
    fun setRemindersEnabled(enabled: Boolean) {
        commit { it.copy(remindersEnabled = enabled) }
        NodeReminderScheduler.update(getApplication<Application>(), enabled)
        log(if (enabled) "Optional daily reminders enabled." else "Daily reminders disabled.")
    }

    fun clearLogs() = commit { it.copy(logs = listOf("LOG BUFFER CLEARED.", "NODE kernel remains online.")) }

    fun resetAllData() {
        repo.clear()
        NodeReminderScheduler.update(getApplication<Application>(), false)
        commit { NodeState(lastActiveMillis = System.currentTimeMillis()) }
        refreshQuestsIfNeeded()
        updateDailyLogin()
        log("Fresh NODE session initialized.")
    }
}
