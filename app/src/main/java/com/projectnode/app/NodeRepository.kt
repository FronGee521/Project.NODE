package com.projectnode.app

import android.content.Context
import com.google.gson.Gson

class NodeRepository(context: Context) {
    private val prefs = context.getSharedPreferences("project_node_save", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun load(): NodeState {
        val raw = prefs.getString("state", null) ?: return NodeState()
        val restored = runCatching { gson.fromJson(raw, NodeState::class.java) }.getOrNull() ?: return NodeState()
        // Gson can leave newly added fields at JVM defaults when loading an older save.
        val unlocked = (restored.unlockedSkins.orEmpty() + "Luna").distinct()
        val migratedSettings = restored.schemaVersion < 2
        return restored.copy(
            schemaVersion = 2,
            level = restored.level.coerceAtLeast(1),
            energy = restored.energy.coerceIn(0, 100),
            trash = restored.trash.coerceIn(0, 100),
            virus = restored.virus.coerceIn(0, 100),
            health = restored.health.coerceIn(0, 100),
            credits = restored.credits.coerceAtLeast(0),
            xp = restored.xp.coerceAtLeast(0),
            affinity = restored.affinity.coerceIn(0, 100),
            streak = restored.streak.coerceAtLeast(0),
            streakFreezeTokens = restored.streakFreezeTokens.coerceAtLeast(0),
            planetTilt = restored.planetTilt.takeIf { it.isFinite() }?.coerceIn(-18f, 18f) ?: 0f,
            planetRotation = restored.planetRotation.takeIf { it.isFinite() } ?: 0f,
            energyDrainRemainder = restored.energyDrainRemainder.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            pollutionRemainder = restored.pollutionRemainder.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            healthDrainRemainder = restored.healthDrainRemainder.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            healthHealRemainder = restored.healthHealRemainder.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            volcanoCreditRemainder = restored.volcanoCreditRemainder.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            perfectCareRemainder = restored.perfectCareRemainder.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
            lastLoginDay = restored.lastLoginDay.orEmpty(),
            questDay = restored.questDay.orEmpty(),
            quests = restored.quests.orEmpty(),
            upgrades = restored.upgrades.orEmpty().mapValues { (_, value) -> value.coerceIn(0, 5) },
            unlockedSkins = unlocked,
            selectedSkin = restored.selectedSkin.orEmpty().takeIf { it in unlocked } ?: "Luna",
            unlockedDebrisSkins = (restored.unlockedDebrisSkins.orEmpty() + "Dust").distinct(),
            selectedDebrisSkin = restored.selectedDebrisSkin.orEmpty().takeIf { it in (restored.unlockedDebrisSkins.orEmpty() + "Dust") } ?: "Dust",
            logs = restored.logs.orEmpty().takeLast(100),
            promoCodes = restored.promoCodes.orEmpty(),
            dead = restored.dead || restored.health <= 0,
            totalActions = restored.totalActions.coerceAtLeast(0),
            totalCreditsEarned = restored.totalCreditsEarned.coerceAtLeast(0),
            totalCreditsSpent = restored.totalCreditsSpent.coerceAtLeast(0),
            totalPlayMinutes = restored.totalPlayMinutes.coerceAtLeast(0L),
            crtEnabled = if (migratedSettings) true else restored.crtEnabled,
            motionEnabled = if (migratedSettings) true else restored.motionEnabled,
            systemEffect = "",
            systemEffectUntil = 0L,
            lastEvent = restored.lastEvent.orEmpty().ifBlank { "No anomalies recorded." }
        )
    }

    fun save(state: NodeState) {
        prefs.edit().putString("state", gson.toJson(state)).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    fun loadQuestCatalog(context: Context): QuestCatalog {
        return runCatching {
            context.assets.open("quests.json").bufferedReader().use {
                gson.fromJson(it, QuestCatalog::class.java)
            }
        }.getOrElse { QuestCatalog() }
    }
}
