package com.minicoy.connect.ui.auth

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import com.minicoy.connect.ui.motion.KineticText
import com.minicoy.connect.ui.sea.Beach
import com.minicoy.connect.ui.sea.BeachHero
import com.minicoy.connect.ui.sea.islandPage
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import com.minicoy.connect.ui.components.TopBarButton
import com.minicoy.connect.ui.motion.cardIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import com.minicoy.connect.ui.motion.riseIn
import androidx.compose.ui.graphics.graphicsLayer
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.Icon
import com.minicoy.connect.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.minicoy.connect.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.minicoy.connect.R
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.ErrorBanner
import com.minicoy.connect.ui.components.GlowBadge
import com.minicoy.connect.ui.components.MinicoyTextField
import com.minicoy.connect.ui.components.PrimaryButton
import com.minicoy.connect.ui.components.SecondaryButton
import com.minicoy.connect.ui.theme.Lagoon
import com.minicoy.connect.ui.theme.LagoonLight
import kotlinx.serialization.Serializable

@Serializable internal data object WelcomeRoute
@Serializable internal data object SignUpRoute
@Serializable internal data object LogInRoute
@Serializable internal data object CheckEmailRoute
@Serializable internal data object ForgotRoute
@Serializable internal data object ResetCodeRoute

/** Everything a signed-out person sees. Signing in hands control back to AppViewModel. */
@Composable
fun AuthFlow(onRecoveryStart: () -> Unit = {}, onRecoveryFailed: () -> Unit = {}) {
    val container = appContainer()
    val vm: AuthViewModel = viewModel { AuthViewModel(container.authRepository, container.profileRepository) }
    val nav = rememberNavController()
    val event by vm.event.collectAsStateWithLifecycle()

    LaunchedEffect(event) {
        when (event) {
            AuthEvent.GoCheckEmail -> nav.navigate(CheckEmailRoute) { launchSingleTop = true }
            AuthEvent.ResetEmailSent -> nav.navigate(ResetCodeRoute) {
                popUpTo(LogInRoute)
                launchSingleTop = true
            }
            null -> Unit
        }
        if (event != null) vm.consumeEvent()
    }

    val beach = remember { Beach() }
    val auth by vm.state.collectAsStateWithLifecycle()
    // The beach feels the form: each letter typed is a small tap on the sand, a mistake a hard thump.
    val typed = auth.name.length + auth.username.length + auth.email.length + auth.password.length + auth.code.length
    var last by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(typed) { if (typed != last) { last = typed; beach.thump(26f) } }
    LaunchedEffect(auth.error) { if (auth.error != null) beach.thump(130f) }
    val shore = com.minicoy.connect.ui.sea.LocalShore.current
    LaunchedEffect(Unit) { shore?.tideAt(24f) }

    androidx.compose.runtime.CompositionLocalProvider(LocalBeach provides beach) { NavHost(
        nav, startDestination = WelcomeRoute,
        enterTransition = { slideInVertically(spring(0.78f, 260f)) { it / 3 } + fadeIn(tween(220)) },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { slideOutVertically(tween(280)) { it / 3 } + fadeOut(tween(200)) },
    ) {
        composable<WelcomeRoute> {
            WelcomeScreen(
                vm = vm,
                onCreateAccount = { vm.clearMessages(); nav.navigate(SignUpRoute) },
                onLogIn = { vm.clearMessages(); nav.navigate(LogInRoute) },
            )
        }
        composable<SignUpRoute> { SignUpScreen(vm, nav) }
        composable<LogInRoute> { LogInScreen(vm, nav) }
        composable<CheckEmailRoute> { CheckEmailScreen(vm, nav) }
        composable<ForgotRoute> { ForgotPasswordScreen(vm, nav) }
        composable<ResetCodeRoute> { ResetCodeScreen(vm, nav, onRecoveryStart, onRecoveryFailed) }
    } }
}

// ------------------------------------------------------------------ Welcome

/** One beach for the whole sign-in: the toys stay where they were thrown from screen to screen. */
private val LocalBeach = androidx.compose.runtime.staticCompositionLocalOf<Beach> { error("no beach") }

@Composable
private fun WelcomeScreen(vm: AuthViewModel, onCreateAccount: () -> Unit, onLogIn: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val beach = LocalBeach.current
    Column(Modifier.fillMaxSize().islandPage()) {
        IslandHero(beach, Modifier.fillMaxWidth().weight(1f))
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 40.dp),
        ) {
            KineticText("Maliku, together", MaterialTheme.typography.displaySmall, MaterialTheme.colorScheme.onBackground, startDelay = 300)
            Spacer(Modifier.height(6.dp))
            Text(
                "News, events, services and neighbours from every village of Minicoy, in one place.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.riseIn(600),
            )
            Spacer(Modifier.height(22.dp))
            // Google first: one tap, and no confirmation email needed.
            Box(Modifier.surfUp(650)) { GoogleButton(vm) }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.surfUp(740)) { PrimaryButton("Create account with email", { beach.thump(90f); onCreateAccount() }) }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.surfUp(830)) { SecondaryButton("I already have an account", { beach.thump(90f); onLogIn() }) }
            if (s.error != null) { Spacer(Modifier.height(12.dp)); ErrorBanner(s.error) }
        }
    }
}

/** Buttons ride in on a wave: up from below, past their place, and back. */
private fun Modifier.surfUp(delayMillis: Int): Modifier = composed {
    val p = remember { androidx.compose.animation.core.Animatable(0f) }
    val still = com.minicoy.connect.ui.motion.rememberReduceMotion()
    LaunchedEffect(Unit) {
        if (still) p.snapTo(1f)
        else { kotlinx.coroutines.delay(delayMillis.toLong()); p.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.52f, stiffness = 190f)) }
    }
    graphicsLayer { translationY = (1f - p.value) * 130.dp.toPx(); rotationZ = (1f - p.value) * 3f; alpha = (p.value * 1.5f).coerceIn(0f, 1f) }
}

/** Minicoy's live sky (real weather, day or night) over the beach with its island and toys. */
@Composable
private fun IslandHero(beach: Beach, modifier: Modifier, waterline: Float = 0.60f) {
    val container = com.minicoy.connect.ui.appContainer()
    val weatherVm: com.minicoy.connect.ui.weather.WeatherViewModel =
        androidx.lifecycle.viewmodel.compose.viewModel { com.minicoy.connect.ui.weather.WeatherViewModel(container.weatherRepository) }
    val weather by weatherVm.state.collectAsStateWithLifecycle()
    val snap = weather.snapshot
    BeachHero(
        beach,
        sky = snap?.let { com.minicoy.connect.ui.weather.skyFor(it.code) } ?: com.minicoy.connect.ui.weather.Sky.Clear,
        isDay = snap?.isDay ?: (java.time.LocalTime.now(java.time.ZoneId.of("Asia/Kolkata")).hour in 6..17),
        modifier = modifier, waterline = waterline,
    )
}

// ------------------------------------------------------------------ Shared form frame

/**
 * Every sign-in form: a smaller live island hero at the top with a back button,
 * then a sheet that slides up over the sea with the title, subtitle and fields rising in.
 */
@Composable
private fun FormScreen(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize()
            .islandPage()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(Modifier.fillMaxWidth().height(250.dp)) {
            IslandHero(LocalBeach.current, Modifier.fillMaxSize(), waterline = 0.56f)
            TopBarButton(
                Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack,
                modifier = Modifier.statusBarsPadding().padding(8.dp),
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            KineticText(title, MaterialTheme.typography.displaySmall, MaterialTheme.colorScheme.onBackground, startDelay = 120)
            Spacer(Modifier.height(8.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.riseIn(350))
            Spacer(Modifier.height(28.dp))
            Box(Modifier.riseIn(450)) { content() }
            Spacer(Modifier.height(32.dp))
        }
    }
}

// ------------------------------------------------------------------ Sign up / Log in

@Composable
private fun SignUpScreen(vm: AuthViewModel, nav: NavHostController) {
    val s by vm.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    FormScreen(
        title = "Join the community",
        subtitle = "Create your account. We'll email you a code to confirm it.",
        onBack = { nav.popBackStack() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            GoogleButton(vm)
            OrDivider()
            MinicoyTextField(s.name, vm::onName, "Full name", maxLength = 80)
            com.minicoy.connect.ui.components.UsernameField(
                s.username, vm::onUsername, s.usernameProblem, s.usernameChecking, s.usernameOk,
                hint = "How people find and mention you. You can change it later.",
            )
            MinicoyTextField(
                s.email, vm::onEmail, "Email", keyboardType = KeyboardType.Email, maxLength = 120,
                supportingText = "Private. Never shown on your profile.",
            )
            com.minicoy.connect.ui.components.BirthdateField(s.birthdate, vm::onBirthdate)
            MinicoyTextField(
                s.password, vm::onPassword, "Password",
                isPassword = true, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
                onImeAction = { focus.clearFocus(); vm.signUp() },
                supportingText = "At least 8 characters",
            )
            ErrorBanner(s.error)
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Create account", { focus.clearFocus(); vm.signUp() }, loading = s.loading)
            TextButton(
                onClick = { vm.clearMessages(); nav.navigate(LogInRoute) { popUpTo(WelcomeRoute) } },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Already have an account? Log in") }
        }
    }
}

@Composable
private fun LogInScreen(vm: AuthViewModel, nav: NavHostController) {
    val s by vm.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    FormScreen(
        title = "Welcome back",
        subtitle = "Log in to see what's happening on the island.",
        onBack = { nav.popBackStack() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            GoogleButton(vm)
            OrDivider()
            MinicoyTextField(s.email, vm::onEmail, "Email", keyboardType = KeyboardType.Email, maxLength = 120)
            MinicoyTextField(
                s.password, vm::onPassword, "Password",
                isPassword = true, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done,
                onImeAction = { focus.clearFocus(); vm.signIn() },
            )
            TextButton(
                onClick = { vm.clearMessages(); nav.navigate(ForgotRoute) },
                modifier = Modifier.align(Alignment.End),
            ) { Text("Forgot password?") }
            ErrorBanner(s.error)
            PrimaryButton("Log in", { focus.clearFocus(); vm.signIn() }, loading = s.loading)
            TextButton(
                onClick = { vm.clearMessages(); nav.navigate(SignUpRoute) { popUpTo(WelcomeRoute) } },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("New here? Create an account") }
        }
    }
}

@Composable
private fun ForgotPasswordScreen(vm: AuthViewModel, nav: NavHostController) {
    val s by vm.state.collectAsStateWithLifecycle()
    FormScreen(
        title = "Reset password",
        subtitle = "Enter your account's email. We'll send a code to choose a new password.",
        onBack = { nav.popBackStack() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            MinicoyTextField(
                s.email, vm::onEmail, "Email",
                keyboardType = KeyboardType.Email, imeAction = ImeAction.Done,
                onImeAction = vm::sendPasswordReset, maxLength = 120,
            )
            ErrorBanner(s.error)
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Send code", vm::sendPasswordReset, loading = s.loading)
        }
    }
}

// ------------------------------------------------------------------ Check email

@Composable
private fun CheckEmailScreen(vm: AuthViewModel, nav: NavHostController) {
    val s by vm.state.collectAsStateWithLifecycle()
    CodeScreen(
        title = "Confirm your email",
        body = "We sent a code to ${s.email}. Enter it below, or tap the link in the same email.",
        s = s,
        onCode = vm::onCode,
        verifyLabel = "Confirm account",
        onVerify = vm::verifyCode,
        onResend = vm::resendConfirmation,
        extra = {
            TextButton(onClick = {
                if (s.password.isNotEmpty()) vm.signInAfterConfirm()
                else nav.navigate(LogInRoute) { popUpTo(WelcomeRoute) }
            }, enabled = !s.loading) { Text("I used the link, log me in") }
        },
        onBack = { nav.popBackStack() },
    )
}

@Composable
private fun ResetCodeScreen(vm: AuthViewModel, nav: NavHostController, onRecoveryStart: () -> Unit, onRecoveryFailed: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    CodeScreen(
        title = "Check your email",
        body = "If ${s.email} has an account, we sent it a code. Enter it to choose a new password.",
        s = s,
        onCode = vm::onCode,
        verifyLabel = "Continue",
        onVerify = { vm.verifyResetCode(onRecoveryStart, onRecoveryFailed) },
        onResend = vm::resendReset,
        onBack = { nav.popBackStack() },
    )
}

/** Code entry shared by sign-up confirmation and password reset. */
@Composable
private fun CodeScreen(
    title: String,
    body: String,
    s: AuthUiState,
    onCode: (String) -> Unit,
    verifyLabel: String,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onBack: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    FormScreen(title = title, subtitle = body, onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally)) {
                GlowBadge { Icon(Icons.Rounded.MarkEmailRead, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)) }
            }
            MinicoyTextField(
                s.code, onCode, "Code from the email",
                keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done,
                onImeAction = { focus.clearFocus(); onVerify() }, maxLength = 10,
                supportingText = "Codes expire after a while (1 hour by default). Check your spam folder too.",
            )
            if (s.info != null) Text(
                s.info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ErrorBanner(s.error)
            PrimaryButton(verifyLabel, { focus.clearFocus(); onVerify() }, loading = s.loading, enabled = s.code.length >= 6)
            SecondaryButton("Open email app", {
                val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
            })
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = onResend, enabled = s.resendCooldown == 0 && !s.loading) {
                    Text(if (s.resendCooldown > 0) "Resend code in ${s.resendCooldown}s" else "Resend code")
                }
                extra()
            }
        }
    }
}

@Composable
private fun ResultScreen(
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    primary: String,
    onPrimary: () -> Unit,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    loading: Boolean = false,
    error: String? = null,
    info: String? = null,
    footer: @Composable () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxSize()
            .islandPage()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        if (onBack != null) {
            TopBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
        } else Spacer(Modifier.height(48.dp))
        Column(
            Modifier.fillMaxWidth().weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            GlowBadge { icon() }
            Spacer(Modifier.height(32.dp))
            Text(title, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (info != null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (error != null) {
                Spacer(Modifier.height(16.dp))
                ErrorBanner(error)
            }
        }
        Column(Modifier.padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PrimaryButton(primary, onPrimary)
            if (secondary != null) {
                Spacer(Modifier.height(12.dp))
                SecondaryButton(secondary, onSecondary, enabled = !loading)
            }
            footer()
        }
    }
}

// ------------------------------------------------------------------ New password (after reset link)

@Composable
fun SetNewPasswordScreen(onDone: () -> Unit, onCancel: () -> Unit) {
    val container = appContainer()
    val vm: NewPasswordViewModel = viewModel { NewPasswordViewModel(container.authRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.CompositionLocalProvider(LocalBeach provides remember { Beach() }) { FormScreen(
        title = "Choose a new password",
        subtitle = "Make it at least 8 characters. You'll use it to log in from now on.",
        onBack = onCancel,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            MinicoyTextField(s.password, vm::onPassword, "New password", isPassword = true, keyboardType = KeyboardType.Password)
            MinicoyTextField(
                s.confirm, vm::onConfirm, "Repeat new password", isPassword = true,
                keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, onImeAction = { vm.save(onDone) },
            )
            ErrorBanner(s.error)
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Save password", { vm.save(onDone) }, loading = s.loading)
        }
    } }
}

// ------------------------------------------------------------------ Continue with Google

/** Google's standard sign-in button: white (or dark) surface, the four-colour G, clear label. */
@Composable
fun GoogleButton(vm: AuthViewModel, modifier: Modifier = Modifier) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val dark = com.minicoy.connect.ui.theme.LocalDarkTheme.current
    com.minicoy.connect.ui.components.OutlinedButton(
        onClick = { context.findActivity()?.let(vm::signInWithGoogle) },
        enabled = !s.loading,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            containerColor = if (dark) androidx.compose.ui.graphics.Color(0xFF131314) else androidx.compose.ui.graphics.Color.White,
            contentColor = if (dark) androidx.compose.ui.graphics.Color(0xFFE3E3E3) else androidx.compose.ui.graphics.Color(0xFF1F1F1F),
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (dark) androidx.compose.ui.graphics.Color(0xFF8E918F) else androidx.compose.ui.graphics.Color(0xFF747775)),
        modifier = modifier.fillMaxWidth().heightIn(min = 60.dp),
        fx = com.minicoy.connect.ui.motion.TapFx.Whirl,
    ) {
        Image(painterResource(R.drawable.ic_google_g), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text("Continue with Google", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun OrDivider() {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.HorizontalDivider(Modifier.weight(1f))
        Text("or use email", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
        androidx.compose.material3.HorizontalDivider(Modifier.weight(1f))
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
