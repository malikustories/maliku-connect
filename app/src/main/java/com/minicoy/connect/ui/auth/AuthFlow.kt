package com.minicoy.connect.ui.auth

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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

@Serializable private data object WelcomeRoute
@Serializable private data object SignUpRoute
@Serializable private data object LogInRoute
@Serializable private data object CheckEmailRoute
@Serializable private data object ForgotRoute
@Serializable private data object ResetCodeRoute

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

    NavHost(nav, startDestination = WelcomeRoute) {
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
    }
}

// ------------------------------------------------------------------ Welcome

@Composable
private fun WelcomeScreen(vm: AuthViewModel, onCreateAccount: () -> Unit, onLogIn: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        IslandHero(Modifier.fillMaxWidth().weight(1f), logoSize = 168.dp)
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 32.dp),
        ) {
            KineticWords("Maliku, together", MaterialTheme.typography.headlineLarge, startDelay = 400)
            Spacer(Modifier.height(8.dp))
            Text(
                "News, events, services and neighbours from every village of Minicoy, in one place.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.riseIn(700),
            )
            Spacer(Modifier.height(28.dp))
            // Google first: one tap, and no confirmation email needed.
            Box(Modifier.riseIn(800)) { GoogleButton(vm) }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.riseIn(880)) { PrimaryButton("Create account with email", onCreateAccount) }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.riseIn(960)) { SecondaryButton("I already have an account", onLogIn) }
            if (s.error != null) { Spacer(Modifier.height(12.dp)); ErrorBanner(s.error) }
        }
    }
}

/**
 * Minicoy's live sky (real weather, day or night), the lighthouse logo floating over it,
 * a slow beam sweeping behind it, gulls drifting and three layers of sea rolling into the page.
 * Pauses itself when reduce-motion is on (the scene clock stops).
 */
@Composable
private fun IslandHero(modifier: Modifier, logoSize: androidx.compose.ui.unit.Dp) {
    val container = com.minicoy.connect.ui.appContainer()
    val weatherVm: com.minicoy.connect.ui.weather.WeatherViewModel =
        androidx.lifecycle.viewmodel.compose.viewModel { com.minicoy.connect.ui.weather.WeatherViewModel(container.weatherRepository) }
    val weather by weatherVm.state.collectAsStateWithLifecycle()
    val snap = weather.snapshot
    val time = com.minicoy.connect.ui.motion.rememberSceneTime()
    val page = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier.clipToBounds()) {
        com.minicoy.connect.ui.weather.SkyScene(
            sky = snap?.let { com.minicoy.connect.ui.weather.skyFor(it.code) } ?: com.minicoy.connect.ui.weather.Sky.Clear,
            isDay = snap?.isDay ?: (java.time.LocalTime.now().hour in 6..17),
            modifier = Modifier.fillMaxSize(),
        ) { }
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value
            val w = size.width; val h = size.height
            // Lighthouse beam: a soft wedge turning slowly behind the logo.
            val c = Offset(w / 2f, h * 0.48f)
            val ang = (t * 0.45f) % (2f * Math.PI.toFloat())
            val reach = maxOf(w, h)
            val spread = 0.16f
            val beam = Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x + reach * kotlin.math.cos(ang - spread), c.y + reach * kotlin.math.sin(ang - spread))
                lineTo(c.x + reach * kotlin.math.cos(ang + spread), c.y + reach * kotlin.math.sin(ang + spread))
                close()
            }
            drawPath(beam, Brush.radialGradient(listOf(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.22f), androidx.compose.ui.graphics.Color.Transparent), c, reach * 0.8f))
            // Gulls: small "v" strokes gliding across.
            repeat(3) { i ->
                val gx = ((t * (18f + i * 6f) + i * 230f) % (w + 120f)) - 60f
                val gy = h * (0.18f + 0.08f * i) + kotlin.math.sin(t * 1.3f + i) * 6.dp.toPx()
                val flap = kotlin.math.sin(t * 6f + i * 2f) * 3.dp.toPx()
                val s = (7 - i).dp.toPx()
                val g = Path().apply { moveTo(gx - s, gy - flap); quadraticTo(gx - s / 2f, gy - s / 2f, gx, gy); quadraticTo(gx + s / 2f, gy - s / 2f, gx + s, gy - flap) }
                drawPath(g, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            fun wave(phase: Float, base: Float, amp: Float, len: Float, color: androidx.compose.ui.graphics.Color) {
                val path = Path().apply {
                    moveTo(0f, h)
                    var x = 0f
                    while (x <= w + 12f) { lineTo(x, base + amp * kotlin.math.sin(2f * Math.PI.toFloat() * x / len + phase)); x += 12f }
                    lineTo(w, h); close()
                }
                drawPath(path, color)
            }
            wave(t * 0.7f, h - 58.dp.toPx(), 8.dp.toPx(), w * 0.8f, accent.copy(alpha = 0.55f))
            wave(-t * 0.9f + 1f, h - 40.dp.toPx(), 7.dp.toPx(), w * 0.65f, androidx.compose.ui.graphics.lerp(accent, androidx.compose.ui.graphics.Color.White, 0.25f).copy(alpha = 0.5f))
            wave(t * 1.1f + 2f, h - 22.dp.toPx(), 6.dp.toPx(), w * 0.55f, page)
        }
        Image(
            painterResource(R.drawable.logo_art),
            contentDescription = "Minicoy Connect",
            modifier = Modifier.align(Alignment.Center).statusBarsPadding().size(logoSize)
                .com_minicoy_float(time)
                .cardIn(200),
        )
    }
}

/** Headline whose words rise in one after another, and wraps on narrow phones. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun KineticWords(text: String, style: androidx.compose.ui.text.TextStyle, startDelay: Int = 0) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.clearAndSetSemantics { contentDescription = text; heading() },
    ) {
        text.split(' ').forEachIndexed { i, word ->
            Text(
                if (i == 0) word else " $word", style = style, color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.riseIn(startDelay + i * 90, distance = 16f),
            )
        }
    }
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
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(Modifier.fillMaxWidth().height(230.dp)) {
            IslandHero(Modifier.fillMaxSize(), logoSize = 96.dp)
            TopBarButton(
                Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack,
                modifier = Modifier.statusBarsPadding().padding(8.dp),
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            KineticWords(title, MaterialTheme.typography.headlineLarge, startDelay = 150)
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
                hint = "How people find and mention you, like @asil. You can change it later.",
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
            .background(MaterialTheme.colorScheme.background)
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
    FormScreen(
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
    }
}

/** Gentle bob, like something floating on the lagoon. */
private fun Modifier.com_minicoy_float(time: androidx.compose.runtime.State<Float>) =
    graphicsLayer { translationY = kotlin.math.sin(time.value * 1.4f) * 6.dp.toPx(); rotationZ = kotlin.math.sin(time.value * 0.9f) * 1.5f }


// ------------------------------------------------------------------ Continue with Google

/** Google's standard sign-in button: white (or dark) surface, the four-colour G, clear label. */
@Composable
fun GoogleButton(vm: AuthViewModel, modifier: Modifier = Modifier) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val dark = com.minicoy.connect.ui.theme.LocalDarkTheme.current
    androidx.compose.material3.OutlinedButton(
        onClick = { context.findActivity()?.let(vm::signInWithGoogle) },
        enabled = !s.loading,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            containerColor = if (dark) androidx.compose.ui.graphics.Color(0xFF131314) else androidx.compose.ui.graphics.Color.White,
            contentColor = if (dark) androidx.compose.ui.graphics.Color(0xFFE3E3E3) else androidx.compose.ui.graphics.Color(0xFF1F1F1F),
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (dark) androidx.compose.ui.graphics.Color(0xFF8E918F) else androidx.compose.ui.graphics.Color(0xFF747775)),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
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
