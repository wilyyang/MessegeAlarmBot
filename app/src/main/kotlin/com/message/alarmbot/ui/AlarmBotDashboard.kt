package com.message.alarmbot.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Environment
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.message.alarmbot.diagnostics.logging.LogEntry
import com.message.alarmbot.diagnostics.logging.Logger

private const val DEFAULT_GROUP_1_KEY = 18491409799575271L
private const val DEFAULT_GROUP_2_KEY = 18491409799575271L
private const val DEFAULT_ADMIN_KEY = 18491797726681843L
private const val DEFAULT_SUPER_ADMIN_ME = 5580455918109658288L

@Volatile var GROUP_1_KEY_APPLIED: Long = DEFAULT_GROUP_1_KEY
@Volatile var GROUP_2_KEY_APPLIED: Long = DEFAULT_GROUP_2_KEY
@Volatile var ADMIN_KEY_APPLIED: Long = DEFAULT_ADMIN_KEY
@Volatile var SUPER_ADMIN_ME_APPLIED: Long = DEFAULT_SUPER_ADMIN_ME

val lastMessages = mutableStateListOf<String>()

@Composable
fun AlarmBotDashboard() {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Message Alarm Bot", style = MaterialTheme.typography.headlineSmall)
                Text("시스템 통합 및 실시간 진단", style = MaterialTheme.typography.bodySmall)
            }
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selectedTab == 0, { selectedTab = 0 }, text = { Text("상태·설정") })
                Tab(selectedTab == 1, { selectedTab = 1 }, text = { Text("실시간 로그") })
            }
            when (selectedTab) {
                0 -> ConfigurationPanel()
                else -> LogPanel()
            }
        }
    }
}

@Composable
private fun ConfigurationPanel() {
    val context = LocalContext.current
    val status = remember(context) { SystemIntegrationStatus.read(context) }
    var group1Text by rememberSaveable { mutableStateOf(DEFAULT_GROUP_1_KEY.toString()) }
    var group2Text by rememberSaveable { mutableStateOf(DEFAULT_GROUP_2_KEY.toString()) }
    var adminText by rememberSaveable { mutableStateOf(DEFAULT_ADMIN_KEY.toString()) }
    var superText by rememberSaveable { mutableStateOf(DEFAULT_SUPER_ADMIN_ME.toString()) }
    var applyGroup1 by rememberSaveable { mutableStateOf(true) }
    var applyGroup2 by rememberSaveable { mutableStateOf(true) }
    var applyAdmin by rememberSaveable { mutableStateOf(true) }
    var applySuper by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(group1Text, applyGroup1) { if (applyGroup1) GROUP_1_KEY_APPLIED = group1Text.toLongOrNull() ?: 0L }
    LaunchedEffect(group2Text, applyGroup2) { if (applyGroup2) GROUP_2_KEY_APPLIED = group2Text.toLongOrNull() ?: 0L }
    LaunchedEffect(adminText, applyAdmin) { if (applyAdmin) ADMIN_KEY_APPLIED = adminText.toLongOrNull() ?: 0L }
    LaunchedEffect(superText, applySuper) { if (applySuper) SUPER_ADMIN_ME_APPLIED = superText.toLongOrNull() ?: 0L }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("시스템 상태", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip("System", status.isSystemApp)
            StatusChip("Privileged", status.isPrivilegedPath)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip("알림 접근", status.hasNotificationAccess)
            StatusChip("파일 접근", status.hasFileAccess)
        }
        StatusChip("배터리 최적화 제외", status.ignoresBatteryOptimizations)
        Text("APK: ${status.sourcePath}", style = MaterialTheme.typography.bodySmall)

        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Text("채팅방 설정", style = MaterialTheme.typography.titleMedium)
        ConfigRow("GROUP_1_KEY", group1Text, { group1Text = it }, applyGroup1) { applyGroup1 = it }
        ConfigRow("GROUP_2_KEY", group2Text, { group2Text = it }, applyGroup2) { applyGroup2 = it }
        ConfigRow("ADMIN_KEY", adminText, { adminText = it }, applyAdmin) { applyAdmin = it }
        ConfigRow("SUPER_ADMIN_ME", superText, { superText = it }, applySuper) { applySuper = it }

        if (lastMessages.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Text("최근 메시지", style = MaterialTheme.typography.titleMedium)
            lastMessages.take(10).forEach { message -> Text(message, style = MaterialTheme.typography.bodySmall) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LogPanel() {
    val entries by Logger.entries.collectAsState()

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${entries.size} / 500", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            OutlinedButton(onClick = Logger::clear) { Text("로그 지우기") }
        }
        HorizontalDivider()
        if (entries.isEmpty()) {
            Text("아직 기록된 로그가 없습니다.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                reverseLayout = true,
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(entries.asReversed(), key = LogEntry::id) { entry ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text(
                                "${entry.formattedTime()}  ${entry.level}/${entry.tag}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(entry.message, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, enabled: Boolean) {
    AssistChip(onClick = {}, label = { Text("$label: ${if (enabled) "정상" else "미설정"}") })
}

@Composable
private fun ConfigRow(
    label: String,
    text: String,
    onTextChange: (String) -> Unit,
    applied: Boolean,
    onAppliedChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            modifier = Modifier.weight(1f),
            value = text,
            enabled = !applied,
            onValueChange = onTextChange,
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Spacer(Modifier.width(12.dp))
        Switch(checked = applied, onCheckedChange = onAppliedChange)
    }
}

private data class SystemIntegrationStatus(
    val isSystemApp: Boolean,
    val isPrivilegedPath: Boolean,
    val hasNotificationAccess: Boolean,
    val hasFileAccess: Boolean,
    val ignoresBatteryOptimizations: Boolean,
    val sourcePath: String,
) {
    companion object {
        fun read(context: Context): SystemIntegrationStatus {
            val info = context.applicationInfo
            val sourcePath = info.sourceDir.orEmpty()
            return SystemIntegrationStatus(
                isSystemApp = info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
                isPrivilegedPath = sourcePath.startsWith("/system/priv-app/") || sourcePath.startsWith("/product/priv-app/"),
                hasNotificationAccess = isAlarmBotNotificationListenerEnabled(context),
                hasFileAccess = Environment.isExternalStorageManager(),
                ignoresBatteryOptimizations = context.getSystemService(PowerManager::class.java)
                    .isIgnoringBatteryOptimizations(context.packageName),
                sourcePath = sourcePath,
            )
        }
    }
}
