package com.vknxworks.fluxctrl.ui.signin

import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.common.rememberOnScreen
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*

import com.vknxworks.fluxctrl.data.flux.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.fluxctrl.ui.common.AccountUnreadable
import androidx.compose.material.icons.outlined.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.SignIn
import com.vknxworks.fluxctrl.data.flux.ApiError
import com.vknxworks.fluxctrl.data.flux.Instance
import com.vknxworks.fluxctrl.data.flux.Rest
import com.vknxworks.fluxctrl.data.flux.bool
import com.vknxworks.fluxctrl.data.flux.forgot
import com.vknxworks.fluxctrl.data.flux.get
import com.vknxworks.fluxctrl.data.flux.ipPoll
import com.vknxworks.fluxctrl.data.flux.ipResend
import com.vknxworks.fluxctrl.data.flux.login
import com.vknxworks.fluxctrl.data.flux.loginTotp
import com.vknxworks.fluxctrl.data.flux.register
import com.vknxworks.fluxctrl.data.flux.str
import com.vknxworks.fluxctrl.ui.components.ConfirmDialog
import com.vknxworks.fluxctrl.ui.components.CtrlButton
import com.vknxworks.fluxctrl.ui.components.CtrlTextField
import com.vknxworks.fluxctrl.ui.components.Group
import com.vknxworks.fluxctrl.ui.components.GroupRow
import com.vknxworks.fluxctrl.ui.components.ScreenTopBar
import com.vknxworks.fluxctrl.ui.components.keyboardOnItsSide
import com.vknxworks.fluxctrl.ui.humanize
import com.vknxworks.fluxctrl.ui.lock.GuardWindow
import com.vknxworks.fluxctrl.ui.nav.IpAuthRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.MfaRoute
import com.vknxworks.fluxctrl.ui.nav.RegisterRoute
import com.vknxworks.fluxctrl.ui.nav.SettingsRoute
import com.vknxworks.fluxctrl.ui.nav.SignInRoute
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.Gutter
import com.vknxworks.fluxctrl.ui.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement

/**
 * Signing in, as FluxCtrl for Linux does it: fluxer.com or any self-hosted Fluxer (discovered from /.well-known/fluxer),
 * email or username and password, Fluxer's proof of work solved on the phone, a second factor (authenticator or backup
 * code), approving a sign-in from a new place by email (FluxCtrl waits and continues by itself), creating an account,
 * a password reset email. The session token is sealed on the phone (data/Account.kt).
 */
object SignInFlow {
    /** The server being signed in to (between the steps). */
    var instance: Instance? = null

    /** The second-factor or approval ticket and what the second factor allows. */
    var ticket: String = ""
    var totp: Boolean = false
    var backup: Boolean = false
}

/** FluxCtrl's speech bubble with its two waves. */
@Composable
fun Logo(size: Dp) {
    val ink = CtrlColors.Background
    val fill = CtrlColors.Accent
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val bubble = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(w * 0.08f, w * 0.14f, w * 0.92f, w * 0.72f, w * 0.2f, w * 0.2f))
            moveTo(w * 0.25f, w * 0.66f)
            lineTo(w * 0.46f, w * 0.69f)
            lineTo(w * 0.22f, w * 0.9f)
            close()
        }
        drawPath(bubble, fill)
        for ((k, y) in listOf(0.34f, 0.52f).withIndex()) {
            val p = Path()
            for (i in 0..30) {
                val x = w * (0.24f + 0.52f * i / 30f)
                val yy = w * (y + 0.045f * kotlin.math.sin(i / 30f * 2 * Math.PI.toFloat() + k * 0.9f))
                if (i == 0) p.moveTo(x, yy) else p.lineTo(x, yy)
            }
            drawPath(p, ink, style = Stroke(width = w * 0.065f, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun Hero(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = Gutter))
    Spacer(Modifier.size(6.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter))
    Spacer(Modifier.size(16.dp))
}

@Composable
private fun ErrorLine(text: String?) {
    if (!text.isNullOrEmpty()) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp))
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text, password: Boolean = false, last: Boolean = false, onDone: () -> Unit = {}) {
    CtrlTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard, imeAction = if (last) ImeAction.Done else ImeAction.Next, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp),
    )
}

@Composable
private fun Page(title: String?, content: @Composable () -> Unit) {
    GuardWindow(true)
    Column(Modifier.fillMaxSize().imePadding()) {
        if (keyboardOnItsSide()) Spacer(Modifier.statusBarsPadding()) else if (title != null) ScreenTopBar(title)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) { content() }
    }
}

/** What a sign-in answer means: a token, a second factor, an email approval, or an error to show. */
private suspend fun handleAuth(ctx: android.content.Context, inst: Instance, call: suspend () -> JsonElement, nav: com.vknxworks.fluxctrl.ui.nav.Navigator, setError: (String?) -> Unit) {
    val c = ctx.container
    try {
        val v = call()
        when {
            v["token"].str() != null -> {
                val token = v["token"].str()!!
                val ok = c.signedIn(SignIn(inst, token, v["user_id"].str() ?: v["user"]["id"].str().orEmpty(), v["user"]["username"].str().orEmpty()))
                if (ok) {
                    SignInFlow.instance = null
                    ctx.toast(R.string.signed_in)
                } else setError(ctx.getString(R.string.couldnt_keep_signin))
            }
            v["mfa"].bool() == true -> {
                SignInFlow.ticket = v["ticket"].str().orEmpty()
                SignInFlow.totp = v["totp"].bool() ?: false
                SignInFlow.backup = v["backup_codes"].bool() ?: false
                nav.navigate(MfaRoute)
            }
            v["pending_approval"] != null || v["status"].str() == "pending" -> setError(ctx.getString(R.string.pending_approval))
            else -> setError(ctx.getString(R.string.err_unexpected))
        }
    } catch (e: ApiError.Http) {
        when {
            e.code == "IP_AUTHORIZATION_REQUIRED" -> {
                SignInFlow.ticket = e.body["ticket"].str().orEmpty()
                nav.navigate(IpAuthRoute)
            }
            e.fieldCode() == "INVALID_EMAIL_OR_PASSWORD" -> setError(ctx.getString(R.string.wrong_email_password))
            e.fieldCode() == "INVALID_LOGIN_OR_PASSWORD" -> setError(ctx.getString(R.string.wrong_username_password))
            e.fieldCode() == "INVALID_CODE" -> setError(ctx.getString(R.string.wrong_code))
            e.fieldCode() == "SESSION_TIMEOUT" -> setError(ctx.getString(R.string.took_too_long))
            else -> setError(ctx.humanize(e))
        }
    } catch (e: Exception) {
        setError(ctx.humanize(e))
    }
}

/** The address in the field: what you [typed], also when you emptied it, else the server you used last. */
internal fun serverField(typed: String?, last: String): String = typed ?: last.removePrefix("https://").ifEmpty { Instance.DEFAULT }

/** The first screen without an account: which Fluxer server (fluxer.com or your own). */
@Composable
fun WelcomeScreen() {
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val shut by c.account.unreadable.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    // What you typed, else the server you used last. This page can be made before the saved settings are read.
    var typed by rememberSaveable { mutableStateOf<String?>(null) }
    val server = serverField(typed, settings.lastServer)
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun go() {
        if (busy || server.isBlank()) return
        busy = true
        error = null
        scope.launch {
            try {
                SignInFlow.instance = Rest.discover(c.http, server)
                nav.navigate(SignInRoute)
            } catch (e: ApiError.Http) {
                error = texts.getString(R.string.not_fluxer)
            } catch (e: Exception) {
                error = ctx.humanize(e)
            }
            busy = false
        }
    }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(top = 48.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(64.dp)
        Spacer(Modifier.size(16.dp))
        Text("FluxCtrl", style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.welcome_sub), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
        Spacer(Modifier.size(24.dp))
        if (shut) AccountUnreadable()
        else {
            Field(stringResource(R.string.server), server, { typed = it; error = null }, KeyboardType.Uri, last = true, onDone = { go() })
            Text(stringResource(R.string.server_note), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter))
            ErrorLine(error)
            Spacer(Modifier.size(12.dp))
            CtrlButton(stringResource(if (busy) R.string.looking_up else R.string.continue_), { go() }, Modifier.fillMaxWidth().padding(horizontal = Gutter), icon = Icons.Outlined.Login, enabled = !busy)
        }
        Spacer(Modifier.size(12.dp))
        Group(footer = stringResource(R.string.welcome_footer)) {
            GroupRow(stringResource(R.string.settings), icon = Icons.Outlined.Tune, showChevron = true, onClick = { nav.navigate(SettingsRoute) })
        }
    }
}

/** Email (or username) and password for the chosen server. */
@Composable
fun SignInScreen() {
    com.vknxworks.fluxctrl.ui.lock.SecretScreen()
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val nav = LocalNavigator.current
    val inst = SignInFlow.instance
    if (inst == null) {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val scope = rememberCoroutineScope()
    val username = inst.accountIdentity == "username"
    var login by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var forgot by remember { mutableStateOf(false) }
    fun submit() {
        if (busy) return
        if (login.isBlank() || pass.isEmpty()) {
            error = texts.getString(R.string.fill_both)
            return
        }
        busy = true
        error = null
        scope.launch {
            handleAuth(ctx, inst, { Rest(inst, "", ctx.container.http).login(login.trim(), pass) }, nav) { error = it }
            busy = false
        }
    }
    Page(stringResource(R.string.sign_in)) {
        Hero(stringResource(R.string.sign_in_to, inst.name), inst.host)
        Field(stringResource(if (username) R.string.username else R.string.email), login, { login = it }, if (username) KeyboardType.Text else KeyboardType.Email)
        Field(stringResource(R.string.password), pass, { pass = it }, password = true, last = true, onDone = { submit() })
        ErrorLine(error)
        Spacer(Modifier.size(8.dp))
        CtrlButton(stringResource(if (busy) R.string.signing_in else R.string.sign_in), { submit() }, Modifier.fillMaxWidth().padding(horizontal = Gutter), icon = Icons.Outlined.Login, enabled = !busy)
        Text(stringResource(R.string.pow_note), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
        Group {
            if (inst.registrationMode != "closed") GroupRow(stringResource(R.string.create_account), icon = Icons.Outlined.PersonAdd, showChevron = true, onClick = { nav.navigate(RegisterRoute) })
            if (!username) GroupRow(stringResource(R.string.forgot_password), icon = Icons.Outlined.Password, onClick = { if (login.contains('@')) forgot = true else ctx.toast(R.string.email_first) })
        }
        if (inst.sso) Text(stringResource(R.string.sso_note), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter))
    }
    if (forgot) {
        ConfirmDialog(stringResource(R.string.reset_password_q), stringResource(R.string.reset_password_body, inst.host, login.trim()), stringResource(R.string.send), onDismiss = { forgot = false }) {
            forgot = false
            scope.launch {
                runCatching { Rest(inst, "", ctx.container.http).forgot(login.trim()) }
                    .onSuccess { ctx.toast(R.string.reset_sent) }.onFailure { ctx.toast(ctx.humanize(it)) }
            }
        }
    }
}

/** The second factor: an authenticator code or a backup code. */
@Composable
fun MfaScreen() {
    com.vknxworks.fluxctrl.ui.lock.SecretScreen()
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val inst = SignInFlow.instance ?: run {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val can = SignInFlow.totp || SignInFlow.backup
    fun submit() {
        val c = code.replace(" ", "").replace("-", "")
        if (busy || c.isEmpty() || !can) return
        busy = true
        error = null
        scope.launch {
            handleAuth(ctx, inst, { Rest(inst, "", ctx.container.http).loginTotp(SignInFlow.ticket, c) }, nav) { error = it }
            busy = false
        }
    }
    Page(stringResource(R.string.two_step)) {
        Hero(
            stringResource(R.string.two_step),
            stringResource(if (SignInFlow.totp) R.string.mfa_totp else if (SignInFlow.backup) R.string.mfa_backup else R.string.mfa_passkey_only),
        )
        if (can) {
            Field(stringResource(R.string.code), code, { code = it }, KeyboardType.Text, last = true, onDone = { submit() })
            if (SignInFlow.totp && SignInFlow.backup) Text(stringResource(R.string.mfa_backup_too), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter))
            ErrorLine(error)
            Spacer(Modifier.size(8.dp))
            CtrlButton(stringResource(R.string.verify), { submit() }, Modifier.fillMaxWidth().padding(horizontal = Gutter), enabled = !busy)
        }
    }
}

/** A sign-in from a new place waits until you approve it from the email. */
@Composable
fun IpAuthScreen() {
    com.vknxworks.fluxctrl.ui.lock.SecretScreen()
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val inst = SignInFlow.instance ?: run {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(texts.getString(R.string.waiting_approval)) }
    // Asked only while this page is on screen, and at once when you come back from reading the e-mail.
    val onScreen = rememberOnScreen()
    LaunchedEffect(Unit) {
        val rest = Rest(inst, "", c.http)
        while (isActive) {
            delay(3000)
            onScreen()
            try {
                val v = rest.ipPoll(SignInFlow.ticket)
                if (v["completed"].bool() == true && v["token"].str() != null) {
                    handleAuth(ctx, inst, { v }, nav) { status = it ?: status }
                    break
                }
            } catch (e: Exception) {
                status = ctx.humanize(e)
            }
        }
    }
    Page(stringResource(R.string.check_email)) {
        Hero(stringResource(R.string.check_email), stringResource(R.string.check_email_body))
        Text(status, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
        Group {
            GroupRow(stringResource(R.string.send_again), icon = Icons.Outlined.MailOutline, onClick = {
                scope.launch {
                    runCatching { Rest(inst, "", c.http).ipResend(SignInFlow.ticket) }.onSuccess { ctx.toast(R.string.sent_again) }.onFailure { ctx.toast(ctx.humanize(it)) }
                }
            })
        }
    }
}

/** Creating an account on the server (its terms, date of birth). */
@Composable
fun RegisterScreen() {
    com.vknxworks.fluxctrl.ui.lock.SecretScreen()
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val inst = SignInFlow.instance ?: run {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val scope = rememberCoroutineScope()
    val usernameMode = inst.accountIdentity == "username"
    var email by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var consent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Page(stringResource(R.string.create_account)) {
        Hero(stringResource(R.string.create_account), stringResource(R.string.register_body, inst.host))
        if (!usernameMode) Field(stringResource(R.string.email), email, { email = it }, KeyboardType.Email)
        Field(stringResource(R.string.username), user, { user = it })
        Field(stringResource(R.string.display_name), name, { name = it })
        Field(stringResource(R.string.password_8), pass, { pass = it }, password = true)
        Field(stringResource(R.string.date_of_birth), dob, { dob = it }, KeyboardType.Number, last = true)
        Row(Modifier.fillMaxWidth().clickable { consent = !consent }.padding(horizontal = Gutter - 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(consent, { consent = it }, colors = CheckboxDefaults.colors(checkedColor = CtrlColors.Accent))
            Text(stringResource(R.string.consent), style = MaterialTheme.typography.bodyMedium)
        }
        ErrorLine(error)
        Spacer(Modifier.size(8.dp))
        CtrlButton(stringResource(R.string.create_account_go), {
            if (busy) return@CtrlButton
            busy = true
            error = null
            val body = linkedMapOf<String, Any?>("username" to user.trim(), "global_name" to name.trim(), "password" to pass, "date_of_birth" to dob.trim(), "consent" to consent)
            if (!usernameMode) body["email"] = email.trim()
            body.entries.removeAll { it.value == "" }
            scope.launch {
                handleAuth(ctx, inst, { Rest(inst, "", ctx.container.http).register(body) }, nav) { error = it }
                busy = false
            }
        }, Modifier.fillMaxWidth().padding(horizontal = Gutter), enabled = !busy)
    }
}
