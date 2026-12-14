package com.shikongxiangbian.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val FMT_V7 = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(java.time.format.ResolverStyle.STRICT)
private val BG_V7 = Color(0xFFF7F8F7)
private val INK_V7 = Color(0xFF17201C)
private val GREEN_V7 = Color(0xFF214E3E)
private val SOFT_V7 = Color(0xFFE9F0EC)
private val LINE_V7 = Color(0xFFDDE4E0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("shikongxiangbian", MODE_PRIVATE)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = GREEN_V7,
                    onPrimary = Color.White,
                    background = BG_V7,
                    surface = Color.White,
                    onSurface = INK_V7,
                    outline = LINE_V7
                )
            ) {
                V7App(
                    savedBirth = prefs.getString("birth", "").orEmpty(),
                    savedGender = prefs.getInt("gender", 0),
                    savedSect = prefs.getInt("sect", 2),
                    savedScope = prefs.getInt("scopeV7", 0),
                    savedRecords = prefs.getString("recordsV7", "").orEmpty(),
                    savedMemory = prefs.getString("memoryV7", prefs.getString("memoryV3", "")).orEmpty(),
                    onSaveSettings = { birth, gender, sect ->
                        prefs.edit().putString("birth", birth).putInt("gender", gender).putInt("sect", sect).apply()
                    },
                    onSaveScope = { prefs.edit().putInt("scopeV7", it).apply() },
                    onSaveEntries = { records, memory ->
                        prefs.edit().putString("recordsV7", records).putString("memoryV7", memory).apply()
                    }
                )
            }
        }
    }
}

@Composable
private fun V7App(
    savedBirth: String,
    savedGender: Int,
    savedSect: Int,
    savedScope: Int,
    savedRecords: String,
    savedMemory: String,
    onSaveSettings: (String, Int, Int) -> Unit,
    onSaveScope: (Int) -> Unit,
    onSaveEntries: (String, String) -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var birthText by rememberSaveable { mutableStateOf(savedBirth) }
    var gender by rememberSaveable { mutableIntStateOf(savedGender) }
    var sect by rememberSaveable { mutableIntStateOf(savedSect) }
    var scopeIndex by rememberSaveable { mutableIntStateOf(savedScope.coerceIn(0, AnalysisScope.entries.lastIndex)) }
    var dateText by rememberSaveable { mutableStateOf(LocalDateTime.now().format(FMT_V7)) }
    var recordsRaw by remember { mutableStateOf(savedRecords) }
    var memoryRaw by remember { mutableStateOf(savedMemory) }
    var lastCorrection by rememberSaveable(birthText, gender, sect, dateText, scopeIndex) { mutableStateOf("") }
    var lastMemoryAfter by rememberSaveable(birthText, gender, sect, dateText, scopeIndex) { mutableStateOf("") }
    val scope = AnalysisScope.entries[scopeIndex]

    val target = remember(dateText) { runCatching { LocalDateTime.parse(dateText, FMT_V7) }.getOrNull() }
    val birth = remember(birthText) { runCatching { LocalDateTime.parse(birthText, FMT_V7) }.getOrNull() }
    val snapshot = remember(birth, gender, sect, target) {
        if (birth == null || target == null || target < birth) null
        else runCatching { GanZhiEngine.snapshot(birth, gender, target, sect) }.getOrNull()
    }
    val inputError = when {
        birth == null -> "请按示例填写公历出生时间，例如 1990-06-15 08:30。"
        target == null -> "请按示例填写分析时间，例如 2026-03-15 08:30。"
        target < birth -> "分析时间早于出生时间。"
        else -> "这个日期无法排盘。"
    }
    // 实际事件只追加校正；同一次取象的原文不因保存结果而重算。
    val reading = remember(snapshot, target, scope, memoryRaw) {
        if (snapshot != null && target != null) StructuredAnalysisEngine.analyze(snapshot, target, scope, memoryRaw) else null
    }

    val entries = remember(recordsRaw) { ReadingRecords.entries(recordsRaw) }
    val pinned = remember(entries, reading) {
        entries.asSequence().mapNotNull(SavedForecast::pending).firstOrNull {
            it.signature == reading?.signature && it.period == reading.period
        }
    }
    fun complete(saved: SavedForecast, note: String, outcome: EventReview?, topics: List<TopicReview>): StructuredCalibration {
        val result = StructuredCalibrationEngine.calibrate(saved, note, memoryRaw, outcome, topics = topics)
        recordsRaw = ReadingRecords.complete(entries, saved, note, result)
        memoryRaw = result.memoryRaw
        onSaveEntries(recordsRaw, memoryRaw)
        return result
    }
    fun capture(current: StructuredReading) = SavedForecast.capture(current, dateText, LocalDateTime.now().format(FMT_V7))

    Scaffold(
        containerColor = BG_V7,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Outlined.AutoAwesome, null) }, label = { Text("取象") })
                NavigationBarItem(tab == 3, { tab = 3 }, { Icon(Icons.Outlined.Dashboard, null) }, label = { Text("原局") })
                NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Outlined.History, null) }, label = { Text("记录") })
                NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Outlined.Settings, null) }, label = { Text("本命") })
            }
        }
    ) { padding ->
        when (tab) {
            0 -> V7AnalysisPage(
                modifier = Modifier.padding(padding),
                dateText = dateText,
                onDateText = { dateText = it },
                onNow = { dateText = LocalDateTime.now().format(FMT_V7) },
                scope = scope,
                onScope = { scopeIndex = it.ordinal; onSaveScope(it.ordinal) },
                snapshot = snapshot,
                reading = reading,
                hasBirth = birthText.isNotBlank(),
                inputError = inputError,
                pinned = pinned,
                onPin = {
                    if (reading != null) {
                        recordsRaw = ReadingRecords.pin(entries, capture(reading))
                        onSaveEntries(recordsRaw, memoryRaw)
                    }
                },
                onOpenSettings = { tab = 2 },
                lastCorrection = lastCorrection,
                lastMemoryAfter = lastMemoryAfter,
                onSaveAndCalibrate = { note, event, topics ->
                    if (reading != null) {
                        val calibration = complete(pinned ?: capture(reading), note, event, topics)
                        lastCorrection = "已保存 · ${calibration.reviewSummary}"
                        lastMemoryAfter = calibration.memoryAfter
                    }
                }
            )
            3 -> NatalPage(Modifier.padding(padding), birth, gender, sect) { tab = 2 }
            1 -> V7RecordsPage(Modifier.padding(padding), entries) { saved, note, event, topics -> complete(saved, note, event, topics) }
            else -> V7SettingsPage(
                modifier = Modifier.padding(padding),
                birthText = birthText,
                onBirthText = { birthText = it },
                gender = gender,
                onGender = { gender = it },
                sect = sect,
                onSect = { sect = it },
                snapshot = snapshot,
                onSave = { onSaveSettings(birthText, gender, sect); tab = 0 }
            )
        }
    }
}

@Composable
private fun V7AnalysisPage(
    modifier: Modifier,
    dateText: String,
    onDateText: (String) -> Unit,
    onNow: () -> Unit,
    scope: AnalysisScope,
    onScope: (AnalysisScope) -> Unit,
    snapshot: AnalysisSnapshot?,
    reading: StructuredReading?,
    hasBirth: Boolean,
    inputError: String,
    pinned: SavedForecast?,
    onPin: () -> Unit,
    onOpenSettings: () -> Unit,
    lastCorrection: String,
    lastMemoryAfter: String,
    onSaveAndCalibrate: (String, EventReview?, List<TopicReview>) -> Unit
) {
    var showDetails by rememberSaveable(reading?.signature) { mutableStateOf(false) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp, 18.dp, 18.dp, 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("时空象变", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = INK_V7)
        }
        item {
            V7Section("分析时间与范围") {
                OutlinedTextField(dateText, onDateText, Modifier.fillMaxWidth(), label = { Text("yyyy-MM-dd HH:mm") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onNow) { Text("取此刻") }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnalysisScope.entries.forEach { item ->
                        FilterChip(selected = scope == item, onClick = { onScope(item) }, label = { Text(item.label) })
                    }
                }
            }
        }
        if (!hasBirth) {
            item { V7Section("先定本命") { Text("请先设置出生时间。") ; Spacer(Modifier.height(8.dp)); Button(onClick = onOpenSettings) { Text("设置本命") } } }
        } else if (snapshot == null || reading == null) {
            item { V7Section("请检查时间") { Text(inputError) } }
        } else {
            val plain = pinned?.plain ?: reading.plain
            item { V7Plain(plain, pinned != null, onPin) }
            item {
                V7Section("职业取象 · 试验") {
                    val work = reading.work
                    V7Sub("原局倾向", work.natal)
                    V7Sub("大运影响", work.luck)
                    V7Sub("流年变化", work.year)
                    work.month?.let { V7Sub("流月变化", it) }
                    if (showDetails) V7Sub("推测依据", work.evidence)
                    Text("职业方向是假设，单独核对，不计入主事命中。", fontSize = 12.sp, color = Color.Gray)
                }
            }
            item {
                OutlinedButton(onClick = { showDetails = !showDetails }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showDetails) "收起依据" else "查看依据和排盘")
                }
            }
            if (showDetails) {
                item { V7Section("这次判断的依据") { Text(plain.reason, lineHeight = 20.sp) } }
                item { V7TimeSpace(snapshot, scope) }
                item { V7Natal(reading.natal) }
                item { V7Layers(reading.layers) }
                item { V7Palaces(reading.palaces) }
                item { V7Section("同一命盘与时段层级的往期核对") { Text(reading.memoryBefore, lineHeight = 20.sp) } }
            }
            item {
                V7Section("核对实际情况") {
                    ReviewForm(plain, reading.signature + dateText, true, onSaveAndCalibrate)
                    if (lastCorrection.isNotBlank()) {
                        Text(lastCorrection, lineHeight = 20.sp)
                        Text(lastMemoryAfter, fontSize = 13.sp, color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
private fun V7Plain(plain: PlainReading, pinned: Boolean, onPin: () -> Unit) {
    V7Section("本次推测") {
        if (plain.outlooks.isEmpty()) {
            if (plain.directions.isNotEmpty()) Text(plain.headline, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(plain.prediction, lineHeight = 24.sp)
            if (plain.alternatives.isNotEmpty()) plain.limit?.let { Text(it, fontSize = 13.sp) }
        } else {
            for (outlook in plain.outlooks) {
                val line = if (outlook.topic.isEmpty()) "主事未定" else outlook.line
                Text(line, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = INK_V7, lineHeight = 27.sp)
                if (outlook.summary.isNotEmpty()) Text(outlook.summary, lineHeight = 22.sp)
            }
            if (plain.matter != null || plain.alternatives.isNotEmpty()) Text(plain.prediction, lineHeight = 24.sp)
        }
        if (pinned) Text("已保存，可在记录页核对。", fontSize = 13.sp, color = Color.Gray)
        else OutlinedButton(onClick = onPin) { Text("先保存这条推测") }
    }
}

@Composable
private fun V7TimeSpace(snapshot: AnalysisSnapshot, scope: AnalysisScope) {
    V7Section("排盘") {
        Text("日主：${snapshot.dayMaster}　性别：${if (snapshot.gender == 0) "女" else "男"}", fontWeight = FontWeight.Bold, color = GREEN_V7)
        Spacer(Modifier.height(8.dp))
        V7Pillars(snapshot.natal)
        snapshot.daYun?.let {
            Spacer(Modifier.height(9.dp))
            Text("大运：${it.ganZhi}　${it.startsAt?.format(FMT_V7)} 交运", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(9.dp))
        V7Pillars(snapshot.dynamic.take(scope.dynamicCount))
    }
}

@Composable
private fun V7Pillars(pillars: List<PillarView>) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pillars.forEach { pillar ->
            Card(colors = CardDefaults.cardColors(containerColor = SOFT_V7), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(pillar.label, fontSize = 11.sp, color = Color.Gray)
                    Text(pillar.ganZhi, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("${pillar.tenGod}｜藏${pillar.hiddenGan.joinToString("·")}", fontSize = 10.sp, color = Color.Gray)
                }
            }
        }
    }
}

@Composable
private fun V7Natal(natal: NatalBaseline) {
    V7Section("本命四柱") {
        V7Sub("时令", natal.season)
        V7Sub("日主", natal.dayMaster)
        V7Sub("根气", natal.roots)
        V7Sub("生源与泄口", natal.sourceOutlet)
        V7Sub("四柱与藏干", natal.visibleHidden)
    }
}

@Composable
private fun V7Layers(layers: List<StructuredLayer>) {
    V7Section("各柱干支关系") {
        layers.forEach { layer ->
            Card(Modifier.fillMaxWidth().padding(vertical = 5.dp), colors = CardDefaults.cardColors(containerColor = BG_V7), shape = RoundedCornerShape(13.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("${layer.order}. ${layer.label}${layer.ganZhi}", fontWeight = FontWeight.Bold, color = GREEN_V7)
                    Spacer(Modifier.height(6.dp))
                    V7Sub("天干十神", layer.tenGod)
                    V7Sub("地支藏干", layer.latentThemes.joinToString("、").ifBlank { "无" })
                    V7Evidence("天干关系", layer.stemRelations)
                    V7Evidence("地支关系", layer.branchRelations)
                    V7Evidence("成组结构", layer.structures)
                }
            }
        }
    }
}

@Composable
private fun V7Evidence(title: String, evidence: List<InteractionEvidence>) {
    Text(title, fontSize = 11.sp, color = GREEN_V7, fontWeight = FontWeight.Bold)
    if (evidence.isEmpty()) Text("未见直接关系", fontSize = 13.sp, color = Color.Gray)
    else evidence.forEach { item ->
        Text("• ${item.sourceLabel}${item.sourceSymbol} → ${item.targetLabels.zip(item.targetSymbols).joinToString("、") { it.first + it.second }}：${item.relation}", lineHeight = 19.sp)
    }
    Spacer(Modifier.height(7.dp))
}

@Composable
private fun V7Palaces(palaces: List<PalaceActivation>) {
    V7Section("各柱对应的关系") {
        if (palaces.isEmpty()) Text("没有直接关系。")
        palaces.forEach { palace ->
            V7Sub(palace.pillar, palace.reasons.joinToString("、"))
        }
    }
}

@Composable
private fun ReviewForm(
    plain: PlainReading, formId: String, primary: Boolean, onSave: (String, EventReview?, List<TopicReview>) -> Unit
) {
    val outlooks = plain.outlooks.filter { it.topic.isNotEmpty() }
    // An old pinned forecast can disappear after review, revealing a new reading for the same date.
    val topicsKey = outlooks.map { it.topic }
    var note by rememberSaveable(formId, topicsKey) { mutableStateOf("") }
    var event by rememberSaveable(formId, topicsKey) { mutableStateOf<EventReview?>(null) }
    var matches by rememberSaveable(formId, topicsKey) { mutableStateOf(IntArray(outlooks.size) { -1 }) }
    var outcomes by rememberSaveable(formId, topicsKey) { mutableStateOf(IntArray(outlooks.size) { -1 }) }
    for ((index, forecast) in outlooks.withIndex()) {
        Text(if (primary) "“${forecast.topic}”是这段时间的主要事情吗？" else "实际涉及“${forecast.topic}”吗？", fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (if (primary) listOf("不是主事", "是主事") else listOf("不涉及", "涉及")).forEachIndexed { choice, label ->
                FilterChip(selected = matches[index] == choice, onClick = {
                    matches = matches.copyOf().also { it[index] = if (matches[index] == choice) -1 else choice }
                    outcomes = outcomes.copyOf().also { it[index] = -1 }
                }, label = { Text(label) })
            }
        }
        if (matches[index] == 1) {
            Text("这件事实际怎么样？", fontSize = 14.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ObservedOutcome.entries.forEachIndexed { choice, outcome ->
                    FilterChip(selected = outcomes[index] == choice, onClick = {
                        outcomes = outcomes.copyOf().also { it[index] = if (outcomes[index] == choice) -1 else choice }
                    }, label = { Text(outcome.label) })
                }
            }
        }
    }
    if (plain.matter != null) {
        Text("“${plain.matter}”发生了吗？", fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EventReview.entries.forEach { option ->
                FilterChip(selected = event == option, onClick = { event = if (event == option) null else option }, label = { Text(option.label) })
            }
        }
    }
    OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), minLines = 2, label = { Text("实际发生了什么") })
    Spacer(Modifier.height(8.dp))
    Button(onClick = {
        val reviews = outlooks.mapIndexedNotNull { index, forecast ->
            if (matches[index] < 0) null else TopicReview(forecast.topic, matches[index] == 1, ObservedOutcome.entries.getOrNull(outcomes[index]))
        }
        onSave(note.trim(), event, reviews)
        note = ""
        event = null
        matches = IntArray(outlooks.size) { -1 }
        outcomes = IntArray(outlooks.size) { -1 }
    }, enabled = note.isNotBlank() || event != null || matches.any { it >= 0 }, modifier = Modifier.fillMaxWidth()) { Text("保存记录") }
}

@Composable
private fun V7RecordsPage(
    modifier: Modifier, records: List<String>, onComplete: (SavedForecast, String, EventReview?, List<TopicReview>) -> Unit
) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("历史记录", fontSize = 27.sp, fontWeight = FontWeight.Bold) }
        if (records.isEmpty()) item { V7Section("还没有记录") { Text("先在取象页保存一条推测。") } }
        else items(records) { record ->
            val saved = remember(record) { SavedForecast.pending(record) }
            val body = saved?.original() ?: record
            var expanded by rememberSaveable(record) { mutableStateOf(false) }
            V7Section(body.lineSequence().firstOrNull().orEmpty()) {
                val lines = body.lineSequence()
                val preview = lines.filter { it.startsWith("【吉凶】") || it.startsWith("【可能的事】") || it.startsWith("【方向】") || it.startsWith("【具体事项】") || it.startsWith("【人话结论】") || it.startsWith("【并列推测】") }
                    .joinToString("\n")
                if (preview.isNotEmpty()) Text(preview, lineHeight = 20.sp)
                if (saved != null) Text("待核对", fontSize = 13.sp, color = GREEN_V7)
                else lines.lastOrNull { it.startsWith("核对结果　") }?.let { Text(it, fontSize = 13.sp) }
                OutlinedButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "收起" else if (saved != null) "核对这条推测" else "查看详情")
                }
                if (expanded) {
                    Text(lines.drop(1).filterNot { it in preview.lines() }.joinToString("\n"), lineHeight = 20.sp)
                    if (saved != null) {
                        ReviewForm(saved.plain, record, saved.signature.split(",").any { it == "engine=flow-1.0.1" || it == "engine=flow-1.1.0" }) { note, event, topics ->
                            onComplete(saved, note, event, topics)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NatalPage(modifier: Modifier, birth: LocalDateTime?, gender: Int, sect: Int, openSettings: () -> Unit) {
    val profile = remember(birth, gender, sect) {
        birth?.let { runCatching {
            NatalInterpreter.assess(GanZhiEngine.snapshot(it, gender, it, sect).natal, gender)
        }.getOrNull() }
    }
    if (profile == null) {
        Column(modifier.padding(18.dp)) {
            Text("请先检查出生时间。")
            Button(onClick = openSettings) { Text("本命设置") }
        }
        return
    }
    val prefs = androidx.compose.ui.platform.LocalContext.current
        .getSharedPreferences("natal-reviews", android.content.Context.MODE_PRIVATE)
    val key = "v1/$birth/$gender/$sect/"
    val groups = profile.items.map { it.group }.distinct()
    var section by rememberSaveable(key) { mutableIntStateOf(0) }
    var ratings by remember(key) { mutableStateOf(profile.items.associate {
        it.title to prefs.getInt(key + it.title, -1)
    }) }
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("原局基本盘", fontWeight = FontWeight.Bold, fontSize = 25.sp, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = openSettings) { Text("本命设置") }
        }
        Text(profile.pillars.joinToString("　") { it.ganZhi }, color = GREEN_V7,
            fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("传统取象试验 · 已核对 ${ratings.values.count { it >= 0 }}/${profile.items.size} 项",
            fontSize = 13.sp, color = Color.Gray)
        for (row in groups.indices.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { index ->
                    FilterChip(selected = index == section, onClick = { section = index },
                        modifier = Modifier.weight(1f), label = { Text(groups[index]) })
                }
            }
        }
        androidx.compose.runtime.key(section, key) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(profile.items.filter { it.group == groups[section] }, key = { it.title }) { item ->
                    var expanded by rememberSaveable { mutableStateOf(false) }
                    V7Section(item.title) {
                        Text(item.reading, lineHeight = 23.sp)
                        if (expanded) {
                            Spacer(Modifier.height(6.dp))
                            Text(item.evidence, fontSize = 14.sp, color = GREEN_V7, lineHeight = 21.sp)
                        }
                        androidx.compose.material3.TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "收起依据" else "查看依据")
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf("符合", "不符", "待观察").forEachIndexed { i, text ->
                                val selected = ratings[item.title] == i
                                FilterChip(selected, onClick = {
                                    val value = if (selected) -1 else i
                                    ratings = ratings + (item.title to value)
                                    prefs.edit().putInt(key + item.title, value).apply()
                                }, label = { Text(text) })
                            }
                        }
                    }
                }
                item { Text("原局只取出生四柱与传统六亲取法。评价单独保存在本机，不改写推断，不计入流年流月命中。", fontSize = 13.sp, color = Color.Gray) }
            }
        }
    }
}

@Composable
private fun V7SettingsPage(
    modifier: Modifier,
    birthText: String,
    onBirthText: (String) -> Unit,
    gender: Int,
    onGender: (Int) -> Unit,
    sect: Int,
    onSect: (Int) -> Unit,
    snapshot: AnalysisSnapshot?,
    onSave: () -> Unit
) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("本命设置", fontSize = 27.sp, fontWeight = FontWeight.Bold) }
        item { V7Section("出生日期（公历）") { OutlinedTextField(birthText, onBirthText, Modifier.fillMaxWidth(), label = { Text("yyyy-MM-dd HH:mm") }, singleLine = true) } }
        item { V7Section("性别") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(gender == 0, { onGender(0) }, label = { Text("女") }); FilterChip(gender == 1, { onGender(1) }, label = { Text("男") }) } } }
        item { V7Section("晚子时换日") { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(if (sect == 2) "23:00–23:59仍按当天" else "23:00–23:59按次日", Modifier.weight(1f)); Switch(sect == 2, { onSect(if (it) 2 else 1) }) } } }
        snapshot?.let { item { V7Section("本命预览") { V7Pillars(it.natal) } } }
        item { Button(onClick = onSave, modifier = Modifier.fillMaxWidth(), enabled = birthText.isNotBlank()) { Text("保存本命") } }
    }
}

@Composable
private fun V7Sub(title: String, text: String) {
    Text(title, fontSize = 12.sp, color = GREEN_V7, fontWeight = FontWeight.Bold)
    Text(text, lineHeight = 20.sp)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun V7Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = INK_V7)
            Spacer(Modifier.height(9.dp)); HorizontalDivider(color = LINE_V7); Spacer(Modifier.height(9.dp))
            content()
        }
    }
}
