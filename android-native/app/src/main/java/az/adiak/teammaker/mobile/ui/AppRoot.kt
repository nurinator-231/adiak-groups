package az.adiak.teammaker.mobile.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import az.adiak.teammaker.mobile.container
import az.adiak.teammaker.mobile.i18n.I18n
import az.adiak.teammaker.mobile.ui.chat.ChatListScreen
import az.adiak.teammaker.mobile.ui.chat.ChatThreadScreen
import az.adiak.teammaker.mobile.ui.chat.ChatViewModel
import az.adiak.teammaker.mobile.ui.chat.ChatViewModelFactory
import az.adiak.teammaker.mobile.ui.components.ChatBubbleIcon
import az.adiak.teammaker.mobile.ui.components.EmptyBlock
import az.adiak.teammaker.mobile.ui.components.LoadingBlock
import az.adiak.teammaker.mobile.ui.groups.GroupsScreen
import az.adiak.teammaker.mobile.ui.home.HomeScreen
import az.adiak.teammaker.mobile.ui.login.LoginScreen
import az.adiak.teammaker.mobile.ui.notifications.NotificationsScreen
import az.adiak.teammaker.mobile.ui.onboarding.PickClassScreen
import az.adiak.teammaker.mobile.ui.onboarding.SetPasswordScreen
import az.adiak.teammaker.mobile.ui.profile.ProfileScreen
import az.adiak.teammaker.mobile.ui.theme.Adiak
import az.adiak.teammaker.mobile.ui.theme.AdiakTheme
import az.adiak.teammaker.mobile.ui.tools.ToolsScreen
import az.adiak.teammaker.mobile.ui.tools.ToolsState
import az.adiak.teammaker.mobile.ui.tools.ToolsTicker

@Composable
fun AppRoot(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    AdiakTheme(mode = state.theme) {
        val colors = Adiak.colors
        val snackbar = remember { SnackbarHostState() }

        LaunchedEffect(state.toast) {
            val message = state.toast
            if (message != null) {
                snackbar.showSnackbar(message)
                viewModel.dismissToast()
            }
        }

        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.background,
        ) {
            when (val screen = state.screen) {
                is Screen.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingBlock(text = "")
                }

                is Screen.Login -> LoginScreen(
                    screen = screen,
                    lang = state.lang,
                    onLang = viewModel::setLang,
                    onLogin = viewModel::login,
                )

                is Screen.SetPassword -> SetPasswordScreen(
                    screen = screen,
                    onSubmit = viewModel::submitPassword,
                )

                is Screen.PickClass -> PickClassScreen(
                    screen = screen,
                    onPick = viewModel::chooseClass,
                )

                is Screen.Fatal -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.layout.Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp),
                    ) {
                        EmptyBlock(
                            title = I18n.t("Log out"),
                            body = screen.message,
                        )
                        TextButton(onClick = viewModel::logout) { Text(I18n.t("Log in")) }
                    }
                }

                is Screen.Main -> MainScaffold(
                    state = state,
                    screen = screen,
                    viewModel = viewModel,
                    snackbar = snackbar,
                )
            }
        }
    }
}

@Composable
private fun MainScaffold(
    state: UiState,
    screen: Screen.Main,
    viewModel: AppViewModel,
    snackbar: SnackbarHostState,
) {
    val colors = Adiak.colors
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showNotes by rememberSaveable { mutableStateOf(false) }
    var createGroup by remember { mutableStateOf(false) }
    val tools = remember { ToolsState() }
    val unread = screen.notes.count { it.unread }
    val context = LocalContext.current
    val chatVm: ChatViewModel = viewModel(factory = ChatViewModelFactory(context.applicationContext.container))
    val chatState by chatVm.state.collectAsStateWithLifecycle()

    ToolsTicker(tools)

    LaunchedEffect(screen.snapshot.me.id, tab) {
        chatVm.bind(screen.snapshot)
    }

    LaunchedEffect(showNotes) {
        if (showNotes) viewModel.loadNotes()
    }

    if (showNotes) {
        NotificationsScreen(
            notes = screen.notes,
            busy = screen.notesBusy,
            onBack = { showNotes = false },
            onRead = viewModel::markNotesRead,
        )
        return
    }

    if (chatState.thread != null) {
        ChatThreadScreen(
            vm = chatVm,
            repo = context.applicationContext.container.repo,
            state = chatState,
            me = screen.snapshot.me,
            onBack = chatVm::close,
        )
        return
    }

    val tabs = listOf(
        I18n.t("Home") to Icons.Filled.Home,
        I18n.t("Groups") to Icons.Filled.List,
        I18n.t("Chat") to ChatBubbleIcon,
        I18n.t("Tools") to Icons.Filled.Build,
        I18n.t("Profile") to Icons.Filled.Person,
    )

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
                tabs.forEachIndexed { index, (label, icon: ImageVector) ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = {
                            if (index == 2 && chatState.unreadTotal > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = colors.danger, contentColor = colors.onPrimary) {
                                            Text(if (chatState.unreadTotal > 9) "9+" else chatState.unreadTotal.toString())
                                        }
                                    },
                                ) { Icon(icon, contentDescription = label) }
                            } else {
                                Icon(icon, contentDescription = label)
                            }
                        },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.navActiveText,
                            selectedTextColor = colors.primaryText,
                            indicatorColor = colors.navActiveBg,
                            unselectedIconColor = colors.secondary,
                            unselectedTextColor = colors.secondary,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> HomeScreen(
                    snapshot = screen.snapshot,
                    activeClass = screen.activeClass,
                    refreshing = screen.refreshing,
                    offline = screen.offline,
                    unreadCount = unread,
                    onRefresh = viewModel::refresh,
                    onOpenGroups = { tab = 1 },
                    onOpenNotes = { showNotes = true },
                    onCreateGroup = { createGroup = true; tab = 1 },
                )

                1 -> GroupsScreen(
                    snapshot = screen.snapshot,
                    activeClass = screen.activeClass,
                    onJoin = viewModel::requestJoin,
                    onCancel = viewModel::cancelRequest,
                    onLeave = viewModel::leaveGroup,
                    onCreate = viewModel::createGroup,
                    openCreate = createGroup,
                    onOpenConsumed = { createGroup = false },
                )

                2 -> ChatListScreen(
                    state = chatState,
                    me = screen.snapshot.me,
                    onOpen = chatVm::open,
                )

                3 -> ToolsScreen(
                    snapshot = screen.snapshot,
                    activeClass = screen.activeClass,
                    state = tools,
                )

                else -> ProfileScreen(
                    snapshot = screen.snapshot,
                    activeClass = screen.activeClass,
                    theme = state.theme,
                    lang = state.lang,
                    onTheme = viewModel::setTheme,
                    onLang = viewModel::setLang,
                    onLogout = viewModel::logout,
                    onUpdateName = viewModel::updateName,
                    onAvatar = viewModel::updateAvatar,
                    onRemoveAvatar = viewModel::removeAvatar,
                    onChangePassword = viewModel::changePassword,
                )
            }
        }
    }
}
