package moe.ouom.neriplayer.ui.byd.logs

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.ouom.neriplayer.common.R as CoreCommonR
import moe.ouom.neriplayer.ui.feedback.AppFeedback
import moe.ouom.neriplayer.ui.haptic.HapticIconButton
import moe.ouom.neriplayer.ui.screen.server.MusicServerDialogSystemBars
import moe.ouom.neriplayer.ui.screen.tab.settings.miuix.MiuixSettingsButton
import moe.ouom.neriplayer.ui.screen.tab.settings.miuix.MiuixSettingsDialog
import moe.ouom.neriplayer.ui.screen.tab.settings.miuix.MiuixSettingsTextButton
import moe.ouom.neriplayer.ui.util.ClipboardCopyResult
import moe.ouom.neriplayer.ui.util.copyPlainTextSafely
import moe.ouom.neriplayer.voice.byd.BydVoiceLog
import moe.ouom.neriplayer.voice.byd.BydVoiceLogCodec
import moe.ouom.neriplayer.voice.byd.BydVoiceLogEntry
import moe.ouom.neriplayer.voice.byd.BydVoiceLogLevel

/*
 * NeriPlayer - A unified Android player for streaming music and videos from multiple online platforms.
 * Copyright (C) 2025-2025 NeriPlayer developers
 * https://github.com/cwuom/NeriPlayer
 *
 * This software is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this software.
 * If not, see <https://www.gnu.org/licenses/>.
 *
 * File: moe.ouom.neriplayer.ui.byd.logs/BydVoiceLogDialog
 */

private const val LIVE_REFRESH_INTERVAL_MS = 1_000L
private const val WIDE_LAYOUT_MIN_WIDTH_DP = 720
private val VoiceLogWarning = Color(0xFFFF9F0A)

internal enum class VoiceLogConfirm { Save, Share, Clear }

@Stable
private class VoiceLogActions(
    val paused: Boolean,
    val enabled: Boolean,
    val onTogglePause: () -> Unit,
    val onCopy: () -> Unit,
    val onSave: () -> Unit,
    val onShare: () -> Unit,
    val onClear: () -> Unit
)

@Composable
internal fun BydVoiceLogHost(onClose: () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        MusicServerDialogSystemBars()
        BydVoiceLogScreen(onClose)
    }
}

@Composable
private fun BydVoiceLogScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(BydVoiceLog.snapshot()) }
    var paused by remember { mutableStateOf(false) }
    var onlyFailures by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<VoiceLogConfirm?>(null) }
    var exportName by remember { mutableStateOf("") }
    var pendingSaveName by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(paused) {
        entries = BydVoiceLog.snapshot()
        if (paused) return@LaunchedEffect
        while (isActive) {
            entries = BydVoiceLog.snapshot()
            delay(LIVE_REFRESH_INTERVAL_MS)
        }
    }
    val visible = remember(entries, onlyFailures) {
        if (onlyFailures) entries.filter { it.level.isFailure } else entries
    }
    LaunchedEffect(visible.size, paused) {
        if (!paused && visible.isNotEmpty()) listState.scrollToItem(visible.lastIndex)
    }

    val saveLog: (String) -> Unit = { fileName ->
        val text = buildVoiceLogExportText(visible)
        scope.launch {
            val result = saveVoiceLogToDownloads(context, text, fileName)
            result.onSuccess { path ->
                AppFeedback.show(context, resources.getString(CoreCommonR.string.byd_voice_logs_saved, path))
            }.onFailure { error ->
                AppFeedback.show(
                    context,
                    resources.getString(CoreCommonR.string.byd_voice_logs_save_failed, error.message ?: error.javaClass.simpleName)
                )
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val name = pendingSaveName
        pendingSaveName = null
        if (granted && name != null) {
            saveLog(name)
        } else {
            AppFeedback.show(context, resources.getString(CoreCommonR.string.byd_voice_logs_permission_denied))
        }
    }

    fun requestSave(fileName: String) {
        val needsLegacyPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needsLegacyPermission) {
            pendingSaveName = fileName
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            saveLog(fileName)
        }
    }

    fun handleConfirm() {
        val action = confirm ?: return
        confirm = null
        when (action) {
            VoiceLogConfirm.Save -> requestSave(exportName)
            VoiceLogConfirm.Share -> {
                val name = exportName
                val text = buildVoiceLogExportText(visible)
                scope.launch { shareVoiceLog(context, text, name) }
            }
            VoiceLogConfirm.Clear -> {
                BydVoiceLog.clear()
                entries = emptyList()
                AppFeedback.show(context, resources.getString(CoreCommonR.string.byd_voice_logs_cleared))
            }
        }
    }

    val actions = VoiceLogActions(
        paused = paused,
        enabled = visible.isNotEmpty(),
        onTogglePause = { paused = !paused },
        onCopy = {
            val text = buildVoiceLogExportText(visible)
            val result = context.getSystemService(ClipboardManager::class.java)?.copyPlainTextSafely("byd_voice_log", text)
            val message = when (result) {
                is ClipboardCopyResult.Copied -> if (result.wasTruncated) {
                    resources.getString(CoreCommonR.string.toast_copy_truncated)
                } else {
                    resources.getString(CoreCommonR.string.byd_voice_logs_copied, visible.size)
                }
                ClipboardCopyResult.TransactionTooLarge, null -> resources.getString(CoreCommonR.string.toast_copy_failed)
            }
            AppFeedback.show(context, message)
        },
        onSave = {
            exportName = voiceLogFileName()
            confirm = VoiceLogConfirm.Save
        },
        onShare = {
            exportName = voiceLogFileName()
            confirm = VoiceLogConfirm.Share
        },
        onClear = { confirm = VoiceLogConfirm.Clear }
    )

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide = maxWidth >= WIDE_LAYOUT_MIN_WIDTH_DP.dp
            Column(Modifier.fillMaxSize()) {
                VoiceLogTopBar(
                    paused = paused,
                    entryCount = entries.size,
                    storageBytes = BydVoiceLog.storageBytes(),
                    actions = actions,
                    inlineActions = wide,
                    onClose = onClose
                )
                VoiceLogFilterBar(
                    onlyFailures = onlyFailures,
                    paused = paused,
                    shownCount = visible.size,
                    onFilterChange = { onlyFailures = it }
                )
                if (!wide) VoiceLogActionRow(actions)
                if (visible.isEmpty()) {
                    VoiceLogEmptyState(Modifier.weight(1f).fillMaxWidth())
                } else {
                    LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                        items(visible.size, key = { it }) { index -> VoiceLogRow(visible[index]) }
                    }
                }
                Text(
                    text = stringResource(CoreCommonR.string.byd_voice_logs_footer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }

    confirm?.let { action ->
        VoiceLogConfirmDialog(
            action = action,
            fileName = exportName,
            onConfirm = { handleConfirm() },
            onDismiss = { confirm = null }
        )
    }
}

@Composable
private fun VoiceLogTopBar(
    paused: Boolean,
    entryCount: Int,
    storageBytes: Long,
    actions: VoiceLogActions,
    inlineActions: Boolean,
    onClose: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HapticIconButton(onClose) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(CoreCommonR.string.action_back))
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    text = stringResource(CoreCommonR.string.byd_voice_logs_title),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                VoiceLogStatusLine(paused = paused, entryCount = entryCount, storageBytes = storageBytes)
            }
            if (inlineActions) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoiceLogActionButtons(actions)
                }
            }
        }
    }
}

@Composable
private fun VoiceLogStatusLine(paused: Boolean, entryCount: Int, storageBytes: Long) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(
                if (paused) VoiceLogWarning else colors.primary
            )
        )
        Text(
            text = stringResource(if (paused) CoreCommonR.string.byd_voice_logs_paused else CoreCommonR.string.byd_voice_logs_recording),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
        Text("·", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        Text(
            text = stringResource(CoreCommonR.string.byd_voice_logs_count, entryCount),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
        Text("·", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        Text(
            text = String.format(Locale.ROOT, "%.1f KB", storageBytes / 1024.0),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
        Text("·", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        Text(
            text = BydVoiceLogCodec.TAG,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun VoiceLogFilterBar(
    onlyFailures: Boolean,
    paused: Boolean,
    shownCount: Int,
    onFilterChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VoiceLogFilterChip(
            label = stringResource(CoreCommonR.string.byd_voice_logs_filter_all),
            selected = !onlyFailures,
            onClick = { onFilterChange(false) }
        )
        VoiceLogFilterChip(
            label = stringResource(CoreCommonR.string.byd_voice_logs_filter_failures),
            selected = onlyFailures,
            onClick = { onFilterChange(true) }
        )
        Text(
            text = stringResource(if (paused) CoreCommonR.string.byd_voice_logs_paused_hint else CoreCommonR.string.byd_voice_logs_live_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(
                if (onlyFailures) CoreCommonR.string.byd_voice_logs_shown_failures else CoreCommonR.string.byd_voice_logs_shown_all,
                shownCount
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun VoiceLogFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.secondary else Color.Transparent)
            .border(0.5.dp, colors.outlineVariant, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) colors.onSecondary else colors.onSurfaceVariant
        )
    }
}

@Composable
private fun VoiceLogActionRow(actions: VoiceLogActions) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VoiceLogActionButtons(actions)
    }
}

@Composable
private fun VoiceLogActionButtons(actions: VoiceLogActions) {
    VoiceLogActionButton(
        label = stringResource(if (actions.paused) CoreCommonR.string.byd_voice_logs_resume else CoreCommonR.string.byd_voice_logs_pause),
        selected = actions.paused,
        onClick = actions.onTogglePause
    )
    VoiceLogActionButton(
        label = stringResource(CoreCommonR.string.byd_voice_logs_copy),
        enabled = actions.enabled,
        onClick = actions.onCopy
    )
    VoiceLogActionButton(
        label = stringResource(CoreCommonR.string.byd_voice_logs_save),
        enabled = actions.enabled,
        onClick = actions.onSave
    )
    VoiceLogActionButton(
        label = stringResource(CoreCommonR.string.action_share),
        enabled = actions.enabled,
        onClick = actions.onShare
    )
    VoiceLogActionButton(
        label = stringResource(CoreCommonR.string.action_clear),
        enabled = actions.enabled,
        destructive = true,
        onClick = actions.onClear
    )
}

@Composable
private fun VoiceLogActionButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
    destructive: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = when {
        !enabled -> colors.onSurfaceVariant.copy(alpha = 0.45f)
        destructive -> colors.error
        selected -> colors.primary
        else -> colors.onSurface
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.secondary else Color.Transparent)
            .border(0.5.dp, colors.outlineVariant, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun VoiceLogRow(entry: BydVoiceLogEntry) {
    val colors = MaterialTheme.colorScheme
    val levelColor = when (entry.level) {
        BydVoiceLogLevel.DEBUG -> colors.onSurfaceVariant
        BydVoiceLogLevel.INFO -> colors.primary
        BydVoiceLogLevel.WARN -> VoiceLogWarning
        BydVoiceLogLevel.ERROR -> colors.error
    }
    val messageColor = when (entry.level) {
        BydVoiceLogLevel.WARN -> VoiceLogWarning
        BydVoiceLogLevel.ERROR -> colors.error
        else -> colors.onSurface
    }
    val time = remember(entry.timestampMs) { BydVoiceLogCodec.formatTimestamp(entry.timestampMs) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
            Text(
                text = time,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.width(122.dp)
            )
            Box(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(levelColor.copy(alpha = 0.16f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = entry.level.letter.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = levelColor
                )
            }
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = messageColor,
                modifier = Modifier.weight(1f)
            )
        }
        if (!entry.trace.isNullOrEmpty()) {
            Text(
                text = entry.trace,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.error.copy(alpha = 0.85f),
                modifier = Modifier.padding(start = 136.dp, end = 14.dp, bottom = 4.dp)
            )
        }
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f), modifier = Modifier.padding(horizontal = 14.dp))
    }
}

@Composable
private fun VoiceLogEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.RecordVoiceOver,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(CoreCommonR.string.byd_voice_logs_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(CoreCommonR.string.byd_voice_logs_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}

@Composable
private fun VoiceLogConfirmDialog(
    action: VoiceLogConfirm,
    fileName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleRes = when (action) {
        VoiceLogConfirm.Save -> CoreCommonR.string.byd_voice_logs_save_confirm_title
        VoiceLogConfirm.Share -> CoreCommonR.string.byd_voice_logs_share_confirm_title
        VoiceLogConfirm.Clear -> CoreCommonR.string.byd_voice_logs_clear_confirm_title
    }
    val message = when (action) {
        VoiceLogConfirm.Save -> stringResource(CoreCommonR.string.byd_voice_logs_save_confirm_message, fileName)
        VoiceLogConfirm.Share -> stringResource(CoreCommonR.string.byd_voice_logs_share_confirm_message, fileName)
        VoiceLogConfirm.Clear -> stringResource(CoreCommonR.string.byd_voice_logs_clear_confirm_message)
    }
    val confirmLabel = when (action) {
        VoiceLogConfirm.Save -> stringResource(CoreCommonR.string.byd_voice_logs_save)
        VoiceLogConfirm.Share -> stringResource(CoreCommonR.string.action_share)
        VoiceLogConfirm.Clear -> stringResource(CoreCommonR.string.action_clear)
    }
    MiuixSettingsDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = { Text(message) },
        confirmButton = {
            MiuixSettingsButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            MiuixSettingsTextButton(onClick = onDismiss) { Text(stringResource(CoreCommonR.string.action_cancel)) }
        }
    )
}
