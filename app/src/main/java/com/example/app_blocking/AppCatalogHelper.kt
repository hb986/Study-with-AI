package com.example.app_blocking

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.telecom.TelecomManager
import com.example.firebase.AppCategory
import com.example.firebase.AppPolicy
import com.example.firebase.AppRule

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

object AppCatalogHelper {
    const val PKG_GEMINI = "com.google.android.apps.bard"
    const val PKG_INSTAGRAM = "com.instagram.android"
    const val PKG_TIKTOK = "com.zhiliaoapp.musically"
    const val PKG_FACEBOOK = "com.facebook.katana"
    const val PKG_YOUTUBE = "com.google.android.youtube"
    const val PKG_SNAPCHAT = "com.snapchat.android"
    const val PKG_TWITTER = "com.twitter.android"
    const val PKG_REDDIT = "com.reddit.frontpage"
    const val PKG_DISCORD = "com.discord"

    fun resolveDefaultDialerPackage(context: Context): String {
        return try {
            val tm = context.getSystemService(TelecomManager::class.java)
            tm?.defaultDialerPackage ?: "com.android.dialer"
        } catch (_: Exception) {
            "com.android.dialer"
        }
    }

    fun resolveDefaultCameraPackage(context: Context): String {
        return try {
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            resolved?.activityInfo?.packageName ?: "com.android.camera2"
        } catch (_: Exception) {
            "com.android.camera2"
        }
    }

    fun defaultRules(context: Context, userId: String): List<AppRule> {
        val dialerPkg = resolveDefaultDialerPackage(context)
        val cameraPkg = resolveDefaultCameraPackage(context)
        return listOf(
            // Mandatory Whitelist (locked essential)
            AppRule(
                userId = userId,
                packageName = context.packageName,
                appLabel = "TASKLOCK",
                category = AppCategory.ESSENTIAL.name,
                policy = AppPolicy.ALLOWED.name,
                dailyLimitMinutes = 0L,
                lockedEssential = true
            ),
            AppRule(
                userId = userId,
                packageName = PKG_GEMINI,
                appLabel = "Google Gemini",
                category = AppCategory.EDUCATION.name,
                policy = AppPolicy.ALLOWED.name,
                dailyLimitMinutes = 0L,
                lockedEssential = true
            ),
            AppRule(
                userId = userId,
                packageName = dialerPkg,
                appLabel = "تطبيق المكالمات والطوارئ",
                category = AppCategory.ESSENTIAL.name,
                policy = AppPolicy.ALLOWED.name,
                dailyLimitMinutes = 0L,
                lockedEssential = true
            ),
            AppRule(
                userId = userId,
                packageName = cameraPkg,
                appLabel = "الكاميرا",
                category = AppCategory.ESSENTIAL.name,
                policy = AppPolicy.ALLOWED.name,
                dailyLimitMinutes = 0L,
                lockedEssential = true
            ),
            // Default Blocklist (editable)
            AppRule(
                userId = userId,
                packageName = PKG_INSTAGRAM,
                appLabel = "Instagram",
                category = AppCategory.SOCIAL.name,
                policy = AppPolicy.BLOCKED.name,
                dailyLimitMinutes = 20L,
                lockedEssential = false
            ),
            AppRule(
                userId = userId,
                packageName = PKG_TIKTOK,
                appLabel = "TikTok",
                category = AppCategory.VIDEO.name,
                policy = AppPolicy.BLOCKED.name,
                dailyLimitMinutes = 15L,
                lockedEssential = false
            ),
            AppRule(
                userId = userId,
                packageName = PKG_FACEBOOK,
                appLabel = "Facebook",
                category = AppCategory.SOCIAL.name,
                policy = AppPolicy.BLOCKED.name,
                dailyLimitMinutes = 20L,
                lockedEssential = false
            ),
            AppRule(
                userId = userId,
                packageName = PKG_YOUTUBE,
                appLabel = "YouTube",
                category = AppCategory.VIDEO.name,
                policy = AppPolicy.BLOCKED.name,
                dailyLimitMinutes = 30L,
                lockedEssential = false
            ),
            AppRule(
                userId = userId,
                packageName = PKG_SNAPCHAT,
                appLabel = "Snapchat",
                category = AppCategory.SOCIAL.name,
                policy = AppPolicy.BLOCKED.name,
                dailyLimitMinutes = 15L,
                lockedEssential = false
            ),
            AppRule(
                userId = userId,
                packageName = PKG_TWITTER,
                appLabel = "X (Twitter)",
                category = AppCategory.SOCIAL.name,
                policy = AppPolicy.BLOCKED.name,
                dailyLimitMinutes = 15L,
                lockedEssential = false
            )
        )
    }

    fun getLaunchableInstalledApps(context: Context): List<InstalledAppInfo> {
        return try {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(intent, 0)
            resolved.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                InstalledAppInfo(pkg, label)
            }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun launchGemini(context: Context): Boolean {
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(PKG_GEMINI)
        return try {
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                true
            } else {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(browserIntent)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun launchDialer(context: Context): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchCameraApp(context: Context): Boolean {
        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
