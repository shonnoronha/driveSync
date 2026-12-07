package io.github.drivesync.feature.settings.settings

import io.github.drivesync.core.data.settings.AppSettings
import io.github.drivesync.core.data.settings.ThemeMode
import io.github.drivesync.core.drive.api.DriveStorage

data class SettingsUiState(
    val loading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val defaultDeviceName: String = "",
    val version: String = "",
    val signedOut: Boolean = false,
    /** The build's OAuth client has the `drive` scope; otherwise the full Drive switch is shown disabled. */
    val fullDriveAvailable: Boolean = false,
    val fullDriveMessage: FullDriveMessage? = null,
    /** The account's Drive storage (FR-M5); null until loaded, or when offline. */
    val storage: DriveStorage? = null,
)

/** Callbacks of the settings screen. */
data class SettingsActions(
    val onSignOut: () -> Unit = {},
    val onInterval: (Int) -> Unit = {},
    val onNetworkRules: (wifiOnly: Boolean, chargingOnly: Boolean) -> Unit = { _, _ -> },
    val onDeviceName: (String) -> Unit = {},
    val onTheme: (ThemeMode, Boolean) -> Unit = { _, _ -> },
    val onAccent: (seedColor: Int, amoled: Boolean) -> Unit = { _, _ -> },
    val onLogRetention: (Int) -> Unit = {},
    val onMaxTransfers: (Int) -> Unit = {},
    /** True asks Google for full Drive access (or renews it); false turns it off. */
    val onFullDrive: (Boolean) -> Unit = {},
    val onOpenNotifications: () -> Unit = {},
    val onOpenBattery: () -> Unit = {},
    val onOpenSource: () -> Unit = {},
    val onReportProblem: () -> Unit = {},
)

object SettingsChoices {
    /** WorkManager's minimum period is 15 minutes (PRD 3.4). */
    val INTERVALS = listOf(15, 30, 60, 120, 360, 720, 1440)
    val LOG_RETENTION_DAYS = listOf(7, 30, 90, 365)

    /** Transfers at once (FR-S8); more is faster on good connections, 1 is gentlest on slow ones. */
    val TRANSFERS = listOf(1, 2, 3, 4)

    /** The public repository: About links to it and to its issues. */
    const val SOURCE_URL = "https://github.com/shonnoronha/driveSync"
    const val ISSUES_URL = "$SOURCE_URL/issues"
}
