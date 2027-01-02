package com.minicoy.connect.ui

import androidx.compose.animation.core.spring
import com.minicoy.connect.ui.sea.islandPage
import androidx.compose.foundation.layout.widthIn
import com.minicoy.connect.ui.theme.Spacing
import com.minicoy.connect.ui.motion.IconMotion
import com.minicoy.connect.ui.weather.WeatherViewModel
import com.minicoy.connect.ui.weather.WeatherScreen
import com.minicoy.connect.ui.weather.WeatherHero
import com.minicoy.connect.ui.motion.BuoyNavBar
import com.minicoy.connect.ui.motion.NavTab
import com.minicoy.connect.ui.motion.Motion
import com.minicoy.connect.ui.motion.LineIcons
import androidx.navigation.NavDestination
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.minicoy.connect.R
import com.minicoy.connect.data.model.Profile
import com.minicoy.connect.ui.auth.AuthFlow
import com.minicoy.connect.ui.auth.SetNewPasswordScreen
import com.minicoy.connect.ui.profile.CenteredMessage
import com.minicoy.connect.ui.profile.ProfileFormScreen
import com.minicoy.connect.ui.chat.ChatListViewModel
import com.minicoy.connect.ui.chat.ChatScreen
import com.minicoy.connect.ui.chat.ChatsScreen
import com.minicoy.connect.ui.chat.GroupInfoScreen
import com.minicoy.connect.ui.chat.NewChatScreen
import com.minicoy.connect.ui.chat.PickerMode
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.minicoy.connect.data.toUserMessage
import kotlinx.coroutines.launch
import com.minicoy.connect.ui.directory.DirectoryScreen
import com.minicoy.connect.ui.directory.DirectoryViewModel
import com.minicoy.connect.ui.directory.EditListingScreen
import com.minicoy.connect.ui.directory.EntryDetailScreen
import com.minicoy.connect.ui.directory.RecentSearches
import com.minicoy.connect.ui.feed.ComposePostScreen
import com.minicoy.connect.ui.feed.FeedScreen
import com.minicoy.connect.ui.feed.FeedViewModel
import com.minicoy.connect.ui.feed.PostDetailScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import com.minicoy.connect.ui.news.AnnouncementDetailScreen
import com.minicoy.connect.ui.news.EditAnnouncementScreen
import com.minicoy.connect.ui.news.NewsScreen
import com.minicoy.connect.ui.news.NewsViewModel
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass
import com.minicoy.connect.ui.social.ProfileMenu

@Serializable data object FeedRoute
@Serializable data object NewsRoute
@Serializable data object DirectoryRoute
@Serializable data object ChatsRoute
@Serializable data object ProfileRoute
@Serializable data object EditProfileRoute
@Serializable data object ComposePostRoute
@Serializable data class PostDetailRoute(val postId: String)
@Serializable data class NoticeRoute(val id: String)
@Serializable data class EditNoticeRoute(val id: String? = null)
@Serializable data class ListingRoute(val id: String)
@Serializable data class EditListingRoute(val id: String? = null)
@Serializable data class BusinessRoute(val id: String)
@Serializable data class EditBusinessRoute(val id: String? = null)
@Serializable data class EditItemRoute(val businessId: String, val itemId: String? = null)
@Serializable data class EditOfferRoute(val businessId: String, val offerId: String? = null)
@Serializable data class OrderRoute(val id: String)
@Serializable data class BusinessOrdersRoute(val businessId: String)
@Serializable data class MarketListRoute(val kind: String)
@Serializable data object MyOrdersRoute
@Serializable data object MyBusinessRoute
@Serializable data object ShipsRoute
@Serializable data object PrayerRoute
@Serializable data object PollsRoute
@Serializable data object DonorsRoute
@Serializable data object NumbersRoute
@Serializable data class ClassifiedsRoute(val group: String)
@Serializable data class ClassifiedRoute(val id: String)
@Serializable data class EditClassifiedRoute(val kind: String, val id: String? = null)
@Serializable data class ChatRoute(val id: String)
@Serializable data class GroupInfoRoute(val id: String)
@Serializable data object BlockedRoute
@Serializable data object ModerationRoute
@Serializable data object WeatherRoute
@Serializable data class NewChatRoute(val mode: String = "direct", val addTo: String? = null)
@Serializable data class UserRoute(val userId: String)
@Serializable data class PeopleRoute(val id: String, val kind: String)
@Serializable data object PeopleSearchRoute
@Serializable data object FollowRequestsRoute
@Serializable data object ActivityRoute
@Serializable data object SavedRoute
@Serializable data object SettingsRoute
@Serializable data object PrivacyRoute
@Serializable data object AccountRoute
@Serializable data object HelpRoute

/** Top-level switch: signed out → onboarding, no profile → setup, otherwise the tabs. */
@Composable
fun MinicoyAppRoot(appVm: AppViewModel) {
    val state by appVm.state.collectAsStateWithLifecycle()

    AnimatedContent(
        targetState = state,
        contentKey = { it::class },
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "root",
    ) { s ->
        when (s) {
            AppState.Loading -> Box(
                Modifier.fillMaxSize().islandPage(),
                contentAlignment = Alignment.Center,
            ) { com.minicoy.connect.ui.components.SurfDots(color = MaterialTheme.colorScheme.primary) }

            AppState.SignedOut -> ReadableFrame { AuthFlow(onRecoveryStart = appVm::onPasswordRecoveryLink, onRecoveryFailed = appVm::cancelRecovery) }

            AppState.SetNewPassword -> SetNewPasswordScreen(
                onDone = appVm::onPasswordUpdated,
                onCancel = appVm::signOut,
            )

            is AppState.LoadFailed -> CenteredMessage(
                title = "Can't reach the island server",
                body = s.message,
                action = "Try again",
                onAction = appVm::retry,
            )

            is AppState.NeedsProfile -> ReadableFrame {
                ProfileFormScreen(
                    profile = s.profile,
                    isSetup = true,
                    onSaved = appVm::onProfileSaved,
                )
            }

            is AppState.Ready -> MainTabs(
                appVm = appVm,
                profile = s.profile,
                saved = s.saved,
                onProfileSaved = appVm::onProfileSaved,
                onSignOut = appVm::signOut,
            )
        }
    }
}

/** Full-window background with the screen held at a comfortable width in the middle. */
@Composable
private fun ReadableFrame(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().islandPage(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) { content() }
    }
}

private fun NavDestination.isTab() = Tab.entries.any { hasRoute(it.routeClass) }

/** Screens where something new is made: they come up from below. */
private fun NavDestination.isMaker() = listOf(
    ComposePostRoute::class, EditNoticeRoute::class, EditListingRoute::class, EditBusinessRoute::class, EditItemRoute::class, EditOfferRoute::class,
    EditClassifiedRoute::class, NewChatRoute::class, EditProfileRoute::class, PeopleSearchRoute::class,
).any { hasRoute(it) }

private typealias Move = androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>

private fun Move.betweenTabs() = initialState.destination.isTab() && targetState.destination.isTab()

/** 1 when the picked tab lies to the right, -1 to the left. */
private fun Move.tabWay(): Float {
    fun at(d: NavDestination) = Tab.entries.indexOfFirst { d.hasRoute(it.routeClass) }
    return if (at(targetState.destination) >= at(initialState.destination)) 1f else -1f
}

private enum class Tab(
    val route: Any,
    val routeClass: KClass<*>,
    @StringRes val label: Int,
    val icon: ImageVector,
    val motion: IconMotion,
) {
    Feed(FeedRoute, FeedRoute::class, R.string.tab_feed, LineIcons.Home, IconMotion.Settle),
    News(NewsRoute, NewsRoute::class, R.string.tab_news, LineIcons.News, IconMotion.Megaphone),
    Directory(DirectoryRoute, DirectoryRoute::class, R.string.tab_directory, LineIcons.Store, IconMotion.Awning),
    Chats(ChatsRoute, ChatsRoute::class, R.string.tab_chats, LineIcons.Chat, IconMotion.Bubble),
    Profile(ProfileRoute, ProfileRoute::class, R.string.tab_profile, LineIcons.User, IconMotion.Float),
}

/** Runs [then] once, when an app that was opened from its saved copy hears from the server again. */
@Composable
private fun OnceBack(saved: Boolean, then: () -> Unit) {
    var waiting by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(saved) }
    androidx.compose.runtime.LaunchedEffect(saved) { if (waiting && !saved) { waiting = false; then() } else if (saved) waiting = true }
}

@Composable
private fun MainTabs(
    appVm: AppViewModel,
    profile: Profile,
    /** Opened from this phone's saved copy; turns false once the server has answered. */
    saved: Boolean,
    onProfileSaved: (Profile) -> Unit,
    onSignOut: (everywhere: Boolean) -> Unit,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination
    val showBar = listOf(EditProfileRoute::class, ComposePostRoute::class, PostDetailRoute::class, NoticeRoute::class, EditNoticeRoute::class,
        ListingRoute::class, EditListingRoute::class, ChatRoute::class, GroupInfoRoute::class, NewChatRoute::class,
        BlockedRoute::class, ModerationRoute::class, WeatherRoute::class, UserRoute::class, PeopleRoute::class,
        PeopleSearchRoute::class, FollowRequestsRoute::class, ActivityRoute::class, SavedRoute::class, SettingsRoute::class,
        PrivacyRoute::class, AccountRoute::class, HelpRoute::class,
        BusinessRoute::class, EditBusinessRoute::class, EditItemRoute::class, EditOfferRoute::class, OrderRoute::class,
        BusinessOrdersRoute::class, MarketListRoute::class, MyOrdersRoute::class, MyBusinessRoute::class,
        ShipsRoute::class, PrayerRoute::class, PollsRoute::class, DonorsRoute::class, NumbersRoute::class,
        ClassifiedsRoute::class, ClassifiedRoute::class, EditClassifiedRoute::class)
        .none { current?.hasRoute(it) == true }
    val container = appContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lastTab by remember { mutableIntStateOf(0) }
    var replay by remember { mutableIntStateOf(0) }

    // The chat list lives as long as the signed-in tabs (not the whole app), so the Chats badge stays
    // live on every tab and nothing of one account carries over after logging out.
    val tabsOwner = remember {
        object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
    }
    DisposableEffect(Unit) { onDispose { tabsOwner.viewModelStore.clear() } }
    val chatVm: ChatListViewModel = viewModel(viewModelStoreOwner = tabsOwner) { ChatListViewModel(container.chatRepository, container.offlineCache) }
    val chatState by chatVm.state.collectAsStateWithLifecycle()
    // Realtime can miss messages while the app is in the background: catch up when it's back.
    // Online presence and "last seen" only while the app is actually in front.
    LifecycleResumeEffect(Unit) {
        chatVm.refreshQuietly()
        container.presence.start()
        onPauseOrDispose { container.presence.stop() }
    }
    // Opened with no signal and it's back now: start what couldn't start then.
    OnceBack(saved) { chatVm.refreshQuietly(); container.presence.start(); container.push.register() }

    /** Opens (or reuses) a 1-to-1 chat with someone, e.g. from a directory listing. */
    val messagePerson: (String) -> Unit = { userId ->
        scope.launch {
            try {
                nav.navigate(ChatRoute(container.chatRepository.startDirect(userId)))
            } catch (e: Exception) {
                Toast.makeText(context, e.toUserMessage(), Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Tapping my own name opens my Profile tab instead of a copy of it. */
    val openUser: (String) -> Unit = { userId ->
        if (userId == profile.id) nav.navigate(ProfileRoute) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        } else nav.navigate(UserRoute(userId))
    }
    val openPost: (String) -> Unit = { nav.navigate(PostDetailRoute(it)) }
    val openLikers: (String) -> Unit = { nav.navigate(PeopleRoute(it, "likes")) }
    val openPeople: (String, String) -> Unit = { id, kind -> nav.navigate(PeopleRoute(id, kind)) }

    // Opened from a notification: go straight to the chat, order or ships screen.
    val pendingOpen by appVm.pendingOpen.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(pendingOpen) {
        val (route, id) = pendingOpen ?: return@LaunchedEffect
        when (route) {
            "chat" -> if (id.isNotBlank()) nav.navigate(ChatRoute(id))
            "order" -> if (id.isNotBlank()) nav.navigate(OrderRoute(id))
            "ships" -> nav.navigate(ShipsRoute)
            "business" -> if (id.isNotBlank()) nav.navigate(BusinessRoute(id))
            "link" -> if (id.startsWith("https://")) openDownload(context, id)
            else -> nav.navigate(FeedRoute) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true }
        }
        appVm.notificationOpened()
    }
    // Behind every tab: the village colours mixed softly into the page, with the emblem drifting.
    // Links, "@Business" and "@username" in every text open from here.
    val shopNames by container.businessNames.all.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        runCatching { container.marketRepository.categories() }.onSuccess { com.minicoy.connect.data.model.Categories.use(it); container.offlineCache.write("categories", it) }
        container.businessNames.refresh()
        container.marketRepository.changes.collect { if (it is com.minicoy.connect.data.MarketChange.BusinessSaved || it is com.minicoy.connect.data.MarketChange.BusinessDeleted) container.businessNames.refresh() }
    }
    val tapTexts = androidx.compose.runtime.remember(shopNames) {
        com.minicoy.connect.ui.components.TapText(shopNames) { target ->
            when (target) {
                is com.minicoy.connect.data.TapTarget.Web -> openDownload(context, target.url)
                is com.minicoy.connect.data.TapTarget.Shop -> nav.navigate(BusinessRoute(target.id))
                is com.minicoy.connect.data.TapTarget.Person -> scope.launch {
                    val id = try { container.profileRepository.idForUsername(target.username) } catch (e: Exception) { Toast.makeText(context, e.toUserMessage(), Toast.LENGTH_SHORT).show(); return@launch }
                    if (id != null) openUser(id) else Toast.makeText(context, "No one is called @${target.username}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(com.minicoy.connect.ui.components.LocalTapText provides tapTexts) {
    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().islandPage())
    com.minicoy.connect.ui.theme.LocalVillageTheme.current?.let { vt -> com.minicoy.connect.ui.theme.VillagePageBackground(vt) }
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        bottomBar = {
            AnimatedVisibility(
                visible = showBar,
                enter = slideInVertically(tween(500, easing = Motion.EaseSmooth)) { it } + fadeIn(tween(300)),
                exit = slideOutVertically(tween(300)) { it } + fadeOut(tween(200)),
            ) {
                val selectedTab = Tab.entries.indexOfFirst { current?.hasRoute(it.routeClass) == true }
                if (selectedTab >= 0) lastTab = selectedTab
                BuoyNavBar(
                    tabs = Tab.entries.map { tab ->
                        NavTab(stringResource(tab.label), tab.icon, if (tab == Tab.Chats) chatState.totalUnread else 0, tab.motion)
                    },
                    selected = lastTab,
                    replayKey = replay,
                    onSelect = { i ->
                        if (i == lastTab && selectedTab == i) replay++
                        else nav.navigate(Tab.entries[i].route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { padding ->
      // Content keeps a readable width on tablets and in landscape, centred in the window.
      Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
        NavHost(
            nav,
            startDestination = FeedRoute,
            modifier = Modifier.widthIn(max = Spacing.readableWidth).fillMaxSize(),
            // Tabs glide sideways towards the one you picked. Making something is dragged up from
            // below like a sheet; everything else slides over the page, which sinks back a little.
            enterTransition = {
                when {
                    targetState.destination.hasRoute(WeatherRoute::class) -> scaleIn(spring(0.72f, 260f), initialScale = 0.82f) + fadeIn(tween(260))
                    betweenTabs() -> slideInHorizontally(spring(0.80f, 330f)) { (it * 0.35f * tabWay()).toInt() } + fadeIn(tween(240))
                    targetState.destination.isMaker() -> slideInVertically(spring(0.80f, 240f)) { it } + fadeIn(tween(120))
                    else -> slideInHorizontally(spring(0.86f, 270f)) { it }
                }
            },
            exitTransition = {
                if (betweenTabs()) slideOutHorizontally(tween(260, easing = Motion.EaseSmooth)) { (-it * 0.25f * tabWay()).toInt() } + fadeOut(tween(150))
                else scaleOut(tween(420, easing = Motion.EaseSmooth), targetScale = 0.93f) + fadeOut(tween(420), targetAlpha = 0.35f)
            },
            popEnterTransition = { scaleIn(tween(420, easing = Motion.EaseSmooth), initialScale = 0.93f) + fadeIn(tween(260), initialAlpha = 0.35f) },
            popExitTransition = {
                when {
                    initialState.destination.hasRoute(WeatherRoute::class) -> scaleOut(tween(320, easing = Motion.EaseSmooth), targetScale = 0.86f) + fadeOut(tween(240))
                    betweenTabs() -> fadeOut(tween(150))
                    initialState.destination.isMaker() -> slideOutVertically(tween(360, easing = Motion.EaseSwap)) { it }
                    else -> slideOutHorizontally(tween(360, easing = Motion.EaseSmooth)) { it }
                }
            },
        ) {
            composable<FeedRoute> {
                val feedVm: FeedViewModel = viewModel { FeedViewModel(container.feedRepository, container.offlineCache) }
                val weatherVm: WeatherViewModel = viewModel { WeatherViewModel(container.weatherRepository) }
                OnceBack(saved) { feedVm.refresh(); weatherVm.refresh() }
                FeedScreen(
                    vm = feedVm,
                    me = profile,
                    // The parts above the posts; their order comes from the server's design settings.
                    weather = {
                        val homeVm: com.minicoy.connect.ui.feed.HomeExtrasViewModel = viewModel {
                            com.minicoy.connect.ui.feed.HomeExtrasViewModel(container.announcementRepository, container.profileRepository)
                        }
                        OnceBack(saved) { homeVm.refresh() }
                        val home by homeVm.state.collectAsStateWithLifecycle()
                        androidx.compose.runtime.LaunchedEffect(home.message) {
                            home.message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); homeVm.messageShown() }
                        }
                        com.minicoy.connect.ui.design.HomeSections(com.minicoy.connect.ui.design.appDesign()) { part ->
                            when (part) {
                                "weather" -> WeatherHero(weatherVm, onOpen = { nav.navigate(WeatherRoute) })
                                "prayer" -> com.minicoy.connect.ui.island.NextPrayerLine(onOpen = { nav.navigate(PrayerRoute) })
                                "notice" -> com.minicoy.connect.ui.ServerBanner()
                                "birthdays" -> com.minicoy.connect.ui.feed.BirthdaysStrip(home.birthdays, home.wishes, onWish = homeVm::wish, onOpen = openUser)
                                "news" -> com.minicoy.connect.ui.feed.LatestNewsStrip(
                                    home.notices,
                                    onOpen = { nav.navigate(NoticeRoute(it)) },
                                    onSeeAll = { nav.navigate(NewsRoute) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true } },
                                )
                            }
                        }
                    },
                    onCompose = { nav.navigate(ComposePostRoute) },
                    onOpenPost = { nav.navigate(PostDetailRoute(it.id)) },
                    onOpenUser = openUser,
                    onLikers = openLikers,
                    onSearchPeople = { nav.navigate(PeopleSearchRoute) },
                    onShareNews = { nav.navigate(EditNoticeRoute()) },
                    onCreateOther = { what -> if (what == "poll") nav.navigate(PollsRoute) else nav.navigate(EditClassifiedRoute(what)) },
                    onChats = { nav.navigate(ChatsRoute) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true } },
                )
            }
            composable<WeatherRoute> {
                val weatherVm: WeatherViewModel = viewModel { WeatherViewModel(container.weatherRepository) }
                WeatherScreen(weatherVm, onBack = { nav.popBackStack() })
            }
            composable<ComposePostRoute> { ComposePostScreen(me = profile, onClose = { nav.popBackStack() }) }
            composable<PostDetailRoute> { entry ->
                PostDetailScreen(
                    postId = entry.toRoute<PostDetailRoute>().postId, me = profile, onBack = { nav.popBackStack() },
                    onOpenUser = openUser, onLikers = openLikers,
                )
            }
            composable<NewsRoute> {
                val newsVm: NewsViewModel = viewModel { NewsViewModel(container.announcementRepository, container.offlineCache) }
                NewsScreen(
                    vm = newsVm,
                    isStaff = profile.isStaff,
                    onOpen = { nav.navigate(NoticeRoute(it.id)) },
                    onCreate = { nav.navigate(EditNoticeRoute()) },
                    islandTop = {
                        com.minicoy.connect.ui.island.IslandHub(
                            onShips = { nav.navigate(ShipsRoute) }, onPrayer = { nav.navigate(PrayerRoute) },
                            onPolls = { nav.navigate(PollsRoute) }, onDonors = { nav.navigate(DonorsRoute) },
                            onLostFound = { nav.navigate(ClassifiedsRoute("lostfound")) },
                            onNumbers = { nav.navigate(NumbersRoute) },
                        )
                    },
                )
            }
            composable<ClassifiedsRoute> { entry ->
                com.minicoy.connect.ui.classifieds.ClassifiedsScreen(entry.toRoute<ClassifiedsRoute>().group, onBack = { nav.popBackStack() },
                    onOpen = { nav.navigate(ClassifiedRoute(it)) }, onPost = { nav.navigate(EditClassifiedRoute(it)) })
            }
            composable<ClassifiedRoute> { entry ->
                com.minicoy.connect.ui.classifieds.ClassifiedScreen(entry.toRoute<ClassifiedRoute>().id, profile, onBack = { nav.popBackStack() },
                    onEdit = { kind, id -> nav.navigate(EditClassifiedRoute(kind, id)) }, onOpenUser = openUser)
            }
            composable<EditClassifiedRoute> { entry ->
                val r = entry.toRoute<EditClassifiedRoute>()
                com.minicoy.connect.ui.classifieds.EditClassifiedScreen(r.kind, r.id, profile, onBack = { nav.popBackStack() }, onSaved = { saved ->
                    nav.popBackStack()
                    if (r.id == null) nav.navigate(ClassifiedRoute(saved))
                })
            }
            composable<ShipsRoute> { com.minicoy.connect.ui.island.ShipsScreen(onBack = { nav.popBackStack() }) }
            composable<PrayerRoute> { com.minicoy.connect.ui.island.PrayerScreen(onBack = { nav.popBackStack() }) }
            composable<PollsRoute> { com.minicoy.connect.ui.island.PollsScreen(profile, onBack = { nav.popBackStack() }, onOpenUser = openUser) }
            composable<NumbersRoute> { com.minicoy.connect.ui.island.UsefulNumbersScreen(onBack = { nav.popBackStack() }) }
            composable<DonorsRoute> { com.minicoy.connect.ui.island.DonorsScreen(profile, onBack = { nav.popBackStack() }, onOpenUser = openUser) }
            composable<NoticeRoute> { entry ->
                val id = entry.toRoute<NoticeRoute>().id
                AnnouncementDetailScreen(
                    id = id,
                    myId = profile.id,
                    isStaff = profile.isStaff,
                    onEdit = { nav.navigate(EditNoticeRoute(id)) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable<EditNoticeRoute> { entry ->
                EditAnnouncementScreen(id = entry.toRoute<EditNoticeRoute>().id, isStaff = profile.isStaff, onClose = { nav.popBackStack() })
            }
            composable<DirectoryRoute> {
                val dirVm: DirectoryViewModel = viewModel {
                    DirectoryViewModel(container.directoryRepository, RecentSearches(container.appContext), container.offlineCache)
                }
                DirectoryScreen(
                    vm = dirVm,
                    myId = profile.id,
                    onOpen = { nav.navigate(ListingRoute(it.id)) },
                    onAdd = { nav.navigate(EditListingRoute()) },
                    marketTop = {
                        com.minicoy.connect.ui.market.MarketSections(
                            onOpenBusiness = { nav.navigate(BusinessRoute(it)) },
                            onSeeAll = { nav.navigate(MarketListRoute(it)) },
                            onAddBusiness = { nav.navigate(MyBusinessRoute) },
                            onClassifieds = { nav.navigate(ClassifiedsRoute(it)) },
                        )
                    },
                )
            }
            composable<MarketListRoute> { entry ->
                com.minicoy.connect.ui.market.MarketListScreen(entry.toRoute<MarketListRoute>().kind, onBack = { nav.popBackStack() }, onOpenBusiness = { nav.navigate(BusinessRoute(it)) })
            }
            composable<BusinessRoute> { entry ->
                val id = entry.toRoute<BusinessRoute>().id
                com.minicoy.connect.ui.market.BusinessScreen(
                    businessId = id, me = profile, onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate(EditBusinessRoute(id)) },
                    onAddItem = { nav.navigate(EditItemRoute(id)) },
                    onEditItem = { nav.navigate(EditItemRoute(id, it)) },
                    onAddOffer = { nav.navigate(EditOfferRoute(id)) },
                    onEditOffer = { nav.navigate(EditOfferRoute(id, it)) },
                    onOrders = { nav.navigate(BusinessOrdersRoute(id)) },
                    onOpenOrder = { nav.navigate(OrderRoute(it)) },
                    onOpenOwner = openUser,
                )
            }
            composable<EditBusinessRoute> { entry ->
                val id = entry.toRoute<EditBusinessRoute>().id
                com.minicoy.connect.ui.market.EditBusinessScreen(id, onBack = { nav.popBackStack() }, onSaved = { saved ->
                    nav.popBackStack()
                    if (id == null) nav.navigate(BusinessRoute(saved))
                })
            }
            composable<EditItemRoute> { entry ->
                val r = entry.toRoute<EditItemRoute>()
                com.minicoy.connect.ui.market.EditItemScreen(r.businessId, r.itemId, onBack = { nav.popBackStack() })
            }
            composable<EditOfferRoute> { entry ->
                val r = entry.toRoute<EditOfferRoute>()
                com.minicoy.connect.ui.market.EditOfferScreen(r.businessId, r.offerId, onBack = { nav.popBackStack() })
            }
            composable<OrderRoute> { entry ->
                com.minicoy.connect.ui.market.OrderScreen(entry.toRoute<OrderRoute>().id, onBack = { nav.popBackStack() }, onOpenBusiness = { nav.navigate(BusinessRoute(it)) })
            }
            composable<BusinessOrdersRoute> { entry ->
                com.minicoy.connect.ui.market.BusinessOrdersScreen(entry.toRoute<BusinessOrdersRoute>().businessId, onBack = { nav.popBackStack() }, onOpenOrder = { nav.navigate(OrderRoute(it)) })
            }
            composable<MyOrdersRoute> {
                com.minicoy.connect.ui.market.MyOrdersScreen(onBack = { nav.popBackStack() }, onOpenOrder = { nav.navigate(OrderRoute(it)) })
            }
            composable<MyBusinessRoute> {
                com.minicoy.connect.ui.market.MyBusinessScreen(onBack = { nav.popBackStack() }, onOpenBusiness = { nav.navigate(BusinessRoute(it)) }, onAdd = { nav.navigate(EditBusinessRoute()) })
            }
            composable<ListingRoute> { entry ->
                val id = entry.toRoute<ListingRoute>().id
                EntryDetailScreen(
                    id = id,
                    myId = profile.id,
                    isStaff = profile.isStaff,
                    onEdit = { nav.navigate(EditListingRoute(id)) },
                    onMessage = messagePerson,
                    onBack = { nav.popBackStack() },
                )
            }
            composable<EditListingRoute> { entry ->
                EditListingScreen(id = entry.toRoute<EditListingRoute>().id, me = profile, onClose = { nav.popBackStack() })
            }
            composable<ChatsRoute> {
                ChatsScreen(
                    vm = chatVm,
                    myId = profile.id,
                    onOpen = { nav.navigate(ChatRoute(it)) },
                    onNewChat = { nav.navigate(NewChatRoute()) },
                    onNewGroup = { nav.navigate(NewChatRoute(mode = "group")) },
                )
            }
            composable<ChatRoute> { entry ->
                val id = entry.toRoute<ChatRoute>().id
                ChatScreen(
                    id = id,
                    onBack = { nav.popBackStack() },
                    onGroupInfo = { nav.navigate(GroupInfoRoute(id)) },
                    onOpenUser = openUser,
                )
            }
            composable<GroupInfoRoute> { entry ->
                val id = entry.toRoute<GroupInfoRoute>().id
                GroupInfoScreen(
                    id = id,
                    onBack = { nav.popBackStack() },
                    onAddPeople = { nav.navigate(NewChatRoute(mode = "add", addTo = id)) },
                    onMessage = messagePerson,
                    onGone = { nav.popBackStack(ChatsRoute, inclusive = false) },
                )
            }
            composable<NewChatRoute> { entry ->
                val r = entry.toRoute<NewChatRoute>()
                NewChatScreen(
                    mode = when (r.mode) { "group" -> PickerMode.Group; "add" -> PickerMode.AddToGroup; else -> PickerMode.Direct },
                    addTo = r.addTo,
                    myVillage = profile.village?.takeIf { it != com.minicoy.connect.data.Villages.OUTSIDE },
                    onOpenChat = { chatId ->
                        nav.navigate(ChatRoute(chatId)) { popUpTo<NewChatRoute> { inclusive = true } }
                    },
                    onClose = { nav.popBackStack() },
                )
            }
            composable<ProfileRoute> {
                com.minicoy.connect.ui.social.MyProfileTab(
                    profile = profile,
                    onEdit = { nav.navigate(EditProfileRoute) },
                    onMenu = { item ->
                        when (item) {
                            ProfileMenu.Settings -> nav.navigate(SettingsRoute)
                            ProfileMenu.Privacy -> nav.navigate(PrivacyRoute)
                            ProfileMenu.Saved -> nav.navigate(SavedRoute)
                            ProfileMenu.Activity -> nav.navigate(ActivityRoute)
                            ProfileMenu.Requests -> nav.navigate(FollowRequestsRoute)
                            ProfileMenu.FindPeople -> nav.navigate(PeopleSearchRoute)
                            ProfileMenu.Moderation -> nav.navigate(ModerationRoute)
                            ProfileMenu.Help -> nav.navigate(HelpRoute)
                            ProfileMenu.LogOut -> onSignOut(false)
                            ProfileMenu.MyOrders -> nav.navigate(MyOrdersRoute)
                            ProfileMenu.MyBusiness -> nav.navigate(MyBusinessRoute)
                        }
                    },
                    onOpenPost = openPost,
                    onOpenUser = openUser,
                    onPeople = openPeople,
                    onLikers = openLikers,
                    onCreatePost = { nav.navigate(ComposePostRoute) },
                )
            }
            composable<UserRoute> { entry ->
                val id = entry.toRoute<UserRoute>().userId
                com.minicoy.connect.ui.social.UserProfileScreen(
                    userId = id, me = profile,
                    onBack = { nav.popBackStack() },
                    onOpenPost = openPost,
                    onOpenUser = openUser,
                    onPeople = openPeople,
                    onMessage = messagePerson,
                    onLikers = openLikers,
                    onEditProfile = { nav.navigate(EditProfileRoute) },
                )
            }
            composable<PeopleRoute> { entry ->
                val r = entry.toRoute<PeopleRoute>()
                com.minicoy.connect.ui.social.PeopleListScreen(r.kind, r.id, profile.id, onBack = { nav.popBackStack() }, onOpenUser = openUser)
            }
            composable<PeopleSearchRoute> {
                com.minicoy.connect.ui.social.PeopleSearchScreen(profile.id, onBack = { nav.popBackStack() }, onOpenUser = openUser)
            }
            composable<FollowRequestsRoute> {
                com.minicoy.connect.ui.social.FollowRequestsScreen(profile.id, onBack = { nav.popBackStack() }, onOpenUser = openUser)
            }
            composable<ActivityRoute> {
                com.minicoy.connect.ui.social.ActivityScreen(onBack = { nav.popBackStack() }, onOpenPost = openPost, onOpenUser = openUser)
            }
            composable<SavedRoute> { com.minicoy.connect.ui.social.SavedPostsScreen(onBack = { nav.popBackStack() }, onOpenPost = openPost) }
            composable<SettingsRoute> {
                com.minicoy.connect.ui.social.SettingsScreen(
                    profile,
                    onBack = { nav.popBackStack() },
                    onPrivacy = { nav.navigate(PrivacyRoute) },
                    onAccount = { nav.navigate(AccountRoute) },
                    onBlocked = { nav.navigate(BlockedRoute) },
                    onHelp = { nav.navigate(HelpRoute) },
                )
            }
            composable<PrivacyRoute> {
                com.minicoy.connect.ui.social.PrivacyScreen(profile, onBack = { nav.popBackStack() }, onSaved = onProfileSaved)
            }
            composable<AccountRoute> {
                com.minicoy.connect.ui.social.AccountScreen(profile, onBack = { nav.popBackStack() }, onSignOut = onSignOut)
            }
            composable<HelpRoute> { com.minicoy.connect.ui.social.HelpScreen(onBack = { nav.popBackStack() }) }
            composable<BlockedRoute> { com.minicoy.connect.ui.safety.BlockedPeopleScreen(onBack = { nav.popBackStack() }) }
            composable<ModerationRoute> {
                com.minicoy.connect.ui.safety.ModerationScreen(
                    myId = profile.id,
                    isAdmin = profile.isAdmin,
                    onOpenTarget = { type, id ->
                        when (type) {
                            "post" -> nav.navigate(PostDetailRoute(id))
                            "announcement" -> nav.navigate(NoticeRoute(id))
                            "directory" -> nav.navigate(ListingRoute(id))
                            "business" -> nav.navigate(BusinessRoute(id))
                            "classified" -> nav.navigate(ClassifiedRoute(id))
                        }
                    },
                    onBack = { nav.popBackStack() },
                )
            }
            composable<EditProfileRoute> {
                ProfileFormScreen(
                    profile = profile,
                    isSetup = false,
                    onSaved = { onProfileSaved(it); nav.popBackStack() },
                    onBack = { nav.popBackStack() },
                )
            }
        }
      }
    }
    }
    }
}
