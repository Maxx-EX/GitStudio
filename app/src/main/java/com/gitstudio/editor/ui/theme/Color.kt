package com.gitstudio.editor.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 配色思路：
 * · 底色不用纯白，用带一点冷调的 #F5F7F9，长时间看代码不刺眼
 * · 主色是低饱和雾蓝，强调但不抢眼
 * · 文本不用纯黑，用 #2B3037，降低对比度疲劳
 * · 差异色也都降饱和：新增苔绿、删除陶土红
 */
object Ink {
    val Background = Color(0xFFF5F7F9)
    val BackgroundSoft = Color(0xFFEFF2F5)
    val Surface = Color(0xFFFDFDFE)
    val SurfaceRaised = Color(0xFFFFFFFF)
    val SurfaceSunken = Color(0xFFEDF0F4)
    val Divider = Color(0xFFE3E7EC)

    val Primary = Color(0xFF4E7093)
    val PrimaryDeep = Color(0xFF3E5C7A)
    val PrimarySoft = Color(0xFFE6EDF4)
    val Secondary = Color(0xFF6F9282)
    val SecondarySoft = Color(0xFFE8F0EC)
    val Accent = Color(0xFFB08A57)
    val AccentSoft = Color(0xFFF5EDE1)

    val Text = Color(0xFF2B3037)
    val TextSecondary = Color(0xFF68717C)
    val TextTertiary = Color(0xFF98A1AC)

    val Added = Color(0xFF4F8065)
    val AddedBg = Color(0xFFEAF2EC)
    val Removed = Color(0xFFA9695F)
    val RemovedBg = Color(0xFFF7ECEA)
    val Hunk = Color(0xFF7A7F9B)

    val Warning = Color(0xFF9C7B3C)
    val WarningBg = Color(0xFFF8F1E2)
    val Danger = Color(0xFFA85C52)
}

object InkDark {
    val Background = Color(0xFF14171C)
    val BackgroundSoft = Color(0xFF181C22)
    val Surface = Color(0xFF1C2027)
    val SurfaceRaised = Color(0xFF222731)
    val SurfaceSunken = Color(0xFF171B21)
    val Divider = Color(0xFF2B313A)

    val Primary = Color(0xFF8FAFCE)
    val PrimaryDeep = Color(0xFFA9C4DE)
    val PrimarySoft = Color(0xFF26313D)
    val Secondary = Color(0xFF8FB4A2)
    val SecondarySoft = Color(0xFF25322C)
    val Accent = Color(0xFFD0A970)
    val AccentSoft = Color(0xFF33291C)

    val Text = Color(0xFFD6DBE2)
    val TextSecondary = Color(0xFF9AA3AE)
    val TextTertiary = Color(0xFF6E7884)

    val Added = Color(0xFF8FBF9F)
    val AddedBg = Color(0xFF1F2C24)
    val Removed = Color(0xFFCF9188)
    val RemovedBg = Color(0xFF2F2222)
    val Hunk = Color(0xFF8A90AC)

    val Warning = Color(0xFFD5B173)
    val WarningBg = Color(0xFF2E271A)
    val Danger = Color(0xFFCF8A80)
}

/** 护眼模式：暖白纸感 */
object InkEye {
    val Background = Color(0xFFF4F1E9)
    val BackgroundSoft = Color(0xFFEDE9DF)
    val Surface = Color(0xFFFBF8F1)
    val SurfaceRaised = Color(0xFFFDFBF5)
    val SurfaceSunken = Color(0xFFEBE6DA)
    val Divider = Color(0xFFDED8C9)

    val Primary = Color(0xFF5B6E5A)
    val PrimaryDeep = Color(0xFF48584A)
    val PrimarySoft = Color(0xFFE4E8DC)
    val Secondary = Color(0xFF7C8A63)
    val SecondarySoft = Color(0xFFE9EBDA)
    val Accent = Color(0xFF9C7E4E)
    val AccentSoft = Color(0xFFF1E7D2)

    val Text = Color(0xFF35322B)
    val TextSecondary = Color(0xFF6C6759)
    val TextTertiary = Color(0xFF9A9484)

    val Added = Color(0xFF5B7D57)
    val AddedBg = Color(0xFFE8EEDF)
    val Removed = Color(0xFFA0665A)
    val RemovedBg = Color(0xFFF3E7E1)
    val Hunk = Color(0xFF8A8468)

    val Warning = Color(0xFF96773F)
    val WarningBg = Color(0xFFF2EAD6)
    val Danger = Color(0xFF9E5B4E)
}