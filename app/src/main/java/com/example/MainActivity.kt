package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.BbPlaybackController
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutUser
import com.example.notifications.BbNotificationHelper
import com.example.notifications.CatalogUpdateNotifier
import com.example.ai.configureAppCheck
import com.example.ui.AppDestination
import com.example.ui.BbStudiosViewModel
import com.example.ui.components.BbStudiosTopBar
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.ArtistDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NowPlayingSheet
import com.example.ui.screens.SpotifySearchScreen
import com.example.ui.screens.StudioAdminScreen
import com.example.ui.theme.BBStudiosTheme
import com.example.ui.theme.PureWhite
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    enableEdgeToEdge()
    setContent {
      BBStudiosTheme {
        BbStudiosApp()
      }
    }
  }
}

@Composable
fun BbStudiosApp(auth: FirebaseAuth = Firebase.auth) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var currentUser by remember { mutableStateOf(auth.currentUser) }
  var autoSignInJob by remember { mutableStateOf<Job?>(null) }

  DisposableEffect(auth) {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
      currentUser = firebaseAuth.currentUser
    }
    auth.addAuthStateListener(listener)
    onDispose { auth.removeAuthStateListener(listener) }
  }

  LaunchedEffect(Unit) {
    if (auth.currentUser == null) {
      autoSignInJob =
        attemptAutoSignIn(
          context = context,
          credentialManager = credentialManager,
          onAuthSuccess = { currentUser = auth.currentUser },
          onUnauthenticated = {},
          scope = scope,
        )
    }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(
      onAuthSuccess = { currentUser = auth.currentUser },
      onBeforeSignIn = {
        autoSignInJob?.cancel()
        autoSignInJob = null
      },
    )
  } else {
    key(user.uid) {
      AuthenticatedBbStudiosShell(
        currentUserId = user.uid,
        firebaseUser = user,
        onSignOut = {
          signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onSignOutComplete = { currentUser = null },
          )
        },
      )
    }
  }
}

@Composable
private fun AuthenticatedBbStudiosShell(
  currentUserId: String,
  firebaseUser: FirebaseUser,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

  LaunchedEffect(Unit) {
    BbNotificationHelper.ensureChannels(context.applicationContext)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        val prefs =
          context.applicationContext.getSharedPreferences("bb_app_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("asked_post_notifications", false)) {
          prefs.edit().putBoolean("asked_post_notifications", true).apply()
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
      }
    }
  }

  val viewModel: BbStudiosViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app =
              checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
              }
            val controller = BbPlaybackController.ensureInitialized(app.applicationContext)
            val updateNotifier =
              CatalogUpdateNotifier(
                context = app.applicationContext,
                userId = currentUserId,
                notifier = controller.notificationHelper,
              )
            BbStudiosViewModel(
              repository = controller.repository,
              catalogRepository = controller.catalogRepository,
              announcementRepository = controller.announcementRepository,
              submissionRepository = controller.submissionRepository,
              updateNotifier = updateNotifier,
              audioPlayer = controller.player,
              currentUserId = currentUserId,
              firebaseUser = firebaseUser,
            )
          }
        },
    )

  val destination by viewModel.destination.collectAsStateWithLifecycle()
  val filterState by viewModel.filterState.collectAsStateWithLifecycle()
  val tracksState by viewModel.tracksState.collectAsStateWithLifecycle()
  val categories by viewModel.categories.collectAsStateWithLifecycle()
  val filteredTracks by viewModel.filteredTracks.collectAsStateWithLifecycle()
  val homeTracks by viewModel.homeTracks.collectAsStateWithLifecycle()
  val homeArtists by viewModel.homeArtists.collectAsStateWithLifecycle()
  val homeAnnouncements by viewModel.homeAnnouncements.collectAsStateWithLifecycle()
  val dismissedAnnouncementIds by viewModel.dismissedAnnouncementIds.collectAsStateWithLifecycle()
  val adminTracks by viewModel.adminTracks.collectAsStateWithLifecycle()
  val adminArtists by viewModel.adminArtists.collectAsStateWithLifecycle()
  val adminAnnouncements by viewModel.adminAnnouncements.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  val profileState by viewModel.profileState.collectAsStateWithLifecycle()
  val trackStates by viewModel.trackStatesMap.collectAsStateWithLifecycle()
  val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
  val isBroadcastingAnnouncement by viewModel.isBroadcastingAnnouncement.collectAsStateWithLifecycle()
  val trackUploadStatus by viewModel.trackUploadStatus.collectAsStateWithLifecycle()
  val artistUploadStatus by viewModel.artistUploadStatus.collectAsStateWithLifecycle()
  val artistSubscriptionState by viewModel.artistSubscriptionState.collectAsStateWithLifecycle()
  val mySubmissions by viewModel.mySubmissions.collectAsStateWithLifecycle()
  val adminSubmissions by viewModel.adminSubmissions.collectAsStateWithLifecycle()
  val submissionUploadStatus by viewModel.submissionUploadStatus.collectAsStateWithLifecycle()
  val approvalUploadStatus by viewModel.approvalUploadStatus.collectAsStateWithLifecycle()
  val approvingSubmissionId by viewModel.approvingSubmissionId.collectAsStateWithLifecycle()
  val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var showNowPlaying by remember { mutableStateOf(false) }

  LaunchedEffect(feedbackMessage) {
    val msg = feedbackMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearFeedback()
    }
  }

  val activeTrack = playbackState.currentTrack
  LaunchedEffect(activeTrack) {
    if (activeTrack == null) {
      showNowPlaying = false
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize().background(PureWhite),
    containerColor = PureWhite,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding()),
    ) {
      BbStudiosTopBar(
        activeDestination = destination,
        isAdmin = viewModel.isAdmin,
        onHomeClick = { viewModel.navigateTo(AppDestination.HOME) },
        onAdminClick = {
          if (viewModel.isAdmin) {
            viewModel.navigateTo(AppDestination.ADMIN)
          }
        },
        onAiClick = { viewModel.navigateTo(AppDestination.AI_STUDIO) },
        onSpotifyClick = { viewModel.navigateTo(AppDestination.SPOTIFY) },
        onArtistClick = { viewModel.navigateTo(AppDestination.ARTIST_PORTAL) },
        onAccountClick = {
          val next =
            if (destination == AppDestination.ACCOUNT) AppDestination.HOME
            else AppDestination.ACCOUNT
          viewModel.navigateTo(next)
        },
      )

      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (destination) {
          AppDestination.HOME -> {
            HomeScreen(
              tracksState = tracksState,
              allHomeTracks = homeTracks,
              tracks = filteredTracks,
              artists = homeArtists,
              announcements = homeAnnouncements,
              dismissedAnnouncementIds = dismissedAnnouncementIds,
              categories = categories,
              filterState = filterState,
              playbackState = playbackState,
              trackStates = trackStates,
              onSearchQueryChange = viewModel::updateSearchQuery,
              onSelectCategory = viewModel::selectCategory,
              onSelectArtist = viewModel::selectArtist,
              onDismissAnnouncement = viewModel::dismissAnnouncement,
              onPlayAll = viewModel::playAll,
              onRetry = viewModel::retryCatalog,
              onTrackClick = { track ->
                viewModel.playTrack(track)
                showNowPlaying = true
              },
              onToggleLike = viewModel::toggleLike,
            )
          }
          AppDestination.ADMIN -> {
            if (viewModel.isAdmin) {
              StudioAdminScreen(
                tracks = adminTracks,
                artists = adminArtists,
                announcements = adminAnnouncements,
                submissions = adminSubmissions,
                approvingSubmissionId = approvingSubmissionId,
                approvalUploadStatus = approvalUploadStatus,
                trackUploadStatus = trackUploadStatus,
                artistUploadStatus = artistUploadStatus,
                isBroadcastingAnnouncement = isBroadcastingAnnouncement,
                isMutating = isMutating,
                hasMiniPlayer = activeTrack != null,
                onBackToHome = { viewModel.navigateTo(AppDestination.HOME) },
                onPublishTrack = viewModel::publishTrack,
                onPlayTrack = { track ->
                  viewModel.playTrack(track)
                  showNowPlaying = true
                },
                onDeleteTrack = viewModel::deleteTrack,
                onAddArtist = viewModel::addArtist,
                onDeleteArtist = viewModel::deleteArtist,
                onBroadcastAnnouncement = viewModel::broadcastAnnouncement,
                onDeleteAnnouncement = viewModel::deleteAnnouncement,
                onPreviewSubmission = { submission ->
                  viewModel.previewSubmission(submission)
                  showNowPlaying = true
                },
                onApproveSubmission = viewModel::approveSubmission,
                onRejectSubmission = viewModel::rejectSubmission,
                onDeleteSubmission = viewModel::deleteSubmission,
              )
            } else {
              LaunchedEffect(Unit) {
                viewModel.navigateTo(AppDestination.HOME)
              }
            }
          }
          AppDestination.AI_STUDIO -> {
            AiAssistantScreen(
              onBackToHome = { viewModel.navigateTo(AppDestination.HOME) },
              hasMiniPlayer = activeTrack != null,
            )
          }
          AppDestination.SPOTIFY -> {
            SpotifySearchScreen(
              onBackToHome = { viewModel.navigateTo(AppDestination.HOME) },
              hasMiniPlayer = activeTrack != null,
            )
          }
          AppDestination.ARTIST_PORTAL -> {
            ArtistDashboardScreen(
              subscriptionState = artistSubscriptionState,
              mySubmissions = mySubmissions,
              uploadStatus = submissionUploadStatus,
              isMutating = isMutating,
              hasMiniPlayer = activeTrack != null,
              onBackToHome = { viewModel.navigateTo(AppDestination.HOME) },
              onActivateArtist = viewModel::activateArtistAccount,
              onSubmitSong = viewModel::submitSongForReview,
              onWithdrawSubmission = viewModel::deleteSubmission,
            )
          }
          AppDestination.ACCOUNT -> {
            val activeArtistSub = (artistSubscriptionState as? com.example.ui.UiState.Success)?.data
            AccountScreen(
              profileState = profileState,
              artistSubscription = activeArtistSub,
              fallbackEmail = firebaseUser.email ?: "",
              isAdmin = viewModel.isAdmin,
              isMutating = isMutating,
              onBackToHome = { viewModel.navigateTo(AppDestination.HOME) },
              onNavigateToArtistPortal = { viewModel.navigateTo(AppDestination.ARTIST_PORTAL) },
              onNavigateToAdmin = {
                if (viewModel.isAdmin) {
                  viewModel.navigateTo(AppDestination.ADMIN)
                }
              },
              onUpdateName = viewModel::updateName,
              onSignOut = {
                BbPlaybackController.stopPlaybackAndService(context)
                showNowPlaying = false
                onSignOut()
              },
            )
          }
        }

        if (activeTrack != null && destination != AppDestination.ACCOUNT) {
          MiniPlayerBar(
            playbackState = playbackState,
            onTogglePlayPause = viewModel::togglePlayPause,
            onClick = { showNowPlaying = true },
            modifier =
              Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
          )
        }
      }
    }
  }

  if (showNowPlaying && activeTrack != null) {
    val activeState = trackStates[activeTrack.id]
    val displayPlays = maxOf(activeTrack.plays, activeState?.playCount ?: 0L)
    NowPlayingSheet(
      playbackState = playbackState,
      isLiked = activeState?.liked ?: false,
      playCount = displayPlays,
      onDismiss = { showNowPlaying = false },
      onTogglePlayPause = viewModel::togglePlayPause,
      onSeek = viewModel::seekTo,
      onNext = viewModel::nextTrack,
      onPrevious = viewModel::previousTrack,
      onToggleLike = { viewModel.toggleLike(activeTrack.id) },
    )
  }
}
