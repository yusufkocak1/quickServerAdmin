package com.quickserveradmin.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.quickserveradmin.data.MonitoringSettings
import com.quickserveradmin.data.Server
import com.quickserveradmin.data.Shortcut
import com.quickserveradmin.data.ShortcutType
import com.quickserveradmin.ssh.OwnerKind
import com.quickserveradmin.ssh.ProcessOwner
import com.quickserveradmin.ssh.ProcessSnapshot
import com.quickserveradmin.ssh.ProcessUsage
import com.quickserveradmin.ssh.ServerStats
import com.quickserveradmin.ui.components.Tone
import com.quickserveradmin.ui.lock.LockScreen
import com.quickserveradmin.ui.lock.LockUiState
import com.quickserveradmin.ui.server.ConnectionState
import com.quickserveradmin.ui.server.DashboardContent
import com.quickserveradmin.ui.server.DashboardTool
import com.quickserveradmin.ui.server.ProcessesContent
import com.quickserveradmin.ui.servers.ServerHealth
import com.quickserveradmin.ui.servers.ServerListContent
import com.quickserveradmin.ui.theme.QsaTheme
import com.quickserveradmin.ui.theme.AppStyle
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val servers = listOf(
        Server(
            id = "1", name = "Prod VDS", host = "185.12.40.7", username = "root",
            shortcuts = listOf(
                Shortcut(name = "Portainer", type = ShortcutType.PORTAINER, url = "https://localhost:9443", useTunnel = true),
                Shortcut(name = "Jenkins", type = ShortcutType.JENKINS, url = "https://ci.example.com"),
                Shortcut(name = "Grafana", type = ShortcutType.GRAFANA, url = "http://185.12.40.7:3000"),
            ),
            monitoring = MonitoringSettings(enabled = true),
        ),
        Server(id = "2", name = "Staging", host = "staging.example.com", port = 2222, username = "deploy"),
        Server(id = "3", name = "Yedek sunucu", host = "10.0.0.5", username = "admin"),
    )

    private fun capture(name: String, dark: Boolean = false, style: AppStyle = AppStyle.VIVID, content: @Composable () -> Unit) {
        compose.setContent {
            QsaTheme(style = style, darkOverride = dark, useDynamicColor = false) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.onRoot().captureRoboImage("${System.getProperty("roborazzi.output.dir")}/$name.png")
    }

    private val health = mapOf(
        "1" to ServerHealth("Çevrimiçi", Tone.SUCCESS),
        "2" to ServerHealth("Disk %92", Tone.WARNING),
        "3" to ServerHealth("Erişilemiyor", Tone.DANGER),
    )

    private fun styleSet(style: AppStyle, prefix: String) {
        capture("${prefix}_1_list", style = style) {
            ServerListContent(servers, health, {}, {}, {}, {}, {})
        }
        capture("${prefix}_2_dashboard", style = style) { DashboardSample() }
        capture("${prefix}_3_dashboard_dark", dark = true, style = style) { DashboardSample() }
    }

    @Test
    fun styleVividList() = capture("style_vivid_1_list", style = AppStyle.VIVID) { ServerListContent(servers, health, {}, {}, {}, {}, {}) }

    @Test
    fun styleVividDashboard() = capture("style_vivid_2_dashboard", style = AppStyle.VIVID) { DashboardSample() }

    @Test
    fun styleVividDark() = capture("style_vivid_3_dashboard_dark", dark = true, style = AppStyle.VIVID) { DashboardSample() }

    @Test
    fun styleYouList() = capture("style_you_1_list", style = AppStyle.MATERIAL_YOU) { ServerListContent(servers, health, {}, {}, {}, {}, {}) }

    @Test
    fun styleYouDashboard() = capture("style_you_2_dashboard", style = AppStyle.MATERIAL_YOU) { DashboardSample() }

    @Test
    fun styleYouDark() = capture("style_you_3_dashboard_dark", dark = true, style = AppStyle.MATERIAL_YOU) { DashboardSample() }

    @Test
    fun styleCorporateList() = capture("style_corporate_1_list", style = AppStyle.CORPORATE) { ServerListContent(servers, health, {}, {}, {}, {}, {}) }

    @Test
    fun styleCorporateDashboard() = capture("style_corporate_2_dashboard", style = AppStyle.CORPORATE) { DashboardSample() }

    @Test
    fun styleCorporateDark() = capture("style_corporate_3_dashboard_dark", dark = true, style = AppStyle.CORPORATE) { DashboardSample() }

    @Test
    fun styleMidnightList() = capture("style_midnight_1_list", style = AppStyle.MIDNIGHT) { ServerListContent(servers, health, {}, {}, {}, {}, {}) }

    @Test
    fun styleMidnightDashboard() = capture("style_midnight_2_dashboard", style = AppStyle.MIDNIGHT) { DashboardSample() }

    @Test
    fun styleMidnightTerminal() = themedTerminal("style_midnight_3_terminal", AppStyle.MIDNIGHT)

    @Test
    fun styleMidnightLock() = capture("style_midnight_4_lock", style = AppStyle.MIDNIGHT) { LockScreen(LockUiState(), {}, {}) }

    @Test
    fun styleMatrixList() = capture("style_matrix_1_list", style = AppStyle.MATRIX) { ServerListContent(servers, health, {}, {}, {}, {}, {}) }

    @Test
    fun styleMatrixDashboard() = capture("style_matrix_2_dashboard", style = AppStyle.MATRIX) { DashboardSample() }

    @Test
    fun styleMatrixTerminal() = themedTerminal("style_matrix_3_terminal", AppStyle.MATRIX)

    private fun themedTerminal(name: String, style: AppStyle) {
        val (foreground, background) = com.quickserveradmin.ui.server.terminalColorsFor(style)
        com.quickserveradmin.terminal.Palette.foreground = foreground
        com.quickserveradmin.terminal.Palette.background = background
        val session = FakeSession(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        session.show(
            "\u001b[1;32mroot@prod-vds\u001b[0m:\u001b[1;34m~\u001b[0m# docker ps --format 'table {{.Names}}  {{.Status}}'\r\n" +
                "NAMES            STATUS\r\nportainer        Up 3 days\r\njenkins          Up 3 days\r\nnginx            Up 12 hours\r\n" +
                "\u001b[1;32mroot@prod-vds\u001b[0m:\u001b[1;34m~\u001b[0m# uptime\r\n 19:42:11 up 13 days, 21:04,  1 user,  load average: 0.84, 0.66, 0.51\r\n" +
                "\u001b[1;32mroot@prod-vds\u001b[0m:\u001b[1;34m~\u001b[0m# ",
        )
        Thread.sleep(200)
        capture(name, style = style) {
            androidx.compose.foundation.layout.Column {
                com.quickserveradmin.ui.server.SessionTabs(count = 2, selected = 0, onSelect = {}, onClose = {}, onAdd = {})
                com.quickserveradmin.ui.server.TerminalView(shell = session, fontSize = 12f, onSizeChanged = { _, _ -> }, onRestart = {})
            }
        }
    }

    @Test
    fun serverList() = capture("01_server_list") {
        ServerListContent(
            servers = servers,
            health = mapOf("1" to ServerHealth("Çevrimiçi", Tone.SUCCESS), "2" to ServerHealth("Disk %92", Tone.WARNING), "3" to ServerHealth("Erişilemiyor", Tone.DANGER)),
            onAdd = {}, onEdit = {}, onOpen = {}, onSettings = {}, onDelete = {},
        )
    }

    @Test
    fun serverListDark() = capture("02_server_list_dark", dark = true) {
        ServerListContent(
            servers = servers,
            health = mapOf("1" to ServerHealth("Çevrimiçi", Tone.SUCCESS)),
            onAdd = {}, onEdit = {}, onOpen = {}, onSettings = {}, onDelete = {},
        )
    }

    @Test
    fun emptyServerList() = capture("03_empty") {
        ServerListContent(emptyList(), emptyMap(), {}, {}, {}, {}, {})
    }

    @Test
    fun lock() = capture("04_lock") { LockScreen(LockUiState(), {}, {}) }

    @Test
    fun dashboardLight() = capture("05_dashboard") { DashboardSample() }

    @Test
    fun dashboardDark() = capture("06_dashboard_dark", dark = true) { DashboardSample() }

    private class FakeSession(scope: kotlinx.coroutines.CoroutineScope) : com.quickserveradmin.terminal.TerminalSession(60, 30, scope) {
        fun show(text: String) = feed(text.toCharArray(), text.length)
        override fun write(text: String) = Unit
        override suspend fun resizeRemote(cols: Int, rows: Int) = Unit
        override fun close() = Unit
    }

    @Test
    fun terminal() {
        val session = FakeSession(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        session.show(
            "\u001b[1;32mroot@prod-vds\u001b[0m:\u001b[1;34m~\u001b[0m# docker ps --format 'table {{.Names}}\\t{{.Status}}'\r\n" +
                "NAMES            STATUS\r\nportainer        Up 3 days\r\njenkins          Up 3 days\r\nnginx            Up 12 hours\r\n" +
                "\u001b[1;32mroot@prod-vds\u001b[0m:\u001b[1;34m~\u001b[0m# df -h /\r\nFilesystem  Size  Used Avail Use% Mounted on\r\n/dev/sda1    80G   66G   14G  83% /\r\n" +
                "\u001b[1;32mroot@prod-vds\u001b[0m:\u001b[1;34m~\u001b[0m# ",
        )
        compose.mainClock.advanceTimeBy(100)
        Thread.sleep(200)
        capture("07_terminal") {
            androidx.compose.foundation.layout.Column {
                com.quickserveradmin.ui.server.SessionTabs(count = 2, selected = 0, onSelect = {}, onClose = {}, onAdd = {})
                com.quickserveradmin.ui.server.TerminalView(shell = session, fontSize = 12f, onSizeChanged = { _, _ -> }, onRestart = {})
            }
        }
    }

    @Test
    fun terminalSurvivesRepeatedResizes() {
        val session = FakeSession(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        compose.setContent {
            QsaTheme(darkOverride = false, useDynamicColor = false) {
                com.quickserveradmin.ui.server.TerminalView(shell = session, fontSize = 12f, onSizeChanged = { _, _ -> }, onRestart = {})
            }
        }
        repeat(40) { round ->
            session.resize(60, if (round % 2 == 0) 12 else 30)
            session.show("satır $round\r\n".repeat(5))
            Thread.sleep(25)
            compose.waitForIdle()
        }
    }

    @Test
    fun snippets() {
        val repository = com.quickserveradmin.data.SnippetRepository(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val deadline = System.currentTimeMillis() + 5_000
        while (repository.snippets.value.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(50)
        capture("08_snippets") { com.quickserveradmin.ui.settings.SnippetsScreen(repository, onBack = {}) }
    }

    private val sampleTools = listOf(
        DashboardTool("Terminal", "SSH oturumu", Icons.Default.Terminal) {},
        DashboardTool("Dosyalar", "SFTP gezgini", Icons.Default.Folder) {},
        DashboardTool("Servisler", "systemd", androidx.compose.material.icons.Icons.Default.Settings) {},
        DashboardTool("Port yönlendirme", "SSH tünelleri", androidx.compose.material.icons.Icons.Default.Share) {},
    )

    @Test
    fun dashboardIdleLikeDevice() = capture("09_dashboard_idle") {
        DashboardContent(
            server = Server(
                id = "k", name = "Kocak.net.tr", host = "195.85.207.116", username = "root",
                shortcuts = listOf(
                    Shortcut(name = "Portainer", type = ShortcutType.PORTAINER, url = "https://portainer.kocak.net.tr"),
                    Shortcut(name = "Hub", type = ShortcutType.PROXY_MANAGER, url = "http://195.85.207.116:81"),
                    Shortcut(name = "Jenkins", type = ShortcutType.JENKINS, url = "https://jenkins.kocak.net.tr", useTunnel = true),
                ),
            ),
            connection = ConnectionState.Idle,
            stats = null,
            reachabilityMillis = 9,
            reachabilityChecked = true,
            tools = sampleTools,
            onConnect = {}, onTrust = {}, onSaveShortcut = {}, onDeleteShortcut = {}, onOpenShortcut = {}, onOpenShortcutWeb = {}, onOpenProcesses = {},
        )
    }

    private val processSnapshot = ProcessSnapshot(
        cpuPercent = 23.4, cpus = 4, memTotal = 9_400_000_000, memAvailable = 4_100_000_000, swapTotal = 2_000_000_000, swapFree = 1_700_000_000,
        processes = listOf(
            processUsage(1201, "java", "jenkins", ProcessOwner(OwnerKind.CONTAINER, "jenkins"), 12.6, 1_480_000_000),
            processUsage(1310, "postgres", "999", ProcessOwner(OwnerKind.CONTAINER, "app-database"), 3.1, 210_000_000),
            processUsage(1311, "postgres", "999", ProcessOwner(OwnerKind.CONTAINER, "app-database"), 1.4, 95_000_000),
            processUsage(1402, "grafana", "472", ProcessOwner(OwnerKind.CONTAINER, "grafana"), 0.8, 164_000_000),
            processUsage(812, "dockerd", "root", ProcessOwner(OwnerKind.SERVICE, "docker"), 1.9, 118_000_000),
            processUsage(640, "sshd", "root", ProcessOwner(OwnerKind.SERVICE, "ssh"), 0.2, 9_000_000),
            processUsage(2207, "htop", "root", ProcessOwner(OwnerKind.PROCESS, "htop"), 0.4, 6_000_000),
        ),
    )

    private fun processUsage(pid: Int, name: String, user: String, owner: ProcessOwner, cpu: Double, memory: Long) =
        ProcessUsage(pid, name, user, "/usr/bin/$name", owner, cpu, memory, 0)

    @Test
    fun processes() = capture("10_processes", style = AppStyle.CORPORATE) { ProcessesContent(processSnapshot, null, false, {}, {}, {}) }

    @Composable
    private fun DashboardSample() {
        DashboardContent(
            server = servers.first(),
            connection = ConnectionState.Connected("SHA256:abc"),
            stats = Result.success(
                ServerStats("prod-vds", "Ubuntu 24.04.1 LTS", 0.84, 4, 8_000_000_000, 2_600_000_000, 80_000_000_000, 66_000_000_000, 1_200_000, 9),
            ),
            reachabilityMillis = 38,
            reachabilityChecked = true,
            tools = sampleTools,
            onConnect = {}, onTrust = {}, onSaveShortcut = {}, onDeleteShortcut = {}, onOpenShortcut = {}, onOpenShortcutWeb = {}, onOpenProcesses = {},
        )
    }
}
