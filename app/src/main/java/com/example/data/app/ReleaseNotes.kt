package com.example.data.app

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig

data class ReleaseHighlight(
    val icon: ReleaseHighlightIcon,
    val title: String,
    val description: String
)

enum class ReleaseHighlightIcon {
    NEW_RELEASES,
    LAPTOP,
    SECURITY,
    TUNE,
    PHOTO,
    NETWORK
}

data class AppRelease(
    val versionCode: Int,
    val versionName: String,
    val headline: String,
    val highlights: List<ReleaseHighlight>
)

object ReleaseNotes {
    val allReleases: List<AppRelease> = listOf(
        AppRelease(
            versionCode = 12,
            versionName = "12.0",
            headline = "Encrypted Backups & Chat Export",
            highlights = listOf(
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.SECURITY,
                    title = "Key-Encrypted Backups",
                    description = "Export & import servers, API keys, named prompts, model profiles, and optionally all chat history protected by your own key or a generated 120-bit recovery key (PBKDF2-SHA256 + AES-256-GCM)."
                ),
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.NEW_RELEASES,
                    title = "Export Chats (Markdown & JSON)",
                    description = "Save any conversation from the chat top bar as clean Markdown (.md) or structured JSON (.json), with toggles for system prompts and reasoning traces."
                ),
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.TUNE,
                    title = "Flexible Merge or Replace Restore",
                    description = "Restore encrypted backups across Android phones and Chromebooks with zero storage permissions."
                )
            )
        ),
        AppRelease(
            versionCode = 10,
            versionName = "10.0",
            headline = "About & Release Notes",
            highlights = listOf(
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.NEW_RELEASES,
                    title = "What's New on Update",
                    description = "Automatically highlights new features after each app update."
                ),
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.TUNE,
                    title = "About Window",
                    description = "Quick access to version details, privacy guarantees, and full release history."
                )
            )
        ),
        AppRelease(
            versionCode = 9,
            versionName = "9.0",
            headline = "Chromebook & Desktop Support",
            highlights = listOf(
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.LAPTOP,
                    title = "Resizable Desktop Windows",
                    description = "Runs on non-touchscreen Chromebooks with an automatic permanent sidebar."
                ),
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.TUNE,
                    title = "Keyboard Shortcuts & Hover",
                    description = "Use Enter to send, Shift+Enter for newlines, Ctrl+N/K/,, Ctrl+Shift+S/P, Esc, and trackpad hover cues."
                ),
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.PHOTO,
                    title = "Drag-and-Drop Images",
                    description = "Drop images directly from ChromeOS Files into the chat window."
                )
            )
        ),
        AppRelease(
            versionCode = 7,
            versionName = "7.0",
            headline = "Encrypted Profiles & System Prompts",
            highlights = listOf(
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.TUNE,
                    title = "Per-Node Model Profiles",
                    description = "Save custom temperature, top-P, max tokens, and prompt defaults for each model per server."
                ),
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.SECURITY,
                    title = "Encrypted Named System Prompts",
                    description = "Store reusable prompts with a global default encrypted via Android Keystore AES-256-GCM."
                )
            )
        ),
        AppRelease(
            versionCode = 5,
            versionName = "5.0",
            headline = "Vision Uploads & Local Network Access",
            highlights = listOf(
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.PHOTO,
                    title = "Multi-Image Vision Upload",
                    description = "Attach up to 4 images per prompt using the zero-permission Android Photo Picker."
                ),
                ReleaseHighlight(
                    icon = ReleaseHighlightIcon.NETWORK,
                    title = "Android 17+ Local Network Permission",
                    description = "Guided permission prompt and banner for connecting to LAN servers."
                )
            )
        )
    )

    val latestRelease: AppRelease
        get() = allReleases.first()

    /**
     * Returns releases newer than [lastSeenVersionCode] up to [currentVersionCode].
     * Always falls back to the latest release when upgrading from before update tracking
     * was introduced (or if the current build version is ahead of hardcoded notes).
     */
    fun releasesForUpdate(
        lastSeenVersionCode: Int,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): List<AppRelease> {
        val unseen = if (lastSeenVersionCode <= 0) {
            listOfNotNull(allReleases.firstOrNull { it.versionCode <= currentVersionCode })
        } else {
            allReleases.filter { it.versionCode in (lastSeenVersionCode + 1)..currentVersionCode }
        }
        return unseen.ifEmpty { listOf(latestRelease) }
    }
}

object AppVersionTracker {
    internal const val PREFS_NAME = "localnode_app_meta"
    internal const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLastSeenVersionCode(context: Context): Int =
        prefs(context).getInt(KEY_LAST_SEEN_VERSION_CODE, 0)

    fun shouldShowWhatsNew(
        context: Context,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean {
        val lastSeen = getLastSeenVersionCode(context)
        return lastSeen < currentVersionCode
    }

    fun markVersionSeen(
        context: Context,
        versionCode: Int = BuildConfig.VERSION_CODE
    ) {
        prefs(context).edit().putInt(KEY_LAST_SEEN_VERSION_CODE, versionCode).apply()
    }
}
