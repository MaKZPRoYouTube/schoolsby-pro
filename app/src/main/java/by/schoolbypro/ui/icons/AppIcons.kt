package by.schoolbypro.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Scholar icon set. Thin, rounded, SF Symbols-like geometry drawn from the
 * MIT-licensed Lucide set, converted to [ImageVector]s so the app no longer
 * depends on Material Symbols and can match iOS 27 visual weight exactly.
 */
object AppIcons {

    val Refresh: ImageVector by lazy {
        icon("Refresh", paths = listOf(
            "M3 12a9 9 0 0 1 9-9a9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5m5 4a9 9 0 0 1-9 9a9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5"
        ))
    }

    val OpenInNew: ImageVector by lazy {
        icon("OpenInNew", paths = listOf(
            "M15 3h6v6m-11 5L21 3m-3 10v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"
        ))
    }

    val School: ImageVector by lazy {
        icon("School", paths = listOf(
            "M14 21v-3a2 2 0 0 0-4 0v3m8-16.067V21M4 6l7.106-3.79a2 2 0 0 1 1.788 0L20 6",
            "m6 11l-3.52 2.147a1 1 0 0 0-.48.854V19a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-5a1 1 0 0 0-.48-.853L18 11M6 4.933V21",
            "M 10.0 9.0 a 2.0 2.0 0 1 0 4.0 0 a 2.0 2.0 0 1 0 -4.0 0 Z"
        ))
    }

    val WarningAmber: ImageVector by lazy {
        icon("WarningAmber", paths = listOf(
            "m21.73 18l-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3M12 9v4m0 4h.01"
        ))
    }

    val Security: ImageVector by lazy {
        icon("Security", paths = listOf(
            "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
            "m9 12l2 2l4-4"
        ))
    }

    val Close: ImageVector by lazy {
        icon("Close", paths = listOf(
            "M18 6L6 18M6 6l12 12"
        ))
    }

    val MenuBook: ImageVector by lazy {
        icon("MenuBook", paths = listOf(
            "M12 5v16m8.001-2A2 2 0 0 0 22 17V5a2 2 0 0 0-1.999-2L16 3.002A5 5 0 0 0 12 5a5 5 0 0 0-4-2H4a2 2 0 0 0-2 2v12a2 2 0 0 0 1.999 2H8a5 5 0 0 1 4 2a5 5 0 0 1 4-2z"
        ))
    }

    val KeyboardArrowRight: ImageVector by lazy {
        icon("KeyboardArrowRight", paths = listOf(
            "m9 18l6-6l-6-6"
        ))
    }

    val Newspaper: ImageVector by lazy {
        icon("Newspaper", paths = listOf(
            "M15 18h-5m8-4h-8m-6 8h16a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2H8a2 2 0 0 0-2 2v16a2 2 0 0 1-4 0v-9a2 2 0 0 1 2-2h2",
            "M 11.0 6.0 H 17.0 A 1.0 1.0 0 0 1 18.0 7.0 V 9.0 A 1.0 1.0 0 0 1 17.0 10.0 H 11.0 A 1.0 1.0 0 0 1 10.0 9.0 V 7.0 A 1.0 1.0 0 0 1 11.0 6.0 Z"
        ))
    }

    val Language: ImageVector by lazy {
        icon("Language", paths = listOf(
            "m5 8l6 6m-7 0l6-6l2-3M2 5h12M7 2h1m14 20l-5-10l-5 10m2-4h6"
        ))
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle", paths = listOf(
            "M 2.0 12.0 a 10.0 10.0 0 1 0 20.0 0 a 10.0 10.0 0 1 0 -20.0 0 Z",
            "m16 9l-5.5 5.5L8 12"
        ))
    }

    val CalendarToday: ImageVector by lazy {
        icon("CalendarToday", paths = listOf(
            "M8 2v3m8-3v3",
            "M 5.0 3.0 H 19.0 A 2.0 2.0 0 0 1 21.0 5.0 V 19.0 A 2.0 2.0 0 0 1 19.0 21.0 H 5.0 A 2.0 2.0 0 0 1 3.0 19.0 V 5.0 A 2.0 2.0 0 0 1 5.0 3.0 Z",
            "M3 9h18"
        ))
    }

    val Check: ImageVector by lazy {
        icon("Check", paths = listOf(
            "M20 6L9 17l-5-5"
        ))
    }

    val TableChart: ImageVector by lazy {
        icon("TableChart", paths = listOf(
            "M3 9h18M9 3v18",
            "M 5.0 3.0 H 19.0 A 2.0 2.0 0 0 1 21.0 5.0 V 19.0 A 2.0 2.0 0 0 1 19.0 21.0 H 5.0 A 2.0 2.0 0 0 1 3.0 19.0 V 5.0 A 2.0 2.0 0 0 1 5.0 3.0 Z"
        ))
    }

    val Person: ImageVector by lazy {
        icon("Person", paths = listOf(
            "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
            "M 8.0 7.0 a 4.0 4.0 0 1 0 8.0 0 a 4.0 4.0 0 1 0 -8.0 0 Z"
        ))
    }

    val Home: ImageVector by lazy {
        icon("Home", paths = listOf(
            "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8",
            "M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"
        ))
    }

    val CalendarMonth: ImageVector by lazy {
        icon("CalendarMonth", paths = listOf(
            "M8 2v3m8-3v3",
            "M 5.0 3.0 H 19.0 A 2.0 2.0 0 0 1 21.0 5.0 V 19.0 A 2.0 2.0 0 0 1 19.0 21.0 H 5.0 A 2.0 2.0 0 0 1 3.0 19.0 V 5.0 A 2.0 2.0 0 0 1 5.0 3.0 Z",
            "M3 9h18M8 13h.01M12 13h.01M16 13h.01M8 17h.01M12 17h.01M16 17h.01"
        ))
    }

    val Assessment: ImageVector by lazy {
        icon("Assessment", paths = listOf(
            "M3 3v16a2 2 0 0 0 2 2h16m-3-4V9m-5 8V5M8 17v-3"
        ))
    }

    val Visibility: ImageVector by lazy {
        icon("Visibility", paths = listOf(
            "M2.062 12.348a1 1 0 0 1 0-.696a10.75 10.75 0 0 1 19.876 0a1 1 0 0 1 0 .696a10.75 10.75 0 0 1-19.876 0",
            "M 9.0 12.0 a 3.0 3.0 0 1 0 6.0 0 a 3.0 3.0 0 1 0 -6.0 0 Z"
        ))
    }

    val VisibilityOff: ImageVector by lazy {
        icon("VisibilityOff", paths = listOf(
            "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575a1 1 0 0 1 0 .696a10.8 10.8 0 0 1-1.444 2.49m-6.41-.679a3 3 0 0 1-4.242-4.242",
            "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151a1 1 0 0 1 0-.696a10.75 10.75 0 0 1 4.446-5.143M2 2l20 20"
        ))
    }

    val Today: ImageVector by lazy {
        icon("Today", paths = listOf(
            "M8 2v3m8-3v3",
            "M 5.0 3.0 H 19.0 A 2.0 2.0 0 0 1 21.0 5.0 V 19.0 A 2.0 2.0 0 0 1 19.0 21.0 H 5.0 A 2.0 2.0 0 0 1 3.0 19.0 V 5.0 A 2.0 2.0 0 0 1 5.0 3.0 Z",
            "M3 9h18M9 15l2 2l4-4"
        ))
    }

    val Sync: ImageVector by lazy {
        icon("Sync", paths = listOf(
            "M3 12a9 9 0 0 1 9-9a9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5m5 4a9 9 0 0 1-9 9a9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5"
        ))
    }

    val Schedule: ImageVector by lazy {
        icon("Schedule", paths = listOf(
            "M 2.0 12.0 a 10.0 10.0 0 1 0 20.0 0 a 10.0 10.0 0 1 0 -20.0 0 Z",
            "M12 6v6l4 2"
        ))
    }

    val PlayArrow: ImageVector by lazy {
        icon("PlayArrow", paths = listOf(
            "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z"
        ))
    }

    val Notifications: ImageVector by lazy {
        icon("Notifications", paths = listOf(
            "M10.268 21a2 2 0 0 0 3.464 0m-10.47-5.674A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326"
        ))
    }

    val Lock: ImageVector by lazy {
        icon("Lock", paths = listOf(
            "M 5.0 11.0 H 19.0 A 2.0 2.0 0 0 1 21.0 13.0 V 20.0 A 2.0 2.0 0 0 1 19.0 22.0 H 5.0 A 2.0 2.0 0 0 1 3.0 20.0 V 13.0 A 2.0 2.0 0 0 1 5.0 11.0 Z",
            "M7 11V7a5 5 0 0 1 10 0v4"
        ))
    }

    val LightMode: ImageVector by lazy {
        icon("LightMode", paths = listOf(
            "M 8.0 12.0 a 4.0 4.0 0 1 0 8.0 0 a 4.0 4.0 0 1 0 -8.0 0 Z",
            "M12 2v2m0 16v2M4.93 4.93l1.41 1.41m11.32 11.32l1.41 1.41M2 12h2m16 0h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"
        ))
    }

    val KeyboardArrowDown: ImageVector by lazy {
        icon("KeyboardArrowDown", paths = listOf(
            "m6 9l6 6l6-6"
        ))
    }

    val Info: ImageVector by lazy {
        icon("Info", paths = listOf(
            "M 2.0 12.0 a 10.0 10.0 0 1 0 20.0 0 a 10.0 10.0 0 1 0 -20.0 0 Z",
            "M12 16v-4m0-4h.01"
        ))
    }

    val DoneAll: ImageVector by lazy {
        icon("DoneAll", paths = listOf(
            "M18 6L7 17l-5-5m20-2l-7.5 7.5L13 16"
        ))
    }

    val DarkMode: ImageVector by lazy {
        icon("DarkMode", paths = listOf(
            "M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401"
        ))
    }

    val Campaign: ImageVector by lazy {
        icon("Campaign", paths = listOf(
            "M11 6a13 13 0 0 0 8.4-2.8A1 1 0 0 1 21 4v12a1 1 0 0 1-1.6.8A13 13 0 0 0 11 14H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z",
            "M6 14a12 12 0 0 0 2.4 7.2a2 2 0 0 0 3.2-2.4A8 8 0 0 1 10 14M8 6v8"
        ))
    }

    val Calculate: ImageVector by lazy {
        icon("Calculate", paths = listOf(
            "M 6.0 2.0 H 18.0 A 2.0 2.0 0 0 1 20.0 4.0 V 20.0 A 2.0 2.0 0 0 1 18.0 22.0 H 6.0 A 2.0 2.0 0 0 1 4.0 20.0 V 4.0 A 2.0 2.0 0 0 1 6.0 2.0 Z",
            "M8 6h8m0 8v4m0-8h.01M12 10h.01M8 10h.01M12 14h.01M8 14h.01M12 18h.01M8 18h.01"
        ))
    }

    val BugReport: ImageVector by lazy {
        icon("BugReport", paths = listOf(
            "M12 20v-9m2-4a4 4 0 0 1 4 4v3a6 6 0 0 1-12 0v-3a4 4 0 0 1 4-4zm.12-3.12L16 2",
            "M21 21a4 4 0 0 0-3.81-4M21 5a4 4 0 0 1-3.55 3.97M22 13h-4M3 21a4 4 0 0 1 3.81-4M3 5a4 4 0 0 0 3.55 3.97M6 13H2M8 2l1.88 1.88M9 7.13V6a3 3 0 1 1 6 0v1.13"
        ))
    }

    val BrightnessAuto: ImageVector by lazy {
        icon("BrightnessAuto", paths = listOf(
            "M12 2v2m2.837 12.385a6 6 0 1 1-7.223-7.222c.624-.147.97.66.715 1.248a4 4 0 0 0 5.26 5.259c.589-.255 1.396.09 1.248.715M16 12a4 4 0 0 0-4-4m7-3l-1.256 1.256M20 12h2"
        ))
    }

    val BatterySaver: ImageVector by lazy {
        icon("BatterySaver", paths = listOf(
            "m11 7l-3 5h4l-3 5m5.856-11H16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2.935M22 14v-4M5.14 18H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h2.936"
        ))
    }

    val KeyboardArrowLeft: ImageVector by lazy {
        icon("KeyboardArrowLeft", paths = listOf(
            "m15 18l-6-6l6-6"
        ))
    }

    val HelpOutline: ImageVector by lazy {
        icon("HelpOutline", paths = listOf(
            "M 2.0 12.0 a 10.0 10.0 0 1 0 20.0 0 a 10.0 10.0 0 1 0 -20.0 0 Z",
            "M9 9.5a3 2.5 0 0 1 6 0c0 2-2 2-3 3.5m0 4h.01"
        ))
    }

    val ExitToApp: ImageVector by lazy {
        icon("ExitToApp", paths = listOf(
            "m16 17l5-5l-5-5m5 5H9m0 9H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"
        ))
    }

    val ArrowForward: ImageVector by lazy {
        icon("ArrowForward", paths = listOf(
            "M5 12h14m-7-7l7 7l-7 7"
        ))
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack", autoMirror = true, paths = listOf(
            "m12 19l-7-7l7-7m7 7H5"
        ))
    }
}

private fun icon(name: String, autoMirror: Boolean = false, paths: List<String>): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror
    ).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
    }.build()
