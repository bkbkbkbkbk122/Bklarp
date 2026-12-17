package com.baryal.invention

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import android.content.Intent
import com.baryal.invention.core.Prefs
import com.baryal.invention.ui.screens.TERMS_VERSION
import com.baryal.invention.ui.screens.WelcomeScreen
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.baryal.invention.core.Notifications
import com.baryal.invention.core.Shell
import com.baryal.invention.ui.components.LiquidBackground
import com.baryal.invention.ui.screens.CodeScreen
import com.baryal.invention.ui.screens.FloatingTabBar
import com.baryal.invention.ui.screens.HomeScreen
import com.baryal.invention.ui.screens.PerformanceScreen
import com.baryal.invention.ui.screens.ShieldScreen
import com.baryal.invention.ui.screens.ToolPage
import com.baryal.invention.ui.screens.ToolsScreen
import com.baryal.invention.ui.theme.BaryalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShare(intent)
        setContent {
            BaryalTheme {
                var accepted by remember { mutableStateOf(Prefs.acceptedTerms.value >= TERMS_VERSION) }
                if (accepted) AppRoot()
                else LiquidBackground { WelcomeScreen { accepted = true } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Links shared to the app open in Link Checker. */
    private fun handleShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            Inbox.sharedLink.value = Regex("https?://\\S+").find(text)?.value ?: text.trim()
        }
    }

    override fun onResume() {
        super.onResume()
        Shell.refresh()
    }
}

/** Things handed to the app from outside (shared links). */
object Inbox {
    val sharedLink = MutableStateFlow<String?>(null)
}

object Tabs {
    const val HOME = 0
    const val SHIELD = 1
    const val SPEED = 2
    const val CODE = 3
    const val TOOLS = 4
}

@Composable
fun AppRoot() {
    var tab by rememberSaveable { mutableIntStateOf(Tabs.HOME) }
    var toolPage by rememberSaveable { mutableStateOf(ToolPage.HUB.name) }

    // Ask for notifications once so daily scan results can reach you.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !Notifications.canPost(context)) {
            notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    BackHandler(enabled = tab == Tabs.TOOLS && toolPage != ToolPage.HUB.name) { toolPage = ToolPage.HUB.name }
    BackHandler(enabled = tab != Tabs.HOME && !(tab == Tabs.TOOLS && toolPage != ToolPage.HUB.name)) { tab = Tabs.HOME }

    val openTool: (ToolPage) -> Unit = { p ->
        toolPage = p.name
        tab = Tabs.TOOLS
    }
    val shared by Inbox.sharedLink.collectAsState()
    LaunchedEffect(shared) {
        if (shared != null) openTool(ToolPage.LINK)
    }

    LiquidBackground {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(260)) + scaleIn(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.97f))
                    .togetherWith(fadeOut(tween(160)))
            },
            label = "tabs",
            modifier = Modifier.fillMaxSize(),
        ) { t ->
            when (t) {
                Tabs.HOME -> HomeScreen(onTab = { tab = it }, onTool = openTool)
                Tabs.SHIELD -> ShieldScreen()
                Tabs.SPEED -> PerformanceScreen(onTool = openTool)
                Tabs.CODE -> CodeScreen()
                else -> ToolsScreen(
                    page = ToolPage.valueOf(toolPage),
                    onPage = { toolPage = it.name },
                )
            }
        }
        Box(Modifier.align(Alignment.BottomCenter)) {
            FloatingTabBar(selected = tab, onSelect = { tab = it; if (it == Tabs.TOOLS) toolPage = ToolPage.HUB.name })
        }
    }
}
