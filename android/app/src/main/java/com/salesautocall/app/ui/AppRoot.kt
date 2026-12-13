@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)

package com.salesautocall.app.ui

import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.outlined.List
import com.salesautocall.app.ui.design.IosGroup
import com.salesautocall.app.ui.design.IosSwitch
import com.salesautocall.app.ui.design.IosSeparator
import com.salesautocall.app.ui.design.InitialsAvatar
import com.salesautocall.app.ui.design.IosColors
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salesautocall.app.data.Contact
import com.salesautocall.app.data.LeadStage
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.salesautocall.app.data.AppPrefs
import kotlinx.coroutines.launch
import com.salesautocall.app.ui.design.AppColors
import com.salesautocall.app.ui.design.Brand
import com.salesautocall.app.ui.design.gradientCard
import com.salesautocall.app.ui.design.softCard
import com.salesautocall.app.ui.design.AppType
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.salesautocall.app.ui.design.*

@Composable
fun AppRoot(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    var crash by remember { mutableStateOf(AppPrefs.getLastCrash(context)) }

    // Fail-safe for missed assignment pushes: on every foreground, pull leads
    // assigned while the rep was away and alert locally (with sound).
    if (state.signedIn) {
        val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    vm.checkNewAssignments()
                    // Restarts the assistant's "stay quiet for a bit" timer, so
                    // coming back to the app never lands straight on a question.
                    vm.onForeground()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        // The assistant's heartbeat. Everything that decides whether to ask
        // anything lives in tickAssistant(), and on almost every beat the answer
        // is no — a minute is slow enough to cost nothing and quick enough that
        // a callback going red is noticed while it still matters.
        LaunchedEffect(state.assistantOn) {
            while (state.assistantOn) {
                kotlinx.coroutines.delay(60_000L)
                vm.tickAssistant()
            }
        }

        // An owed message, written, then handed to her WhatsApp. Opening the
        // app is not a send. If it does not open, say so — a quiet failure
        // looks like the message went.
        val handoff = state.waHandoff
        LaunchedEffect(handoff?.at) {
            val h = handoff ?: return@LaunchedEffect
            val opened = com.salesautocall.app.data.WhatsAppLauncher.open(context, h.phone, h.text)
            if (opened) vm.markDraftOpened()
            vm.consumeWaHandoff(opened)
        }
        val waNote = state.waNote
        LaunchedEffect(waNote) {
            if (waNote.isNullOrBlank()) return@LaunchedEffect
            android.widget.Toast.makeText(context, waNote, android.widget.Toast.LENGTH_LONG).show()
            vm.consumeWaNote()
        }
    }

    when {
        // Still restoring the saved session → hold on a calm splash so cold
        // start never flashes login → join-company → app.
        !state.authResolved -> BootSplash()
        state.signedIn -> MainShell(vm)
        else -> LoginScreen(vm)
    }

    // In-app softphone call overlay.
    if (state.signedIn && state.cloudCallNumber != null) {
        SoftphoneScreen(vm)
    }

    // Post-call disposition overlay.
    if (state.signedIn && state.postCallContactId != null) {
        PostCallDispositionSheet(vm)
    }

    // The assistant's own question — never at the same time as the sheet above
    // (tickAssistant refuses to arm one while a disposition is open).
    if (state.signedIn && state.assistantAsk != null) {
        AssistantPromptSheet(vm)
    }

    // The same visit question, out loud. Only ever opened by the rep (the
    // visit card, or Home's "Waiting on an outcome"); tickAssistant stays
    // quiet while it is open.
    if (state.signedIn && state.voice != null) {
        VoiceCoachSheet(vm)
    }

    // Full-screen Settings overlay (below lead detail, so a lead opened from
    // settings shows on top and settings is dismissed cleanly).
    if (state.signedIn && state.showSettings) {
        SettingsScreen(vm, onBack = { vm.closeSettings() })
    }

    // Full-screen lead detail overlay.
    if (state.signedIn && state.leadDetailId != null) {
        LeadDetailScreen(vm)
    }

    // Quick "add a lead" sheet.
    if (state.signedIn && state.showAddLead) {
        AddLeadSheet(vm)
    }

    // Scan list wizard (free, no limit).
    if (state.signedIn && state.showScanList) {
        ScanListScreen(vm)
    }

    // Coach anywhere: a small orb tucked into the right edge, on every main
    // screen and the lead page. Never over a call, a post-call sheet, the
    // assistant's question or Settings. It never opens by itself.
    if (state.signedIn && state.authResolved && state.cloudCallNumber == null &&
        state.postCallContactId == null && state.assistantAsk == null &&
        !state.showSettings && !state.showAddLead && !state.showScanList && !state.coachOpen && state.coachOn
    ) {
        CoachDock(vm, state)
    }

    // The in-app SIM call cockpit was removed — it floated over the phone's own
    // in-call screen and was laggy without adding value (the native dialer handles
    // mute/speaker/end, and recordings are harvested automatically after the call).

    crash?.let { text ->
        AlertDialog(
            onDismissRequest = { AppPrefs.clearLastCrash(context); crash = null },
            title = { Text("Something went wrong") },
            text = {
                Text("The app ran into an issue last time. If this keeps happening, contact your admin.",
                    style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = {
                TextButton(onClick = { AppPrefs.clearLastCrash(context); crash = null }) { Text("OK") }
            },
        )
    }
}

/**
 * The update, out of the way. Sits above the bottom bar, shows how far the
 * download has got, and taps back open — so "an update is running" is visible
 * without being in the way of the next call.
 */
@Composable
private fun MinimizedUpdateChip(progress: Float, onExpand: () -> Unit) {
    val pct = (progress * 100).toInt().coerceIn(0, 100)
    Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier.clickable { onExpand() },
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    progress = progress,
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                Text(
                    "Update $pct%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/** A quick single-lead create sheet — the missing "Add Lead" action. */
@Composable
private fun AddLeadSheet(vm: MainViewModel) {
    val app by vm.state.collectAsState()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var project by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    BackHandler { vm.closeAddLead() }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center,
    ) {
        // An iOS form sheet: Cancel on the left, the title in the middle, one
        // white group of plain fields, one blue button. No outlined boxes.
        Column(
            Modifier.fillMaxWidth(0.92f).clip(Radii.card).background(AppColors.Canvas)
                .verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp)) {
                TextButton(onClick = { vm.closeAddLead() }, modifier = Modifier.align(Alignment.CenterStart)) {
                    Text("Cancel", style = AppType.body, color = AppColors.Indigo)
                }
                Text("New lead", style = AppType.headline, color = AppColors.TextPrimary,
                    modifier = Modifier.align(Alignment.Center))
            }
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(Radii.card)
                    .background(AppColors.Surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppTextField(phone, { phone = it }, label = "Phone", keyboardType = KeyboardType.Phone)
                AppTextField(name, { name = it }, label = "Name")
                AppTextField(project, { project = it }, label = "Project or location")
                AppTextField(budget, { budget = it }, label = "Budget (for example 45 lakh)")
                AppTextField(note, { note = it }, label = "Note", singleLine = false)
            }
            Text(
                "Only the phone number is needed. You can fill the rest later.",
                style = AppType.meta, color = AppColors.TextSecondary,
                modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 6.dp),
            )
            // A refused add used to be invisible here: the button went back
            // to "Add lead" and nothing said why.
            app.error?.let {
                Text(it, style = AppType.footnote, color = AppColors.Danger,
                    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp))
            }
            PrimaryButton(
                if (app.addingLead) "Adding…" else "Add lead",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth(),
                enabled = !app.addingLead && phone.count { it.isDigit() } >= 7,
            ) { vm.addLead(name, phone, project, budget, note) }
        }
    }
}

/** Calm branded splash shown while the saved session is being restored. */
@Composable
private fun BootSplash() {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("Call Pro AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(18.dp))
            CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp)
        }
    }
}

@Composable
private fun LoginScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    var signUp by remember { mutableStateOf(false) }
    var role by remember { mutableStateOf("salesperson") } // "admin" | "salesperson"
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var companyName by remember { mutableStateOf("") }
    var companyCode by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(AppPrefs.getLastEmail(context)) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    val isAdmin = role == "admin"

    // Valid = the same checks the button used to run after a tap, so the
    // primary simply stays grey until they all pass.
    val valid = if (signUp) {
        fullName.isNotBlank() && (if (isAdmin) companyName.isNotBlank() else companyCode.isNotBlank()) &&
            email.trim().contains("@") && password.length >= 6
    } else {
        email.trim().contains("@") && password.isNotBlank()
    }
    val submit = {
        val err = if (signUp) {
            when {
                fullName.isBlank() -> "Please enter your full name."
                isAdmin && companyName.isBlank() -> "Enter a name for your company."
                !isAdmin && companyCode.isBlank() -> "Enter the Company code from your admin."
                !email.trim().contains("@") -> "Please enter a valid email address."
                password.length < 6 -> "Password must be at least 6 characters."
                else -> null
            }
        } else {
            when {
                !email.trim().contains("@") -> "Please enter a valid email address."
                password.isBlank() -> "Please enter your password."
                else -> null
            }
        }
        formError = err
        if (err == null) {
            AppPrefs.setLastEmail(context, email.trim())
            if (signUp) vm.signUp(email.trim(), password, fullName, phone, role, companyName, companyCode)
            else vm.signIn(email.trim(), password)
        }
    }

    Column(
        Modifier.fillMaxSize().background(AppColors.Canvas).verticalScroll(rememberScrollState())
            .padding(horizontal = Space.l, vertical = Space.xxxl),
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(Space.xxl))
        // Brand mark: the app icon shape, the name, one line of purpose.
        // Flat system-blue disc, no glow ring or shadow — the app icon, plainly.
        Box(
            Modifier.size(72.dp).align(Alignment.CenterHorizontally)
                .clip(androidx.compose.foundation.shape.CircleShape).background(AppColors.Indigo),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(Space.l))
        Text("Call Pro AI",
            style = AppType.title2.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = AppColors.TextPrimary,
            modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(
            if (signUp) "Create your account" else "Sign in to start your day",
            style = AppType.footnote, color = AppColors.TextSecondary,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(Space.xxl))

        Column(Modifier.fillMaxWidth().softCard(Radii.sheet, elevation = 16.dp).padding(Space.l)) {
        if (signUp) {
            IosSegmented(
                options = listOf("Join a company", "Create a company"),
                selectedIndex = if (isAdmin) 1 else 0,
                onSelect = { idx -> role = if (idx == 1) "admin" else "salesperson"; formError = null },
            )
            Text(
                if (isAdmin) "You become the admin and get an invite code for your team."
                else "Use the 6-letter company code your admin gave you.",
                style = AppType.footnote, color = AppColors.TextSecondary,
                modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.s),
            )
            Spacer(Modifier.height(Space.xxl))
            LoginField("Full name", fullName, { fullName = it }, Icons.Default.Person,
                modifier = Modifier.autofill(listOf(AutofillType.PersonFullName)) { fullName = it })
            Spacer(Modifier.height(Space.m))
            if (isAdmin) {
                LoginField("Company name", companyName, { companyName = it }, Icons.Default.Business)
            } else {
                LoginField("Company code", companyCode, { companyCode = it.uppercase() }, Icons.Default.Key,
                    placeholder = "e.g. EB5FC8")
            }
            Spacer(Modifier.height(Space.m))
            LoginField("Phone (optional)", phone, { phone = it }, Icons.Default.Phone,
                keyboard = KeyboardType.Phone,
                modifier = Modifier.autofill(listOf(AutofillType.PhoneNumber)) { phone = it })
            Spacer(Modifier.height(Space.m))
        }

        LoginField("Email", email, { email = it }, Icons.Default.Email,
            keyboard = KeyboardType.Email, placeholder = "name@company.com",
            modifier = Modifier.autofill(listOf(AutofillType.EmailAddress, AutofillType.Username)) { email = it })
        Spacer(Modifier.height(Space.m))
        LoginField("Password", password, { password = it }, Icons.Default.Lock,
            keyboard = KeyboardType.Password,
            placeholder = if (signUp) "At least 6 characters" else null,
            hidden = !showPassword,
            trailing = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password",
                        tint = AppColors.TextTertiary, modifier = Modifier.size(20.dp),
                    )
                }
            },
            modifier = Modifier.autofill(listOf(AutofillType.Password)) { password = it })
        Spacer(Modifier.height(Space.xxl))

        PrimaryButton(
            when {
                state.loading -> "Please wait…"
                signUp && isAdmin -> "Create company"
                signUp -> "Create account"
                else -> "Sign in"
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = valid && !state.loading,
        ) { submit() }

        (formError ?: state.error)?.let {
            Spacer(Modifier.height(Space.m))
            Text(it, style = AppType.footnote, color = AppColors.Danger, modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Spacer(Modifier.height(Space.s))
        GhostButton(
            if (signUp) "Already have an account? Sign in" else "New here? Create an account",
            modifier = Modifier.fillMaxWidth(),
        ) { signUp = !signUp; formError = null }
        }
    }
}

/** A labelled iOS-style field: label above, leading icon, white fill, no outline. */
@Composable
private fun LoginField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    placeholder: String? = null,
    hidden: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = AppType.label, color = AppColors.TextPrimary,
            modifier = Modifier.padding(start = Space.xs, bottom = Space.s))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(Radii.control).background(AppColors.Canvas)
                .border(1.dp, AppColors.Border, Radii.control)
                .padding(start = 6.dp, end = if (trailing != null) Space.xs else Space.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(AppColors.IndigoSoft),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = AppColors.Indigo, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(Space.m))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty() && placeholder != null) {
                    Text(placeholder, style = AppType.body, color = AppColors.TextTertiary, maxLines = 1)
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = value, onValueChange = onChange, singleLine = true,
                    textStyle = AppType.body.copy(color = AppColors.TextPrimary),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(AppColors.Indigo),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                    modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
                )
            }
            trailing?.invoke()
        }
    }
}

private sealed class Tab(val route: String, val label: String) {
    data object Home : Tab("home", "Dashboard")
    data object Leads : Tab("leads", "Leads")
    data object Dialer : Tab("dialer", "Dialer")
    data object Campaign : Tab("campaign", "Call List")
    data object Calls : Tab("calls", "Calls")
    data object Team : Tab("team", "Reports")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShell(vm: MainViewModel) {
    val state by vm.state.collectAsState()

    if (state.company == null && !state.loading && state.profile != null) {
        RequireCompanyScreen(vm)
        return
    }

    val nav = rememberNavController()

    // Call history sits on the bottom bar; Reports stays one tap away in the drawer.
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val currentRoute = nav.currentBackStackEntryAsState().value?.destination?.route

    LaunchedEffect(state.requestedContactId) {
        if (state.requestedContactId != null) {
            nav.navigate("leads") {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    // A bottom-nav tap from inside an overlay (lead detail / settings) routes here.
    LaunchedEffect(state.pendingTab) {
        state.pendingTab?.let { route ->
            nav.navigate(route) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            vm.consumeTab()
        }
    }
    // "More" tapped from an overlay's bottom bar → open the drawer.
    LaunchedEffect(state.pendingDrawer) {
        if (state.pendingDrawer) {
            drawerState.open()
            vm.consumeDrawer()
        }
    }

    // A newer build was published → offer a one-tap in-app update. Forced updates
    // can't be dismissed; once started, the prompt shows a downloading state.
    //
    // The download begins on its own the moment an update is found, and it used
    // to hold the whole screen until it finished — a rep mid-shift simply had to
    // stop calling and watch a progress bar. It can now be pushed aside: the
    // download carries on in the background and a small chip shows the progress,
    // so the shift never pauses for a build.
    state.update?.let { rel ->
        val downloading = state.updateDownloading
        if (state.updateMinimized) {
            MinimizedUpdateChip(state.updateProgress) { vm.expandUpdate() }
            return@let
        }
        AlertDialog(
            // While downloading, back / outside-tap tucks it away rather than
            // doing nothing — including for a forced update, which still has to
            // be installed, just not stared at.
            onDismissRequest = {
                when {
                    downloading -> vm.minimizeUpdate()
                    !rel.forced -> vm.dismissUpdate()
                }
            },
            title = { Text(if (rel.forced) "Update required" else "Update available") },
            text = {
                Column {
                    // Short on purpose. This dialog interrupts a calling shift,
                    // so it says the version, one line of why, and gets out of
                    // the way. Always a generic, customer-safe line — never raw
                    // release notes, which could carry repo/branch/PR internals.
                    Text(
                        if (rel.forced) "Version ${rel.versionName}. Please install to keep using the app."
                        else "Version ${rel.versionName}. Speed improvements and fixes.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (downloading) {
                        Spacer(Modifier.height(14.dp))
                        val pct = (state.updateProgress * 100).toInt().coerceIn(0, 100)
                        com.salesautocall.app.ui.design.GradientProgress(state.updateProgress)
                        Spacer(Modifier.height(6.dp))
                        Text("Downloading $pct% — the installer opens on its own.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                if (downloading) {
                    // The one thing a rep on a shift actually needs here.
                    // The one thing a rep mid-shift actually needs: get this
                    // box off the screen and let the download finish in the
                    // background. Was "Chhota karo — kaam karne do".
                    TextButton(onClick = { vm.minimizeUpdate() }) { Text("Keep working") }
                } else {
                    TextButton(onClick = { vm.installUpdate() }) { Text("Update now") }
                }
            },
            dismissButton = {
                if (!rel.forced && !downloading) {
                    TextButton(onClick = { vm.dismissUpdate() }) { Text("Later") }
                }
            },
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppDrawer(
                userName = state.profile?.fullName ?: "Your account",
                role = state.profile?.role ?: "salesperson",
                companyName = state.company?.name,
                currentRoute = currentRoute,
                // Call now, not every pending callback. A failed due read with
                // nothing kept is a dash — a 0 there would be a quiet day.
                callNow = if (state.workStatesError != null && state.workByLead.isEmpty()) "—"
                    else callNowContacts(state.leads, state.workByLead).size.toString(),
                siteVisits = state.leads.count { it.status == "site_visit" },
                pipelineValue = pipelineValue(state.leads, state.leadStages),
                coachOn = state.coachOn,
                checkingUpdate = state.checkingUpdate,
                onCoachToggle = { vm.setCoachOn(it) },
                onCheckUpdate = { vm.checkForUpdate(manual = true) },
                onNavigate = { route ->
                    vm.clearMessage()
                    scope.launch { drawerState.close() }
                    if (route == "add_lead") vm.openAddLead()
                    else if (route == "scan_list") vm.openScanList()
                    else nav.navigate(route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onSettings = {
                    scope.launch { drawerState.close() }
                    vm.openSettings()
                },
                onSignOut = {
                    scope.launch { drawerState.close() }
                    vm.signOut()
                },
            )
        },
    ) {
        val topRoute = nav.currentBackStackEntryAsState().value?.destination?.route
        Scaffold(
            topBar = {
                // Leads draws its own iOS large-title bar, so no heavy app bar there.
                if (topRoute != Tab.Leads.route) TopAppBar(
                    title = {
                        Column {
                            Text("Call Pro AI", style = com.salesautocall.app.ui.design.AppType.headline,
                                color = com.salesautocall.app.ui.design.AppColors.TextPrimary)
                            Text("Real Estate Sales Simplified", style = com.salesautocall.app.ui.design.AppType.meta,
                                color = com.salesautocall.app.ui.design.AppColors.TextSecondary)
                        }
                    },
                    navigationIcon = {
                        Box(Modifier.padding(start = 8.dp)) {
                            com.salesautocall.app.ui.design.GlassIconButton(Icons.Default.Menu, "Menu") { scope.launch { drawerState.open() } }
                        }
                    },
                    actions = {
                        // THE AI COACH LIVES IN THE HEADER NOW.
                        //
                        // As a floating bubble it collided with something in
                        // every corner it was tried: top-right sat on the
                        // pipeline card's buttons, bottom-left on the lead
                        // cards' avatars, bottom-right squarely on a card's
                        // Call button — the one control a rep must never miss.
                        // A floating layer over a scrolling list will always
                        // land on somebody's content eventually. In the bar it
                        // cannot, and it is still one tap from every screen.
                        // Visible, reachable from every screen, and SECONDARY.
                        // In accent blue it competed with the Call buttons below
                        // it for the same attention; the one thing on this screen
                        // that should be the brightest is the button that dials.
                        // Same weight as Settings now — the sparkle is what makes
                        // it findable, not the colour.
                        if (state.coachOn) com.salesautocall.app.ui.design.GlassIconButton(Icons.Default.AutoAwesome, "AI Coach") { vm.openCoach() }
                        com.salesautocall.app.ui.design.GlassIconButton(Icons.Default.Settings, "Settings") { vm.openSettings() }
                        Spacer(Modifier.width(8.dp))
                    },
                    // Apple bar: the grouped canvas, graphite icons, no gradient.
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = com.salesautocall.app.ui.design.AppColors.Canvas,
                        titleContentColor = com.salesautocall.app.ui.design.AppColors.TextPrimary,
                        navigationIconContentColor = com.salesautocall.app.ui.design.AppColors.TextPrimary,
                        actionIconContentColor = com.salesautocall.app.ui.design.AppColors.TextPrimary,
                    ),
                )
            },
            bottomBar = {
                val route = nav.currentBackStackEntryAsState().value?.destination?.route
                fun go(r: String) {
                    vm.clearMessage()
                    nav.navigate(r) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                Column {
                    // The call that hasn't been written up yet, one line above
                    // the bottom bar. It sits here rather than inside a tab so
                    // it follows the rep wherever they go next — which is the
                    // whole point: the old popup caught them because it blocked
                    // the screen, and this has to catch them without doing that.
                    // Coaching time: slides up at the first break after 5+
                    // calls; hides the moment a call starts. Never blocks.
                    if (state.coachOn) CoachMomentBar(vm, state)
                    PendingUpdateBar(vm)
                    // The way back out of a mis-tap. Here, next to the nudge
                    // bar, because the sheet that recorded the outcome has
                    // already closed by the time the rep realises — an undo
                    // living on that sheet would never be seen.
                    UndoOutcomeBar(vm)
                    FloatingCallBar(
                        current = route,
                        onTab = { go(it) },
                        onDial = { go(Tab.Dialer.route) },
                        onMore = { scope.launch { drawerState.open() } },
                        moreOpen = drawerState.isOpen,
                        // Call now only — the same funnel and the same number
                        // as Home's "Call now", never the row total.
                        followUpsBadge = remember(
                            state.leads, state.workByLead, state.leadsFetched, state.leadsFetchFailed, state.workStatesError,
                        ) {
                            buildTodayFunnel(
                                state.leads, state.workByLead, state.leadsFetched, state.leadsFetchFailed, state.workStatesError,
                            ).callNow
                        },
                    )
                }
            },
        ) { padding ->

            Box(Modifier.padding(padding)) {
            Column {
                NavHost(
                    nav,
                    startDestination = Tab.Home.route,
                    // Instant tab switches — the default ~700ms crossfade reads as lag.
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None },
                ) {
                    composable(Tab.Home.route) {
                        HomeScreen(
                            vm,
                            onOpenFollowUps = { nav.navigate("followups") },
                            onOpenLeads = {
                                nav.navigate(Tab.Leads.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNavigate = { route ->
                                if (route == "add_lead") vm.openAddLead()
                    else if (route == "scan_list") vm.openScanList()
                                else nav.navigate(route) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(Tab.Leads.route) {
                        LeadsScreen(
                            vm,
                            onMenu = { scope.launch { drawerState.open() } },
                            onStartCampaign = {
                                nav.navigate(Tab.Campaign.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        )
                    }
                    composable(Tab.Dialer.route) { DialerScreen(vm) }
                    composable(Tab.Campaign.route) {
                        CampaignScreen(vm, onPickLeads = {
                            vm.requestLeadSelect()
                            nav.navigate(Tab.Leads.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        })
                    }
                    composable(Tab.Team.route) {
                        TeamScreen(
                            vm,
                            onCampaigns = { nav.navigate("analytics") },
                            onCallHistory = { nav.navigate("calls") },
                        )
                    }
                    composable("followups") { FollowUpsScreen(vm, onBack = { nav.popBackStack() }) }
                    composable("attendance") { AttendanceScreen(vm, onBack = { nav.popBackStack() }) }
                    composable("my_report") { MyReportScreen(vm, onBack = { nav.popBackStack() }) }
                    composable("calendar") { CalendarScreen(vm, onBack = { nav.popBackStack() }) }
                    composable("ai") { AiAssistantScreen(vm, onBack = { nav.popBackStack() }) }
                    composable("calls") { CallsScreen(vm) }
                    composable("analytics") {
                        AnalyticsScreen(vm, onOpen = { id, name ->
                            vm.openCampaign(id, name)
                            nav.navigate("campaign_detail")
                        })
                    }
                    composable("campaign_detail") {
                        CampaignDetailScreen(
                            vm,
                            onBack = { nav.popBackStack() },
                            onStarted = {
                                nav.navigate(Tab.Campaign.route) {
                                    popUpTo(Tab.Campaign.route) { inclusive = false }
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                }
            }

            if (state.coachOpen) {
                CoachSheet(
                    panel = state.coachPanel,
                    loading = state.coachLoading,
                    picks = state.coachPicks,
                    picksLoading = state.coachPicksLoading,
                    picksReady = state.coachPicksReady,
                    picksError = state.coachPicksError,
                    resolveLead = { id -> state.leads.firstOrNull { l -> l.id == id } },
                    objection = state.coachObjection,
                    onObjectionChange = { vm.setCoachObjection(it) },
                    rebuttal = state.coachRebuttal,
                    rebuttalLoading = state.coachRebuttalLoading,
                    onGetRebuttal = { vm.getCoachRebuttal(it) },
                    onClearRebuttal = { vm.clearCoachRebuttal() },
                    ask = state.coachAsk,
                    onAskChange = { vm.setCoachAsk(it) },
                    answer = state.coachAnswer,
                    answerLoading = state.coachAnswerLoading,
                    onAsk = { vm.askCoach() },
                    onClearAnswer = { vm.clearCoachAnswer() },
                    onCall = { phone ->
                        vm.closeCoach()
                        vm.dialManual(phone)
                    },
                    onDismiss = { vm.closeCoach() },
                )
            }
            }
        }
    }
}

// ---- The app's one jade accent, theme-aware. ----
// The app is light-only since Theme.kt dropped the dark scheme, so the dark
// branch here could only ever return a colour tuned for a dark background —
// bright indigo on a white card. Parameter kept so the ~5 call sites stay
// compiling untouched; it is deliberately ignored.
@Suppress("UNUSED_PARAMETER")
internal fun jadeAccent(dark: Boolean) = AppColors.Indigo

// CoachBubble is deleted. A floating layer over a scrolling list lands on
// somebody's content eventually — it hit the pipeline buttons, then the lead
// avatars, then a card's Call button. The coach lives in the app bar.

@Composable
private fun AiSpark(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "ai")
    val pulse by t.animateFloat(
        initialValue = 0.82f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val spin by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "spin",
    )
    Canvas(modifier) {
        val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f

        // A four-point star, built from two curves that pinch at the waist —
        // the "sparkle" shape an assistant is read as everywhere.
        fun spark(centre: androidx.compose.ui.geometry.Offset, radius: Float, alpha: Float) {
            val waist = radius * 0.30f
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(centre.x, centre.y - radius)
                quadraticBezierTo(centre.x + waist, centre.y - waist, centre.x + radius, centre.y)
                quadraticBezierTo(centre.x + waist, centre.y + waist, centre.x, centre.y + radius)
                quadraticBezierTo(centre.x - waist, centre.y + waist, centre.x - radius, centre.y)
                quadraticBezierTo(centre.x - waist, centre.y - waist, centre.x, centre.y - radius)
                close()
            }
            drawPath(p, Color.White.copy(alpha = alpha))
        }

        spark(c, r * 0.92f * pulse, 0.97f)

        // The companion, orbiting slowly. Half a turn behind so the two are
        // never at their brightest together — it keeps the mark from reading
        // as a symmetrical logo and makes the movement noticeable at 24dp.
        val rad = Math.toRadians(spin.toDouble())
        val orbit = androidx.compose.ui.geometry.Offset(
            c.x + (r * 0.74f) * kotlin.math.cos(rad).toFloat(),
            c.y + (r * 0.74f) * kotlin.math.sin(rad).toFloat(),
        )
        spark(orbit, r * 0.26f * (1.82f - pulse), 0.85f)
    }
}

/**
 * The coach sheet: last-call feedback (kya acha tha / kya better ho sakta hai —
 * one point each, never a lecture) + the 10 AM "kal ka din" / 6 PM "aaj ka din"
 * brief. Opened from the AI Coach button in the app bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoachSheet(
    panel: com.salesautocall.app.data.CoachPanel?,
    loading: Boolean,
    picks: List<com.salesautocall.app.data.FocusPick> = emptyList(),
    picksLoading: Boolean = false,
    picksReady: Boolean = false,
    picksError: String? = null,
    resolveLead: (String) -> com.salesautocall.app.data.Contact? = { null },
    objection: String = "",
    onObjectionChange: (String) -> Unit = {},
    rebuttal: String? = null,
    rebuttalLoading: Boolean = false,
    onGetRebuttal: (String) -> Unit = {},
    onClearRebuttal: () -> Unit = {},
    ask: String = "",
    onAskChange: (String) -> Unit = {},
    answer: String? = null,
    answerLoading: Boolean = false,
    onAsk: () -> Unit = {},
    onClearAnswer: () -> Unit = {},
    onCall: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            // The "Hide / Bada karo" button that used to sit at the end of this
            // row is gone with the floating bubble it shrank. With the coach in
            // the app bar there is nothing to minimise, and a button that does
            // nothing is worse than no button.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AI Coach", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))

            when {
                loading && panel == null -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                panel == null -> Text(
                    "Coach could not load right now. Try again in a bit.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    // Last call FIRST — the rating + guidance the rep opens the
                    // coach for. Kept at the very front so it's never missed.
                    panel.coaching?.let { c ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Last call" + (c.leadName?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    c.rating?.let { r ->
                                        Text(
                                            "$r/5",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                c.good?.takeIf { it.isNotBlank() }?.let {
                                    Spacer(Modifier.height(6.dp))
                                    Text("$it", style = MaterialTheme.typography.bodyMedium)
                                }
                                // Only shown when the coach actually has a useful suggestion —
                                // a good call gets pure motivation, no forced "improve".
                                c.improve?.takeIf { it.isNotBlank() }?.let {
                                    Spacer(Modifier.height(6.dp))
                                    Text("$it", style = MaterialTheme.typography.bodyMedium)
                                }
                                if ((c.rating ?: 0) >= 4 && c.improve.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Great call. Keep going like this.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    // Motivation + plan below the score: the day brief and one tip.
                    panel.brief?.let { b ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    if (b.slot == "morning") "Yesterday" else "Today",
                                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(b.content, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    panel.tip?.takeIf { it.isNotBlank() }?.let { t ->
                        Card(
                            Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    "Today's tip",
                                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    t, style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (panel.brief == null && panel.coaching == null) {
                        Text(
                            "No call long enough to coach on yet — 30 seconds or more. " +
                                "Make one good call and the coaching shows up here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // ---- "Aaj ke 5" — the AI sales manager's next-best calls, each with
            // a ready-to-speak opener. One tap = dialing. THE founder-demo moment.
            Spacer(Modifier.height(14.dp))
            Text("Today's 5 — call these first", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            when {
                picksLoading -> Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                }
                picksError != null && picks.isEmpty() -> Text(
                    picksError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                picks.isEmpty() -> Text(
                    if (picksReady) "No focus calls today. Call now is still the list to work."
                    else "Reading your leads — your best 5 calls for today will show up here shortly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (picksError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> picks.forEach { p ->
                    val lead = resolveLead(p.contactId)
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        lead?.name?.takeIf { it.isNotBlank() } ?: lead?.phone ?: "Lead",
                                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                    if (p.reason.isNotBlank()) {
                                        Text(
                                            p.reason, style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary, maxLines = 2,
                                        )
                                    }
                                }
                                lead?.phone?.let { ph ->
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onCall(ph) },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Call, contentDescription = "Call",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            if (p.opener.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "\"${p.opener}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            // ---- 💬 Ask the coach — open two-way Q&A. Rep kuch bhi poochhe
            // (Hindi/Hinglish/English), jawab company brain (playbook + guidebook
            // + past wins) se aata hai, hamesha agle funnel step ki taraf.
            Spacer(Modifier.height(16.dp))
            Text("Ask the coach", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Ask anything — pitch, price, follow-up, or how to get a site visit. The coach will guide you.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = ask,
                onValueChange = onAskChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("For example: how do I get this lead to a site visit?") },
                maxLines = 4,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onAsk,
                enabled = ask.isNotBlank() && !answerLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (answerLoading) "Thinking…" else "Ask →", fontWeight = FontWeight.Bold)
            }
            answer?.let { a ->
                Spacer(Modifier.height(12.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "COACH", style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(a.trim(), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { clipboard.setText(AnnotatedString(a.trim())) }) { Text("Copy") }
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = onClearAnswer) { Text("New question") }
                        }
                    }
                }
            }

            // ---- 🛡️ Objection Buster — customer ne mana kiya, turant sahi jawab.
            // RAG-grounded (company ke apne prices/offers/closing lines se), kisi
            // bhi screen se mid-call. Kisi open lead ki zaroorat nahi.
            Spacer(Modifier.height(16.dp))
            Text("Objection Buster", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Customer said no? Tap or type it and get the reply to use.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "Too expensive", "Location too far", "Need to discuss at home",
                    "Just thinking about it", "Loan problem", "Cheaper elsewhere",
                ).forEach { c ->
                    FilterChip(
                        selected = false,
                        onClick = { if (!rebuttalLoading) { onObjectionChange(c); onGetRebuttal(c) } },
                        label = { Text(c) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = objection,
                onValueChange = onObjectionChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("What did the customer say?") },
                maxLines = 3,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { onGetRebuttal(objection) },
                enabled = objection.isNotBlank() && !rebuttalLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (rebuttalLoading) "Thinking…" else "Get the reply →", fontWeight = FontWeight.Bold)
            }
            rebuttal?.let { r ->
                Spacer(Modifier.height(12.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "Say this", style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(r.trim(), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { clipboard.setText(AnnotatedString(r.trim())) }) { Text("Copy") }
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = onClearRebuttal) { Text("New question") }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The floating call bar — the app's bottom navigation, shared by MainShell and
 * the full-screen overlays (lead detail / settings). Four quiet destinations and
 * a raised centre **Dial** button: the telecaller's whole day is one thumb-tap
 * from anywhere. [current] highlights home/leads/calls; [onDial] opens the
 * dialer, [onMore] the drawer.
 */
@Composable
internal fun FloatingCallBar(
    current: String?,
    onTab: (String) -> Unit,
    onDial: () -> Unit,
    onMore: () -> Unit,
    /**
     * The raised Dial. Off on the lead page, which has its own Call button for
     * the lead it is showing — two indigo phone buttons forty pixels apart, one
     * ringing this customer and one opening a keypad, was the founder's "do call
     * ke button ho gae h". The four tabs stay; only the duplicate goes.
     */
    showDial: Boolean = true,
    /** The drawer is open, so the More slot is the destination you are on. */
    moreOpen: Boolean = false,
    /** People to call now, shown on Follow Ups. Null or 0 shows nothing. */
    followUpsBadge: Int? = null,
) {
    // Light-only now — the dark arms of these three were dead the moment the
    // dark colour scheme went, and worse than dead: they would have painted a
    // dark pill onto a light app for anyone whose phone is set to dark.
    val jade = AppColors.Indigo
    val pill = AppColors.Surface
    val hair = AppColors.Border
    // Kept deliberately darker than a normal secondary: inactive labels were
    // washing out in sunlight, which is where a telecaller actually works.
    val unsel = AppColors.TextSecondary
    // Apple tab bar: flat, translucent white, a hairline on top. The Dial
    // stays in the middle as a plain blue circle in the row — same action,
    // no raised "cut-out" ring.
    Column(Modifier.fillMaxWidth().background(pill.copy(alpha = 0.96f))) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(hair))
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Follow Ups takes the slot Call history had: "who do I ring next"
            // is the most frequent question. History is under More → Calls.
            NavSlot("Home", Icons.Outlined.Home, current == "home", jade, unsel, Modifier.weight(1f)) { onTab("home") }
            NavSlot("Leads", Icons.Outlined.People, current == "leads", jade, unsel, Modifier.weight(1f)) { onTab("leads") }
            if (showDial) {
                // A tab bar's one job is to say where you are. Dial LOOKS like
                // an action because it is a filled circle, but it navigates to
                // the dialler like every other slot — so when you are on it,
                // it has to say so. It used to stay the same whether you were
                // there or not, which meant a fifth of the bar was lying.
                val onDialer = current == "dialer"
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(if (onDialer) jade else jade.copy(alpha = 0.92f))
                            .then(if (onDialer) Modifier.border(2.dp, jade.copy(alpha = 0.35f), CircleShape) else Modifier)
                            .clickable { onDial() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Default.Call, contentDescription = "Dial", tint = Color.White, modifier = Modifier.size(22.dp)) }
                }
            }
            NavSlot("Follow Ups", Icons.Outlined.Schedule, current == "followups", jade, unsel, Modifier.weight(1f), badge = followUpsBadge) { onTab("followups") }
            // More opens the drawer, so "selected" is the drawer being open —
            // not a hardcoded false, which is what it was.
            NavSlot("More", Icons.Outlined.Menu, moreOpen, jade, unsel, Modifier.weight(1f)) { onMore() }
        }
    }
}

@Composable
private fun NavSlot(label: String, icon: ImageVector, on: Boolean, jade: Color, unsel: Color, modifier: Modifier, badge: Int? = null, onClick: () -> Unit) {
    // A tab bar, not a pill. The selected destination is the action colour on
    // the icon and the label. A filled capsule behind the icon was the bright
    // blue blob this bar used to wear, and it fought the Dial button for the
    // only accent on the screen.
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Icon(icon, tint = if (on) jade else unsel, modifier = Modifier.size(24.dp),
                contentDescription = if (badge != null && badge > 0) "$label, $badge to call now" else label)
            // The iOS tab badge: a red count on the icon's corner.
            if (badge != null && badge > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-4).dp)
                        .heightIn(min = 18.dp).widthIn(min = 18.dp)
                        .clip(CircleShape).background(AppColors.Danger).padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(if (badge > 99) "99+" else badge.toString(), style = AppType.tag, color = Color.White, maxLines = 1) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
            color = if (on) jade else unsel, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)
    }
}

private data class NavRow(val label: String, val desc: String, val icon: ImageVector, val route: String?, val badge: String? = null)
private data class QuickAction(val label: String, val icon: ImageVector, val route: String?)

// THE MENU IS LIGHT NOW, LIKE THE REST OF THE APP.
//
// It was a dark navy sheet with a gold "Premium" mark, kept dark at the
// founder's request in an earlier round. The founder has since asked for the
// whole app to feel like iOS, and the dark drawer was the first thing in his
// screenshots that clashed: a navy slab sliding over a light app. iOS menus
// and sidebars are the grouped grey canvas with white inset groups, so that
// is what this is. Same rows, same order, same numbers, same Premium tag.
private val MenuText = AppColors.TextPrimary
private val MenuMuted = AppColors.TextSecondary
private val MenuAccent = IosColors.Blue

/** Rough INR value of the open pipeline (excludes won/dead), for the menu card. */
private fun pipelineValue(leads: List<Contact>, stages: List<LeadStage>): String {
    // Open = not terminal, from lead_stages. The old list omitted `invalid`,
    // so bad numbers counted as live leads in this total.
    val open = leads.filter { c -> stages.firstOrNull { it.code == c.stage }?.isTerminal != true }
    val total = open.sumOf { menuBudgetRupees(it.budget) }
    return menuFormatRupees(total)
}

private fun menuBudgetRupees(s: String?): Double {
    if (s.isNullOrBlank()) return 0.0
    val t = s.lowercase().replace(",", "").trim()
    val num = Regex("[0-9]+(\\.[0-9]+)?").find(t)?.value?.toDoubleOrNull() ?: return 0.0
    return when {
        "cr" in t || "crore" in t -> num * 10_000_000
        "lakh" in t || "lac" in t || t.endsWith("l") -> num * 100_000
        t.endsWith("k") -> num * 1_000
        num < 1000 -> num * 100_000 // bare small number → lakhs (real-estate budgets)
        else -> num
    }
}

private fun menuFormatRupees(v: Double): String = when {
    v >= 10_000_000 -> "₹%.1f Cr".format(v / 10_000_000)
    v >= 100_000 -> "₹%.0f L".format(v / 100_000)
    v >= 1_000 -> "₹%.0f K".format(v / 1_000)
    else -> "₹0"
}

@Composable
private fun AppDrawer(
    userName: String,
    role: String,
    companyName: String?,
    currentRoute: String?,
    callNow: String,
    siteVisits: Int,
    pipelineValue: String,
    coachOn: Boolean,
    checkingUpdate: Boolean,
    onCoachToggle: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onNavigate: (String) -> Unit,
    onSettings: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    fun open(route: String?, label: String) {
        if (route != null) onNavigate(route)
        else android.widget.Toast.makeText(context, "$label — coming soon", android.widget.Toast.LENGTH_SHORT).show()
    }

    // Menu A — an iOS Settings-style grouped inset list. Same destinations,
    // same order, same numbers as before; the Coach switch and the version /
    // update check (which live in Settings) are mirrored here for one-tap reach.
    val main = listOf(
        NavRow("Dashboard", "Overview, performance & revenue", Icons.Outlined.GridView, "home"),
        NavRow("Leads", "Manage, auto-dial & activity", Icons.Outlined.People, "leads"),
        NavRow("Calling", "Dialer & call workflow", Icons.Default.Dialpad, "dialer"),
        NavRow("AI Sales Coach", "Insights, next actions & coach", Icons.Outlined.AutoAwesome, "ai", "NEW"),
        NavRow("Reports", "Team performance & analytics", Icons.Outlined.Leaderboard, "team"),
    )
    val quick = listOf(
        QuickAction("Start Calling", Icons.Outlined.Call, "dialer"),
        QuickAction("Add Lead", Icons.Default.Add, "add_lead"),
        QuickAction("Schedule Follow-up", Icons.Outlined.CalendarMonth, "calendar"),
        QuickAction("Scan list", Icons.Outlined.DocumentScanner, "scan_list"),
        QuickAction("Import Call List", Icons.AutoMirrored.Outlined.List, "campaign"),
    )
    // "Projects" stays gone: a menu entry whose only behaviour is "coming
    // soon" teaches the rep the menu lies.
    val more = listOf(
        NavRow("Follow Ups", "Opens on Call now", Icons.Outlined.Schedule, "followups"),
        NavRow("Attendance", "Selfie + GPS check-in", Icons.Outlined.LocationOn, "attendance"),
        NavRow("My report", "Your calls and talk time, any day", Icons.Outlined.BarChart, "my_report"),
        NavRow("Calls & Recordings", "History and recordings", Icons.Outlined.RadioButtonChecked, "calls"),
    )

    ModalDrawerSheet(
        Modifier.fillMaxWidth(0.86f),
        drawerContainerColor = AppColors.Canvas,
        drawerContentColor = MenuText,
        drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp),
        ) {
            Text("Menu", style = AppType.title, color = MenuText, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))

            // Profile — tap for Settings.
            IosGroup {
                Row(
                    Modifier.fillMaxWidth().clickable { onSettings() }.heightIn(min = 72.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InitialsAvatar(userName.ifBlank { "?" }, size = 48)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(userName, style = AppType.headline, color = MenuText, maxLines = 1)
                        Text(
                            buildString {
                                // "Admin", not "Super Admin" — that is the platform owner.
                                append(if (role == "admin") "Admin" else "Telecaller")
                                companyName?.let { append(" · "); append(it) }
                            },
                            style = AppType.meta, color = MenuMuted, maxLines = 1,
                        )
                    }
                    MenuChevron()
                }
            }

            MenuSubhead("Today")
            IosGroup {
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                    OppStat(callNow, "Call now", Modifier.weight(1f).padding(start = 16.dp))
                    MenuVDivider()
                    OppStat(siteVisits.toString(), "Site visits", Modifier.weight(1f).padding(start = 16.dp))
                    MenuVDivider()
                    OppStat(pipelineValue, "Pipeline", Modifier.weight(1f).padding(start = 16.dp))
                }
            }

            MenuSubhead("Main")
            IosGroup {
                main.forEachIndexed { i, row ->
                    if (i > 0) IosSeparator(52.dp)
                    MenuRow(row.icon, row.label, selected = row.route == currentRoute,
                        trailing = row.badge?.let { b -> { com.salesautocall.app.ui.design.IosTag(b, fg = MenuAccent) } }) { open(row.route, row.label) }
                }
            }

            MenuSubhead("Quick actions")
            IosGroup {
                quick.forEachIndexed { i, q ->
                    if (i > 0) IosSeparator(52.dp)
                    MenuRow(q.icon, q.label, selected = false) { open(q.route, q.label) }
                }
            }

            MenuSubhead("More")
            IosGroup {
                more.forEachIndexed { i, row ->
                    if (i > 0) IosSeparator(52.dp)
                    MenuRow(row.icon, row.label, selected = row.route == currentRoute) { open(row.route, row.label) }
                }
                IosSeparator(52.dp)
                MenuRow(Icons.Outlined.Settings, "Settings", selected = currentRoute == "settings") { onSettings() }
            }

            MenuSubhead("App")
            IosGroup {
                MenuRow(Icons.Outlined.AutoAwesome, "Coach", selected = false, trailing = {
                    IosSwitch(checked = coachOn, onCheckedChange = onCoachToggle)
                }, onClick = null)
                IosSeparator(52.dp)
                MenuRow(Icons.Outlined.Info, "Version", selected = false, trailing = {
                    Text(
                        "${com.salesautocall.app.BuildConfig.VERSION_NAME} (${com.salesautocall.app.BuildConfig.VERSION_CODE})",
                        style = AppType.body, color = MenuMuted,
                    )
                }, onClick = null)
                IosSeparator(52.dp)
                MenuRow(Icons.Outlined.Download, if (checkingUpdate) "Checking…" else "Check for updates", selected = false,
                    onClick = if (checkingUpdate) null else onCheckUpdate)
            }

            Spacer(Modifier.height(24.dp))
            IosGroup {
                Box(
                    Modifier.fillMaxWidth().clickable { onSignOut() }.heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Sign out", style = AppType.label, color = IosColors.Red) }
            }
        }
    }
}

@Composable
private fun MenuSubhead(text: String) {
    Text(
        text.uppercase(), style = AppType.sectionLabel, color = MenuMuted,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun MenuChevron() {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
        tint = AppColors.TextTertiary, modifier = Modifier.size(20.dp))
}

@Composable
private fun MenuVDivider() {
    Box(Modifier.width(0.5.dp).height(40.dp).background(AppColors.Separator))
}

@Composable
private fun OppStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = AppType.headline, color = MenuText, maxLines = 1)
        Text(label, style = AppType.meta, color = MenuMuted, maxLines = 1)
    }
}

/** One Menu A row: monochrome icon · label · chevron (or a trailing control). */
@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)?,
) {
    // Blue glyphs, black words: the iOS sidebar (Mail, Files). The icon is
    // what the eye scans for; the selected row adds the tint and the weight.
    val ink = MenuAccent
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) MenuAccent.copy(alpha = 0.06f) else Color.Transparent)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Text(
            label, style = AppType.body, color = if (selected) MenuAccent else MenuText,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f), maxLines = 1,
        )
        if (trailing != null) trailing() else if (onClick != null) MenuChevron()
    }
}

@Composable
private fun RequireCompanyScreen(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    var code by remember { mutableStateOf("") }
    
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth(0.85f).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.Business,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(24.dp))
            Text(
                "Join your team",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "You need to join a company before using the app. Ask your admin for the 6-character invite code.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(32.dp))
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.uppercase() },
                label = { Text("Invite Code") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { vm.joinCompany(code) },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                enabled = code.isNotBlank() && !state.loading
            ) {
                if (state.loading) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Text("Join Company")
                }
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { vm.signOut() }) {
                Text("Sign out", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
