package com.projectnode.app

data class QuestDefinition(
    val id: String,
    val text: String,
    val type: String,
    val target: Int,
    val reward: Int
)

data class QuestCatalog(val quests: List<QuestDefinition> = emptyList())

data class QuestProgress(
    val id: String,
    val text: String,
    val type: String,
    val target: Int,
    val progress: Int = 0,
    val reward: Int,
    val claimed: Boolean = false
)

data class NodeState(
    val schemaVersion: Int = 2,
    val energy: Int = 100,
    val trash: Int = 0,
    val virus: Int = 0,
    val health: Int = 100,
    val credits: Int = 0,
    val xp: Int = 0,
    val level: Int = 1,
    val affinity: Int = 0,
    val streak: Int = 0,
    val streakFreezeTokens: Int = 0,
    val planetTilt: Float = 0f,
    val planetRotation: Float = 0f,
    val energyDrainRemainder: Float = 0f,
    val pollutionRemainder: Float = 0f,
    val healthDrainRemainder: Float = 0f,
    val healthHealRemainder: Float = 0f,
    val volcanoCreditRemainder: Float = 0f,
    val perfectCareRemainder: Float = 0f,
    val lastLoginDay: String = "",
    val lastActiveMillis: Long = 0L,
    val questDay: String = "",
    val quests: List<QuestProgress> = emptyList(),
    val upgrades: Map<String, Int> = emptyMap(),
    val unlockedSkins: List<String> = listOf("Luna"),
    val selectedSkin: String = "Luna",
    val unlockedDebrisSkins: List<String> = listOf("Dust"),
    val selectedDebrisSkin: String = "Dust",
    val logs: List<String> = listOf("PROJECT NODE v0.3.0", "NODE kernel initialized.", "Welcome, Operator."),
    val promoCodes: List<String> = emptyList(),
    val dead: Boolean = false,
    val totalActions: Int = 0,
    val totalCreditsEarned: Int = 0,
    val totalCreditsSpent: Int = 0,
    val totalPlayMinutes: Long = 0L,
    val crtEnabled: Boolean = true,
    val motionEnabled: Boolean = true,
    val remindersEnabled: Boolean = false,
    val systemEffect: String = "",
    val systemEffectUntil: Long = 0L,
    val randomEventCount: Int = 0,
    val lastEvent: String = "No anomalies recorded."
)

enum class NodeTab(val title: String) {
    HOME("NODE"), TERMINAL("TERMINAL"), QUESTS("TASKS"), SHOP("STORE"), SYSTEM("SYSTEM")
}
