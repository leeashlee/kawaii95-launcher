package app.kawaii95.launcher.lock

import app.kawaii95.launcher.components.SafeArea
import app.kawaii95.launcher.util.Keypad
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.kawaii95.launcher.Background
import app.kawaii95.launcher.components.BevelButton
import app.kawaii95.launcher.components.ControlIcons
import app.kawaii95.launcher.components.PixelAssetImage
import app.kawaii95.launcher.components.PixelGrid
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.cached
import app.kawaii95.launcher.components.cachedWithMargin
import app.kawaii95.launcher.components.dottedRing
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.components.win95Box
import app.kawaii95.launcher.home.ClockWindow
import app.kawaii95.launcher.lock.LockActivity.Focus
import app.kawaii95.launcher.programs.AppEntry
import app.kawaii95.launcher.status.StatusStrip
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px

/** Layout from design/reference/Lock.dc.html. */
@Composable
fun LockScreen(lock: LockActivity, pet: String, wallpaper: String?, topSpace: Int) {
    Box(Modifier.fillMaxSize()) {
        Background(wallpaper, Modifier.fillMaxSize().cached())
        // Clear of a camera hole and an on-screen navigation bar; the wallpaper runs behind them.
        SafeArea(topSpace) { Column(Modifier.fillMaxSize()) {
            StatusStrip(label = "♥ kawaii95", showTime = false)
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(K95Size.SCREEN_PADDING.px),
                verticalArrangement = Arrangement.spacedBy(K95Size.WINDOW_GAP.px),
            ) {
                // A fresh clock each time the screen comes back on (its minute timer may have slept).
                key(lock.wake) { ClockWindow(pet, title = "♥ lock.exe") }
                InboxWindow(lock)
                Spacer(Modifier.weight(1f))
                WelcomeWindow(lock)
                BottomRow(lock)
            }
        } }
    }
}

private const val INBOX_ROWS = 3

@Composable
private fun InboxWindow(lock: LockActivity) {
    val t = LocalK95.current
    val context = LocalContext.current
    val counts by LockInbox.counts.collectAsState()
    val allowed = remember(lock.wake) { LockInbox.allowed(context) }
    val rows = counts.entries.sortedByDescending { it.value }
    Win95Window("✉ inbox", t.bar2, modifier = Modifier.cachedWithMargin()) {
        Column(
            Modifier.fillMaxWidth().padding(start = 12.px, end = 12.px, top = 8.px, bottom = 10.px),
            verticalArrangement = Arrangement.spacedBy(6.px),
        ) {
            when {
                !allowed -> Note("Allow Notification access in Settings › Permissions to see counts here.")
                rows.isEmpty() -> Note("no new messages ♥")
                else -> {
                    rows.take(INBOX_ROWS).forEach { (pkg, n) -> InboxRow(pkg, n, lock.apps) }
                    val more = rows.size - INBOX_ROWS
                    if (more > 0) Note("+ $more more app${if (more == 1) "" else "s"}")
                    Note("message text stays hidden until unlocked")
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    val t = LocalK95.current
    BasicText(text, style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink, lineHeightPx = 26))
}

@Composable
private fun InboxRow(pkg: String, count: Int, apps: List<AppEntry>) {
    val t = LocalK95.current
    val context = LocalContext.current
    val app = apps.firstOrNull { it.component.packageName == pkg }
    val label = app?.label ?: remember(pkg) {
        runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }
    val icon = if (t.id == "girly") app?.iconGirly else app?.iconCamp
    Row(
        Modifier
            .fillMaxWidth()
            .win95Box(t.ground, t.bevel, t.bevel, bevel = 0)
            .padding(horizontal = 8.px, vertical = 6.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.px),
    ) {
        if (icon != null) {
            PixelAssetImage(icon, 32, 32, Modifier.size(32.px))
        } else {
            Box(
                Modifier.size(32.px).win95Box(t.bar1, t.ink, t.bevel, bevel = 0),
                contentAlignment = Alignment.Center,
            ) {
                val letter = label.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"
                BasicText(letter, style = k95Text(K95Fonts.numbers, 30, t.ink))
            }
        }
        BasicText(
            label,
            style = k95Text(K95Fonts.body, K95Size.BODY, t.ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        BasicText("$count", style = k95Text(K95Fonts.numbers, 32, t.ink))
    }
}

@Composable
private fun WelcomeWindow(lock: LockActivity) {
    val t = LocalK95.current
    Win95Window("✿ welcome to kawaii95", t.selected) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.px, end = 16.px, top = 12.px, bottom = 14.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.px),
        ) {
            PixelGrid(KEY, t.ink, t.ink, scale = 4)
            Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
                BasicText(
                    Keypad.hint("Press OK", "Tap unlock") + " to log on." + if (lock.secure) "\nYour PIN is asked next." else "",
                    style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink, lineHeightPx = 28),
                )
                BevelButton(Keypad.hint("OK · unlock", "unlock"), focused = Keypad.present && lock.focus == Focus.Unlock, onClick = { lock.activate(Focus.Unlock) })
            }
        }
    }
}

@Composable
private fun BottomRow(lock: LockActivity) {
    val t = LocalK95.current
    Row(
        Modifier.fillMaxWidth().padding(bottom = K95Size.DROP_SHADOW.px),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Square("Flash", ControlIcons.Flash, Keypad.present && lock.focus == Focus.Flash, lit = lock.torchOn) { lock.activate(Focus.Flash) }
        // Touch-only: the two buttons say it all.
        if (Keypad.present) BasicText(
            "hold # · flash\ncamera key · camera",
            style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink, lineHeightPx = 28).copy(textAlign = TextAlign.Center),
            // A paper plate, so the hint stays readable on any wallpaper.
            modifier = Modifier
                .padding(bottom = 6.px)
                .win95Box(t.ground, t.bevel, t.bevel, raised = false, border = 1, bevel = 2)
                .padding(horizontal = 10.px, vertical = 6.px),
        )
        Square("Camera", CAMERA, Keypad.present && lock.focus == Focus.Camera, lit = false) { lock.activate(Focus.Camera) }
    }
}

/** The Flash and Camera squares: raised paper buttons, yellow while on. */
@Composable
private fun Square(label: String, icon: List<String>, focused: Boolean, lit: Boolean, onClick: () -> Unit) {
    val t = LocalK95.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = pressed || lit
    Column(
        Modifier
            .width(84.px)
            .heightIn(min = 76.px)
            .dottedRing(focused || pressed, t.ring)
            .win95Box(
                fill = when {
                    down -> t.pressed
                    focused -> t.selected
                    else -> t.paper
                },
                ink = t.ink,
                shade = t.bevel,
                raised = !down,
                dropShadow = if (down) 0 else K95Size.DROP_SHADOW,
            )
            .clickable(source, indication = null, onClick = onClick)
            .padding(vertical = 8.px)
            .then(if (down) Modifier.offset(1.px, 1.px) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.px),
    ) {
        PixelGrid(icon, t.ink, t.ink, scale = 3)
        BasicText(label, style = k95Text(K95Fonts.title, K95Size.SMALL, t.ink))
    }
}

/** 12×12 pixel icons from design/reference/Lock.dc.html. */
private val KEY = listOf(
    "............",
    "............",
    "..####......",
    ".#....#.....",
    ".#.##.######",
    ".#....#..#.#",
    "..####...#.#",
    "............",
    "............",
    "............",
    "............",
    "............",
)

private val CAMERA = listOf(
    "............",
    "....####....",
    ".##########.",
    ".#........#.",
    ".#..####..#.",
    ".#.#....#.#.",
    ".#.#....#.#.",
    ".#..####..#.",
    ".#........#.",
    ".##########.",
    "............",
    "............",
)
