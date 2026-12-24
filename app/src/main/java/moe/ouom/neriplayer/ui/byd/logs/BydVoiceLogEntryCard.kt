package moe.ouom.neriplayer.ui.byd.logs

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.ouom.neriplayer.ui.screen.tab.settings.component.SettingChevron
import moe.ouom.neriplayer.ui.screen.tab.settings.component.SettingIcon
import moe.ouom.neriplayer.ui.screen.tab.settings.component.settingsItemClickable
import moe.ouom.neriplayer.ui.screen.tab.settings.page.settingsHighlightTarget
import moe.ouom.neriplayer.voice.byd.BydVoiceLog
import moe.ouom.neriplayer.common.R as CoreCommonR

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
 * File: moe.ouom.neriplayer.ui.byd.logs/BydVoiceLogEntryCard
 */

/** 设置 → 通用 末尾的语音控制日志入口，点开全屏日志页。 */
@Composable
internal fun BydVoiceLogEntryCard() {
    var showLogs by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(CoreCommonR.string.byd_voice_logs_title)
    val count = BydVoiceLog.count()
    ListItem(
        modifier = Modifier
            .settingsHighlightTarget("manual:byd_voice_logs")
            .settingsItemClickable { showLogs = true },
        leadingContent = {
            SettingIcon(
                key = "byd_voice_logs",
                painter = rememberVectorPainter(Icons.Outlined.RecordVoiceOver),
                contentDescription = title
            )
        },
        headlineContent = { Text(title) },
        supportingContent = { Text(stringResource(CoreCommonR.string.byd_voice_logs_desc)) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (count > 0) {
                    Text(
                        text = stringResource(CoreCommonR.string.byd_voice_logs_count, count),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SettingChevron()
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
    if (showLogs) {
        BydVoiceLogHost(onClose = { showLogs = false })
    }
}
