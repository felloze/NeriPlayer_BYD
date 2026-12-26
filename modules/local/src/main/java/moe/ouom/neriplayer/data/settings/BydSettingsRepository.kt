package moe.ouom.neriplayer.data.settings

import kotlinx.coroutines.flow.Flow

val SettingsRepository.homeGreetingVisibleFlow: Flow<Boolean>
    get() = autoSettingsRepository.homeGreetingVisibleFlow

val SettingsRepository.homeTitleBarVisibleFlow: Flow<Boolean>
    get() = autoSettingsRepository.homeTitleBarVisibleFlow

suspend fun SettingsRepository.setHomeGreetingVisible(visible: Boolean) {
    autoSettingsRepository.setHomeGreetingVisible(visible)
}

suspend fun SettingsRepository.setHomeTitleBarVisible(visible: Boolean) {
    autoSettingsRepository.setHomeTitleBarVisible(visible)
}
