package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.signOutUser
import com.example.core.AiraAppContainer
import com.example.presentation.ChatViewModel
import com.example.presentation.SkillsViewModel
import com.example.presentation.VisionViewModel
import com.example.ui.components.AiraAmbientBackground
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SkillsScreen
import com.example.ui.screens.VisionScreen
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassFill
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

const val ROUTE_HOME = "home"
const val ROUTE_CHAT = "chat"
const val ROUTE_VISION = "vision"
const val ROUTE_SKILLS = "skills"

private data class AiraDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val AIRA_DESTINATIONS = listOf(
    AiraDestination(ROUTE_HOME, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    AiraDestination(ROUTE_CHAT, R.string.nav_chat, Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    AiraDestination(ROUTE_VISION, R.string.nav_vision, Icons.Filled.Visibility, Icons.Outlined.Visibility),
    AiraDestination(ROUTE_SKILLS, R.string.nav_skills, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)
)

@Composable
fun AiraApp(container: AiraAppContainer) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val activeUser = currentUser
    if (activeUser == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(activeUser.uid) {
            AuthenticatedAiraShell(
                container = container,
                user = activeUser
            )
        }
    }
}

@Composable
private fun AuthenticatedAiraShell(
    container: AiraAppContainer,
    user: FirebaseUser
) {
    val uid = user.uid
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(uid) {
        container.firestoreRepository.ensureUserAccountExists(user)
    }

    val factory = remember(uid) { container.viewModelFactory(uid) }
    val chatViewModel: ChatViewModel = viewModel(key = uid, factory = factory)
    val visionViewModel: VisionViewModel = viewModel(key = uid, factory = factory)
    val skillsViewModel: SkillsViewModel = viewModel(key = uid, factory = factory)

    val homeChatState by chatViewModel.uiState.collectAsStateWithLifecycle()
    val visionState by visionViewModel.uiState.collectAsStateWithLifecycle()
    val skillsState by skillsViewModel.uiState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val activeMode = homeChatState.preferences.selectedMode

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    AiraAmbientBackground(
        accentPrimary = activeMode.primaryAccent,
        accentSecondary = activeMode.secondaryAccent
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 700.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = GlassFill,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(0.5.dp, GlassBorderLight)
                        ) {
                            AIRA_DESTINATIONS.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.route == dest.route
                                } == true
                                val label = stringResource(dest.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(dest.route) },
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = activeMode.primaryAccent,
                                        selectedTextColor = activeMode.primaryAccent,
                                        indicatorColor = activeMode.primaryAccent.copy(alpha = 0.18f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = GlassFill,
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            AIRA_DESTINATIONS.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.route == dest.route
                                } == true
                                val label = stringResource(dest.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(dest.route) },
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = activeMode.primaryAccent,
                                        selectedTextColor = activeMode.primaryAccent,
                                        indicatorColor = activeMode.primaryAccent.copy(alpha = 0.18f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(GlassBorderLight)
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                uiState = homeChatState,
                                userDisplayName = user.displayName ?: "AIRA Explorer",
                                userEmail = user.email,
                                onSignOutClick = {
                                    chatViewModel.stopSpeaking()
                                    chatViewModel.stopListening()
                                    signOutUser(credentialManager, scope)
                                },
                                onSelectMode = chatViewModel::selectMode,
                                onSelectLanguage = chatViewModel::selectVoiceLanguage,
                                onToggleAutoSpeak = chatViewModel::toggleAutoSpeak,
                                onOrbClick = chatViewModel::toggleOrbVoiceInteraction,
                                onDismissError = chatViewModel::dismissError,
                                onQuickPromptToChat = { prompt ->
                                    chatViewModel.startNewSession()
                                    chatViewModel.sendMessage(prompt, fromVoice = false)
                                    navigateToTab(ROUTE_CHAT)
                                },
                                onOpenSessionInChat = { sessionId ->
                                    chatViewModel.openSession(sessionId)
                                    navigateToTab(ROUTE_CHAT)
                                },
                                onNavigateToVision = { navigateToTab(ROUTE_VISION) },
                                onNavigateToChat = { navigateToTab(ROUTE_CHAT) }
                            )
                        }

                        composable(ROUTE_CHAT) {
                            ChatScreen(
                                uiState = homeChatState,
                                onSelectMode = chatViewModel::selectMode,
                                onSendMessage = { prompt ->
                                    chatViewModel.sendMessage(prompt, fromVoice = false)
                                },
                                onNewSession = chatViewModel::startNewSession,
                                onOpenSession = chatViewModel::openSession,
                                onDeleteSession = chatViewModel::deleteSession,
                                onStartDictation = chatViewModel::startDictation,
                                onStopListening = chatViewModel::stopListening,
                                onSpeakText = chatViewModel::speakText,
                                onStopSpeaking = chatViewModel::stopSpeaking,
                                onDismissError = chatViewModel::dismissError,
                                onRetryLastMessage = chatViewModel::retryLastMessage
                            )
                        }

                        composable(ROUTE_VISION) {
                            VisionScreen(
                                uiState = visionState,
                                onSetCameraOpen = visionViewModel::setCameraOpen,
                                onImageSelected = visionViewModel::onImageSelected,
                                onClearImage = visionViewModel::clearImage,
                                onPromptChange = visionViewModel::updatePrompt,
                                onAnalyze = visionViewModel::analyzeImage,
                                onSpeakAnalysis = visionViewModel::speakAnalysis,
                                onStopSpeaking = visionViewModel::stopSpeaking,
                                onDismissError = visionViewModel::dismissError,
                                onContinueInChat = {
                                    visionViewModel.saveAnalysisToChatSession { sessionId ->
                                        chatViewModel.openSession(sessionId)
                                        navigateToTab(ROUTE_CHAT)
                                    }
                                }
                            )
                        }

                        composable(ROUTE_SKILLS) {
                            SkillsScreen(
                                uiState = skillsState,
                                onSelectCategory = skillsViewModel::selectCategory,
                                onOpenSkill = skillsViewModel::openSkillRunner,
                                onCloseSkill = skillsViewModel::closeSkillRunner,
                                onUpdateSkillInput = skillsViewModel::updateSkillInput,
                                onRunSkill = skillsViewModel::runActiveSkill,
                                onSaveCustomSkill = skillsViewModel::saveCustomSkill,
                                onDeleteCustomSkill = skillsViewModel::deleteCustomSkill,
                                onSpeakOutput = skillsViewModel::speakOutput,
                                onStopSpeaking = skillsViewModel::stopSpeaking,
                                onDismissError = skillsViewModel::dismissError,
                                onSaveSkillToChat = {
                                    skillsViewModel.saveSkillOutputToChat { sessionId ->
                                        chatViewModel.openSession(sessionId)
                                        navigateToTab(ROUTE_CHAT)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
