package com.projectnode.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Divider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Black = Color(0xFF050505)
private val White = Color(0xFFEDEDED)
private val Grey = Color(0xFF929292)
private val Panel = Color(0xFF111111)
private val Line = Color(0xFF5C5C5C)
private val Alert = Color(0xFFFF5555)

@Composable
fun NodeApp(state: NodeState, vm: NodeViewModel) {
    var tab by remember { mutableStateOf(NodeTab.HOME) }
    var booting by remember { mutableStateOf(true) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setRemindersEnabled(granted)
    }
    val changeReminders: (Boolean) -> Unit = { enabled ->
        if (!enabled) vm.setRemindersEnabled(false)
        else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else vm.setRemindersEnabled(true)
    }
    LaunchedEffect(Unit) {
        delay(1_250)
        booting = false
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Black,
        surface = Panel,
        primary = White,
        onPrimary = Black,
        onBackground = White,
        onSurface = White,
        secondary = Grey
    )) {
        Box(Modifier.fillMaxSize().background(Black).systemBarsPadding()) {
            if (booting) {
                BootSequence()
            } else if (state.dead) {
                DeathScreen(state, vm)
            } else {
                val warningMode = state.health in 1..10
                Column(
                    Modifier.fillMaxSize()
                        .background(Black)
                        .then(if (warningMode) Modifier.drawWithContent {
                            drawContent()
                            drawRect(Color.White, blendMode = BlendMode.Difference)
                        } else Modifier)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Header(state)
                    Spacer(Modifier.height(10.dp))
                    when (tab) {
                        NodeTab.HOME -> HomeScreen(state, vm, Modifier.weight(1f))
                        NodeTab.TERMINAL -> TerminalScreen(state, vm, Modifier.weight(1f))
                        NodeTab.QUESTS -> QuestScreen(state, vm, Modifier.weight(1f))
                        NodeTab.SHOP -> ShopScreen(state, vm, Modifier.weight(1f))
                        NodeTab.SYSTEM -> SystemScreen(state, vm, changeReminders, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    BottomNavigation(tab) { tab = it }
                }
                if (state.health in 1..10) EmergencyWarning(vm, Modifier.align(Alignment.BottomCenter))
            }

            if (!booting && state.crtEnabled && !state.dead) CrtOverlay(Modifier.fillMaxSize(), critical = state.health in 1..10)
            if (state.systemEffect.isNotBlank() && !state.dead) SystemEffectOverlay(state.systemEffect)
        }
    }
}

@Composable
private fun BootSequence() {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        for (step in 1..100) {
            progress = step / 100f
            delay(10)
        }
    }
    Column(
        Modifier.fillMaxSize().background(Black).padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(painter = painterResource(R.drawable.node_logo), contentDescription = "PROJECT NODE logo",
            modifier = Modifier.size(230.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.height(12.dp))
        Text("NODE OPERATING ENVIRONMENT", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
        Spacer(Modifier.height(30.dp))
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(4.dp), color = White, trackColor = Panel)
        Spacer(Modifier.height(12.dp))
        Text("INITIALIZING PLANETARY CORE... ${(progress * 100).toInt()}%", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
    }
}

@Composable
private fun Header(state: NodeState) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PixelLogo(Modifier.size(50.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("PROJECT NODE", color = White, fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("DIGITAL PLANET SIMULATOR", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("LVL ${state.level}", color = White, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            Text("${state.credits} CR", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        }
    }
    Spacer(Modifier.height(9.dp))
    Divider(color = Line)
}

@Composable
private fun PixelLogo(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = White
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        drawOval(c, topLeft = androidx.compose.ui.geometry.Offset(size.width * .03f, size.height * .36f),
            size = androidx.compose.ui.geometry.Size(size.width * .94f, size.height * .28f), style = Stroke(width = 3.dp.toPx()))
        drawCircle(c, radius = size.minDimension * .27f, center = center, style = Stroke(width = 3.dp.toPx()))
        val pixel = size.minDimension * .075f
        listOf(.34f to .28f, .55f to .38f, .45f to .60f, .64f to .68f).forEach { (x, y) ->
            drawRect(c, androidx.compose.ui.geometry.Offset(size.width * x, size.height * y),
                androidx.compose.ui.geometry.Size(pixel, pixel))
        }
    }
}

@Composable
private fun BottomNavigation(selected: NodeTab, onSelect: (NodeTab) -> Unit) {
    Row(Modifier.fillMaxWidth().border(1.dp, Line).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        NodeTab.values().forEach { tab ->
            val active = tab == selected
            Text(
                tab.title,
                modifier = Modifier.weight(1f).background(if (active) White else Black)
                    .clickable { onSelect(tab) }.padding(vertical = 10.dp),
                color = if (active) Black else White,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun HomeScreen(state: NodeState, vm: NodeViewModel, modifier: Modifier = Modifier) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier) {
        item {
            Box(Modifier.fillMaxWidth().height(218.dp).background(Black).border(1.dp, Line), contentAlignment = Alignment.Center) {
                PixelPlanet(state.selectedSkin, state.selectedDebrisSkin, state.trash, state.planetTilt, state.planetRotation, Modifier.size(190.dp))
                Column(Modifier.align(Alignment.TopStart).padding(10.dp)) {
                    Text("PLANET // ${state.selectedSkin.uppercase()}", color = Grey, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    Text("CORE STATUS: ONLINE", color = White, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
                Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                    Text("ORBITAL STABILITY  ${state.health}%", color = Grey, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    Text("STREAK ${state.streak}D  ·  ${state.streakFreezeTokens} FREEZE", color = Grey, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
                Text("↻", color = White, fontSize = 22.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                    .clickable { vm.rotatePlanet() })
            }
        }
        item { StatBar("ENERGY", state.energy, "E", true) }
        item { StatBar("POLLUTION", state.trash, "P", false) }
        item { StatBar("VIRUS LOAD", state.virus, "V", false) }
        item { StatBar("INTEGRITY", state.health, "H", true) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                ActionButton("FEED", Modifier.weight(1f)) { vm.feed() }
                ActionButton("CLEAN", Modifier.weight(1f)) { vm.clean() }
                ActionButton("ANTIVIRUS", Modifier.weight(1f)) { vm.antivirus() }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                ActionButton("ENERGY +35 · 10 CR", Modifier.weight(1f)) { vm.buyEnergy() }
                ActionButton("SHAKE TO CLEAN", Modifier.weight(1f)) { vm.shakeClean() }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().border(1.dp, Line).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("AFFINITY", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    Text("${state.affinity}%", color = White, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                }
                LinearProgressIndicator(progress = { state.affinity / 100f }, modifier = Modifier.fillMaxWidth().height(4.dp), color = White, trackColor = Panel)
                Text(assistantLine(state), color = White, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().border(1.dp, Line).padding(10.dp)) {
                Text("LAST SYSTEM MESSAGE", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                Spacer(Modifier.height(4.dp))
                Text(state.logs.lastOrNull() ?: "NODE ready.", color = White, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            }
        }
    }
}

private fun assistantLine(state: NodeState): String = when {
    state.health < 25 -> "Operator, integrity is critical. Please stabilize the planet."
    state.affinity >= 70 -> "Operator, all readings are being watched. I am glad you are here."
    state.affinity >= 30 -> "Operator detected. Monitoring remains active."
    else -> "Action completed. Status: nominal."
}

@Composable
private fun PixelPlanet(skin: String, debrisSkin: String, pollution: Int, tilt: Float, targetRotation: Float, modifier: Modifier = Modifier) {
    val animatedRotation by animateFloatAsState(targetValue = targetRotation, animationSpec = tween(900), label = "planet_rotation")
    Canvas(modifier) {
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * .31f
        rotate(degrees = animatedRotation + tilt, pivot = center) {
            // Rear orbit.
            drawOval(White.copy(alpha = .8f),
                topLeft = androidx.compose.ui.geometry.Offset(center.x - radius * 1.5f, center.y - radius * .43f),
                size = androidx.compose.ui.geometry.Size(radius * 3.0f, radius * .86f),
                style = Stroke(width = 3.dp.toPx())
            )
            val grid = 21
            val cell = (radius * 2f) / grid
            val land = setOf(
                "3:7", "3:8", "4:6", "4:7", "4:8", "5:5", "5:6", "5:7", "6:5", "6:6", "7:6", "8:7",
                "9:11", "9:12", "10:10", "10:11", "10:12", "11:10", "11:11", "12:11", "13:12",
                "13:5", "14:5", "14:6", "15:6", "16:7", "16:8", "17:8"
            )
            for (row in 0 until grid) {
                for (col in 0 until grid) {
                    val nx = (col - grid / 2f + .5f) / (grid / 2f)
                    val ny = (row - grid / 2f + .5f) / (grid / 2f)
                    if (nx * nx + ny * ny <= 1f) {
                        val key = "$row:$col"
                        val base = when {
                            skin == "Glacier" && land.contains(key) -> Color(0xFF8F969B)
                            skin == "Volcano" && land.contains(key) -> Color(0xFF777777)
                            land.contains(key) -> Color(0xFF777777)
                            ny < -.45f -> Color(0xFFF4F4F4)
                            else -> Color(0xFFD8D8D8)
                        }
                        drawRect(base, topLeft = androidx.compose.ui.geometry.Offset(
                            center.x - radius + col * cell + .45.dp.toPx(),
                            center.y - radius + row * cell + .45.dp.toPx()
                        ), size = androidx.compose.ui.geometry.Size(cell - .9.dp.toPx(), cell - .9.dp.toPx()))
                    }
                }
            }
            if (skin == "Glacier") {
                drawRect(Color.White.copy(alpha = .55f), androidx.compose.ui.geometry.Offset(center.x - radius * .62f, center.y - radius * .62f),
                    androidx.compose.ui.geometry.Size(radius * 1.24f, radius * .08f))
            }
            if (skin == "Volcano") {
                drawRect(Color(0xFF555555), androidx.compose.ui.geometry.Offset(center.x + radius * .15f, center.y - radius * .25f),
                    androidx.compose.ui.geometry.Size(radius * .2f, radius * .2f))
            }
            // Decorative debris reacts to pollution and the selected cosmetic style.
            val debrisCount = when (debrisSkin) {
                "Scrap" -> 5 + pollution / 12
                "Static" -> 10 + pollution / 8
                else -> pollution / 18
            }.coerceIn(0, 20)
            repeat(debrisCount) { index ->
                val angle = index * 2.399f
                val orbit = radius * (1.22f + (index % 3) * .12f)
                val px = center.x + kotlin.math.cos(angle) * orbit
                val py = center.y + kotlin.math.sin(angle) * orbit * .36f
                val tile = if (debrisSkin == "Static") radius * .055f else radius * .075f
                drawRect(if (debrisSkin == "Scrap") Color(0xFFAAAAAA) else White.copy(alpha = .8f),
                    androidx.compose.ui.geometry.Offset(px, py), androidx.compose.ui.geometry.Size(tile, tile))
            }
            // Satellite / moon marker.
            drawRect(White, androidx.compose.ui.geometry.Offset(center.x + radius * 1.42f, center.y - radius * .08f),
                androidx.compose.ui.geometry.Size(radius * .16f, radius * .16f))
        }
    }
}

@Composable
private fun StatBar(label: String, value: Int, symbol: String, inverse: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$symbol  $label", color = White, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            Text("$value%", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        }
        LinearProgressIndicator(progress = {
            (if (inverse) value else 100 - value).coerceIn(0, 100) / 100f
        }, modifier = Modifier.fillMaxWidth().height(5.dp), color = White, trackColor = Panel)
    }
}

@Composable
private fun ActionButton(label: String, modifier: Modifier = Modifier, action: () -> Unit) {
    Text(label, modifier = modifier.border(1.dp, Line).clickable { action() }.padding(vertical = 12.dp, horizontal = 4.dp),
        color = White, fontFamily = FontFamily.Monospace, fontSize = 9.sp, textAlign = TextAlign.Center)
}

@Composable
private fun TerminalScreen(state: NodeState, vm: NodeViewModel, modifier: Modifier = Modifier) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) listState.animateScrollToItem(state.logs.lastIndex)
    }
    Column(modifier) {
        Text("NODE SHELL  /  LOCAL SESSION", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        Spacer(Modifier.height(8.dp))
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth().border(1.dp, Line).padding(9.dp)) {
            items(state.logs) { line ->
                Text(line, color = White, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(vertical = 3.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().border(1.dp, Line).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("NODE>", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            Spacer(Modifier.width(7.dp))
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = White, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { vm.runCommand(input); input = "" })
            )
            Text("RUN", color = White, modifier = Modifier.clickable { vm.runCommand(input); input = "" }.padding(start = 10.dp),
                fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        }
        Text("/help  /stat  /feed  /clean  /flip  /ping", color = Grey, fontSize = 9.sp,
            fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 6.dp))
    }
    LaunchedEffect(Unit) { vm.openTerminal() }
}

@Composable
private fun QuestScreen(state: NodeState, vm: NodeViewModel, modifier: Modifier = Modifier) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        item {
            Text("DAILY TASKS  //  ${state.quests.count { it.claimed }}/3 CLAIMED", color = Grey,
                fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text("New task set every local calendar day.", color = Grey, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        }
        items(state.quests, key = { it.id }) { quest ->
            Column(Modifier.fillMaxWidth().border(1.dp, Line).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(quest.text, color = White, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                LinearProgressIndicator(progress = { quest.progress.toFloat() / quest.target.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().height(4.dp), color = White, trackColor = Panel)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${quest.progress}/${quest.target}  ·  +${quest.reward} CR", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    val label = when {
                        quest.claimed -> "CLAIMED"
                        quest.progress >= quest.target -> "CLAIM"
                        else -> "IN PROGRESS"
                    }
                    Text(label, color = White, modifier = Modifier.border(1.dp, Line)
                        .clickable(enabled = quest.progress >= quest.target && !quest.claimed) { vm.claimQuest(quest.id) }.padding(7.dp),
                        fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun ShopScreen(state: NodeState, vm: NodeViewModel, modifier: Modifier = Modifier) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        item { Text("UPGRADES  //  MAX LEVEL 5", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        item { UpgradeItem("AUTO-CLEAN", "Reduces passive pollution and improves manual cleaning.", 60, state.upgrades["auto_clean"] ?: 0) { vm.buyUpgrade("auto_clean") } }
        item { UpgradeItem("EFFICIENCY", "Reduces passive energy consumption.", 75, state.upgrades["efficiency"] ?: 0) { vm.buyUpgrade("efficiency") } }
        item { UpgradeItem("FIREWALL", "Reduces infection probability by up to 30%.", 80, state.upgrades["firewall"] ?: 0) { vm.buyUpgrade("firewall") } }
        item { Divider(color = Line); Text("PLANET PROFILES", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        item { SkinItem("LUNA", "Balanced baseline profile.", 0, state, "Luna") { vm.buySkin("Luna") } }
        item { SkinItem("GLACIER", "Pollution grows 20% slower; energy drains 20% faster.", 120, state, "Glacier") { vm.buySkin("Glacier") } }
        item { SkinItem("VOLCANO", "Generates bonus credits; infection risk is higher.", 150, state, "Volcano") { vm.buySkin("Volcano") } }
        item { Divider(color = Line); Text("DEBRIS APPEARANCE", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        item { DebrisItem("DUST", "A few subtle surface particles.", 0, state, "Dust") { vm.buyDebrisSkin("Dust") } }
        item { DebrisItem("SCRAP", "Metal fragments orbit the planet.", 45, state, "Scrap") { vm.buyDebrisSkin("Scrap") } }
        item { DebrisItem("STATIC", "Glitch-like pixel fragments.", 70, state, "Static") { vm.buyDebrisSkin("Static") } }
        item {
            Column(Modifier.fillMaxWidth().border(1.dp, Line).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("STREAK PROTECTION", color = White, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text("A token protects one missed calendar day. Stored tokens: ${state.streakFreezeTokens}.", color = Grey, fontSize = 9.sp)
                ActionButton("BUY FREEZE TOKEN · 40 CR", Modifier.fillMaxWidth()) { vm.freezeStreak() }
            }
        }
    }
}

@Composable
private fun UpgradeItem(name: String, description: String, basePrice: Int, level: Int, action: () -> Unit) {
    val price = basePrice + level * 35
    Row(Modifier.fillMaxWidth().border(1.dp, Line).padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("$name  [$level/5]", color = White, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text(description, color = Grey, fontSize = 9.sp)
        }
        Text(if (level >= 5) "MAX" else "$price CR", color = White,
            modifier = Modifier.border(1.dp, Line).clickable(enabled = level < 5) { action() }.padding(8.dp),
            fontFamily = FontFamily.Monospace, fontSize = 9.sp)
    }
}

@Composable
private fun SkinItem(name: String, description: String, price: Int, state: NodeState, id: String, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().border(1.dp, Line).padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name + if (state.selectedSkin == id) "  / ACTIVE" else "", color = White, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text(description, color = Grey, fontSize = 9.sp)
        }
        val owned = id in state.unlockedSkins
        Text(if (owned) "SELECT" else "$price CR", color = White,
            modifier = Modifier.border(1.dp, Line).clickable { action() }.padding(8.dp),
            fontFamily = FontFamily.Monospace, fontSize = 9.sp)
    }
}


@Composable
private fun DebrisItem(name: String, description: String, price: Int, state: NodeState, id: String, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().border(1.dp, Line).padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name + if (state.selectedDebrisSkin == id) "  / ACTIVE" else "", color = White, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text(description, color = Grey, fontSize = 9.sp)
        }
        val owned = id in state.unlockedDebrisSkins
        Text(if (owned) "SELECT" else "$price CR", color = White,
            modifier = Modifier.border(1.dp, Line).clickable { action() }.padding(8.dp),
            fontFamily = FontFamily.Monospace, fontSize = 9.sp)
    }
}

@Composable
private fun SystemScreen(state: NodeState, vm: NodeViewModel, onReminderChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    var showResetDialog by remember { mutableStateOf(false) }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        item { Text("SYSTEM STATUS", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        item { SystemRow("Kernel", "NODE-OS 0.3.0") }
        item { SystemRow("Mode", "LOCAL / OFFLINE") }
        item { SystemRow("Planet", state.selectedSkin) }
        item { SystemRow("Integrity", "${state.health}%") }
        item { SystemRow("Affinity", "${state.affinity}%") }
        item { SystemRow("Experience", "${state.xp} / ${state.level * 100}") }
        item { SystemRow("Total actions", state.totalActions.toString()) }
        item { SystemRow("Play time", "${state.totalPlayMinutes / 60}h ${state.totalPlayMinutes % 60}m") }
        item { SystemRow("Credits earned", state.totalCreditsEarned.toString()) }
        item { SystemRow("Credits spent", state.totalCreditsSpent.toString()) }
        item { SystemRow("Random events", state.randomEventCount.toString()) }
        item { SystemRow("Last event", state.lastEvent) }
        item { Divider(color = Line); Text("PREFERENCES", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        item { SettingRow("CRT DISPLAY EFFECT", "Scanlines and screen shading", state.crtEnabled) { vm.setCrtEnabled(it) } }
        item { SettingRow("MOTION SENSOR", "Tilt and shake interactions", state.motionEnabled) { vm.setMotionEnabled(it) } }
        item { SettingRow("DAILY REMINDER", "Optional notification after 24 hours away", state.remindersEnabled, onReminderChange) }
        item { Divider(color = Line); Text("MAINTENANCE", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        item { ActionButton("CLEAR TERMINAL LOGS", Modifier.fillMaxWidth()) { vm.clearLogs() } }
        item { ActionButton("RESET ALL GAME DATA", Modifier.fillMaxWidth()) { showResetDialog = true } }
        item {
            Column(Modifier.fillMaxWidth().border(1.dp, Line).padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ABOUT PROJECT NODE", color = White, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text("A small monochrome planet-care simulator. Runs locally and stores game progress on this device. No account or network connection is required.",
                    color = Grey, fontSize = 9.sp)
                Text("BUILD 0.3.0  ·  ANDROID  ·  KOTLIN", color = White, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
            }
        }
    }
    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("RESET PROJECT NODE?") },
            text = { Text("All planet stats, credits, upgrades, quests and local progress will be erased. This cannot be undone.") },
            confirmButton = {
                Text("RESET", modifier = Modifier.clickable { vm.resetAllData(); showResetDialog = false }.padding(12.dp), color = Alert)
            },
            dismissButton = {
                Text("CANCEL", modifier = Modifier.clickable { showResetDialog = false }.padding(12.dp))
            },
            containerColor = Panel,
            titleContentColor = White,
            textContentColor = Grey
        )
    }
}

@Composable
private fun SystemRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().border(1.dp, Line).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Grey, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Text(value, color = White, fontFamily = FontFamily.Monospace, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SettingRow(title: String, description: String, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().border(1.dp, Line).clickable { onChange(!enabled) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = White, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            Text(description, color = Grey, fontSize = 9.sp)
        }
        Text(if (enabled) "[ ON ]" else "[ OFF ]", color = White, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
    }
}

@Composable
private fun EmergencyWarning(vm: NodeViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(10.dp).border(2.dp, Alert).background(Black).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("WARNING // PLANET INTEGRITY CRITICAL", color = Alert, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        Text("Health below 10%. Emergency reboot is available.", color = White, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
        ActionButton("EMERGENCY REBOOT", Modifier.fillMaxWidth()) { vm.reboot() }
    }
}

@Composable
private fun DeathScreen(state: NodeState, vm: NodeViewModel) {
    Column(Modifier.fillMaxSize().background(Color(0xFF160202)).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("KERNEL PANIC", color = Alert, fontFamily = FontFamily.Monospace, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("PLANETARY INTEGRITY LOST", color = White, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        Text("NODE CORE HAS STOPPED RESPONDING", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
        Spacer(Modifier.height(24.dp))
        Text("ENERGY  ${state.energy}%\nPOLLUTION  ${state.trash}%\nVIRUS  ${state.virus}%\nHEALTH  ${state.health}%",
            color = White, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(30.dp))
        Text("[ EMERGENCY REBOOT ]", color = White, modifier = Modifier.fillMaxWidth().border(1.dp, Alert)
            .clickable { vm.reboot() }.padding(16.dp), textAlign = TextAlign.Center, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Emergency override may consume up to 20 CR.", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
    }
}

@Composable
private fun CrtOverlay(modifier: Modifier = Modifier, critical: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "crt_flicker")
    val flicker by transition.animateFloat(
        initialValue = .018f,
        targetValue = if (critical) .09f else .045f,
        animationSpec = infiniteRepeatable(animation = tween(if (critical) 260 else 1_100), repeatMode = RepeatMode.Reverse),
        label = "crt_alpha"
    )
    Canvas(modifier) {
        val step = 5.dp.toPx()
        var y = 0f
        while (y < size.height) {
            drawLine(Color.White.copy(alpha = flicker), androidx.compose.ui.geometry.Offset(0f, y),
                androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = .7.dp.toPx())
            y += step
        }
        if (critical) {
            repeat(8) { index ->
                val stripeY = size.height * ((index * 0.137f + .07f) % 1f)
                drawLine(Color.Black.copy(alpha = .12f), androidx.compose.ui.geometry.Offset(0f, stripeY),
                    androidx.compose.ui.geometry.Offset(size.width, stripeY + 1.5.dp.toPx()), strokeWidth = 2.dp.toPx())
            }
        }
        drawRect(brush = Brush.radialGradient(
            colors = listOf(Color.Transparent, Color.Black.copy(alpha = .30f)),
            center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f),
            radius = size.maxDimension * .78f
        ))
    }
}

@Composable
private fun SystemEffectOverlay(effect: String) {
    Box(Modifier.fillMaxSize().background(if (effect == "BSOD") Color(0xFF111111).copy(alpha = .97f) else Black.copy(alpha = .94f)), contentAlignment = Alignment.Center) {
        if (effect == "BSOD") {
            Column(Modifier.fillMaxWidth().padding(24.dp).border(2.dp, White).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("SYSTEM DIAGNOSTIC", color = White, fontFamily = FontFamily.Monospace, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("A non-fatal NODE exception was invoked by the operator.", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text("ERROR: 0xNODE_0003\nMODULE: ORBITAL_CORE\nRECOVERY: AUTOMATIC", color = White, fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 18.sp)
                Text("SYSTEM WILL RESUME IN 3 SECONDS...", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (effect == "DANCE") "ORBITAL MOTION" else "PROCESSING DELAY", color = White, fontFamily = FontFamily.Monospace, fontSize = 18.sp)
                Text(if (effect == "DANCE") "PLANET ANIMATION ROUTINE" else "SIMULATED LATENCY // 5000ms", color = Grey, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                repeat(5) { index ->
                    Box(Modifier.fillMaxWidth(.65f).height(2.dp).background(if (index % 2 == 0) White else Grey))
                }
            }
        }
    }
}
