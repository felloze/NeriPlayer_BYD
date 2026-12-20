package moe.ouom.neriplayer.data.settings

const val DEFAULT_DOCK_SAFE_HEIGHT_DP = 0
const val MAX_DOCK_SAFE_HEIGHT_DP = 160

object DockSafeHeightPreference {
    fun normalize(dp: Int): Int = dp.coerceIn(0, MAX_DOCK_SAFE_HEIGHT_DP)
}
