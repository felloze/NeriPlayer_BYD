package moe.ouom.neriplayer.ui.screen.tab.settings.component.general

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import moe.ouom.neriplayer.common.R as CoreCommonR
import moe.ouom.neriplayer.data.settings.AutoSettingsSchema
import moe.ouom.neriplayer.data.settings.DEFAULT_DOCK_SAFE_HEIGHT_DP
import moe.ouom.neriplayer.data.settings.generated.AutoSettingsRepository
import moe.ouom.neriplayer.ui.component.overlay.ScrollableDialogColumn
import moe.ouom.neriplayer.ui.screen.tab.settings.component.AutoSettingSpecListItem
import moe.ouom.neriplayer.ui.screen.tab.settings.miuix.MiuixSettingsChoiceRow
import moe.ouom.neriplayer.ui.screen.tab.settings.miuix.MiuixSettingsDialog
import moe.ouom.neriplayer.ui.screen.tab.settings.miuix.MiuixSettingsTextButton

internal val DOCK_SAFE_HEIGHT_OPTIONS = listOf(0, 4, 8, 12, 16, 24, 32, 48, 64, 80, 96, 120)

@Composable
internal fun DockSafeHeightSetting(
    repository: AutoSettingsRepository,
    highlightTargetId: String? = null,
    highlightPulse: Int = 0,
    onHighlightFinished: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val selectedDp by repository.dockSafeHeightDpFlow.collectAsState(
        initial = DEFAULT_DOCK_SAFE_HEIGHT_DP
    )
    var showDialog by remember { mutableStateOf(false) }

    AutoSettingSpecListItem(
        setting = AutoSettingsSchema.general.dockSafeHeightDp,
        trailingContent = { Text(dockSafeHeightLabel(selectedDp)) },
        highlightTargetId = highlightTargetId,
        highlightPulse = highlightPulse,
        onHighlightFinished = onHighlightFinished,
        onClick = { showDialog = true }
    )

    if (!showDialog) return

    MiuixSettingsDialog(
        onDismissRequest = { showDialog = false },
        title = { Text(stringResource(CoreCommonR.string.settings_dock_safe_height_dialog_title)) },
        text = {
            ScrollableDialogColumn {
                DOCK_SAFE_HEIGHT_OPTIONS.forEach { dp ->
                    MiuixSettingsChoiceRow(
                        title = dockSafeHeightLabel(dp),
                        selected = dp == selectedDp,
                        onClick = {
                            scope.launch {
                                repository.setDockSafeHeightDp(dp)
                            }
                            showDialog = false
                        }
                    )
                }
            }
        },
        confirmButton = {
            MiuixSettingsTextButton(
                onClick = { showDialog = false },
                text = { Text(stringResource(CoreCommonR.string.action_close)) }
            )
        }
    )
}

@Composable
private fun dockSafeHeightLabel(dp: Int): String =
    if (dp <= 0) {
        stringResource(CoreCommonR.string.settings_dock_safe_height_off)
    } else {
        stringResource(CoreCommonR.string.settings_dock_safe_height_value, dp)
    }
