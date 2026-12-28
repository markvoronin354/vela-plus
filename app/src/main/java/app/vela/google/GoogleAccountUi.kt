package app.vela.google

import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.vela.R
import app.vela.core.model.Place
import app.vela.ui.VelaDialog
import app.vela.ui.dpadFieldEscape
import app.vela.ui.settings.GroupDivider
import app.vela.ui.settings.Hint
import app.vela.ui.settings.PageIntro
import app.vela.ui.settings.SettingsGroup
import app.vela.ui.settings.SettingsScaffold
import app.vela.ui.settings.ToggleRow

/** The label action on a place's sheet: [pill] draws it in the sheet's own style. Nothing is shown
 *  while no Google account is synced. */
@Composable
internal fun GoogleLabelAction(place: Place, pill: @Composable (label: String, onClick: () -> Unit) -> Unit) {
    val account by GoogleAccounts.account.collectAsState()
    if (!account.signedIn || place.id.startsWith("shape:") || place.id.startsWith("parking:")) return
    val label = GoogleAccounts.labelOf(account, place)
    val pending = GoogleAccounts.pendingOf(account, place)
    pill(
        when {
            pending?.error != null -> stringResource(R.string.gacct_label_failed)
            label != null -> label
            else -> stringResource(R.string.gacct_label)
        },
    ) { labeling.value = place }
}

/** The place whose label is being edited. Held here, and drawn over the whole app, because the
 *  sheet rebuilds itself (a first hardware key does it), which would close a dialog of its own. */
private val labeling = mutableStateOf<Place?>(null)

/** The label dialog; drawn once, above everything ([app.vela.MainActivity]). */
@Composable
internal fun GoogleLabelDialog() {
    val place = labeling.value ?: return
    val account by GoogleAccounts.account.collectAsState()
    val label = GoogleAccounts.labelOf(account, place)
    val pending = GoogleAccounts.pendingOf(account, place)
    val close = { labeling.value = null }
    val focus = remember { FocusRequester() }
    var draft by remember { mutableStateOf(TextFieldValue(label.orEmpty(), TextRange(0, label.orEmpty().length))) }
    val name = draft.text
    val save = { if (GoogleAccounts.allowed(name)) { GoogleAccounts.setLabel(place, name); close() } }
    val waiting by GoogleLabels.status.collectAsState()
    VelaDialog(
        onDismissRequest = { close() },
        title = stringResource(if (label == null) R.string.gacct_label_add else R.string.gacct_label_edit),
        confirmText = stringResource(R.string.gacct_label_save),
        onConfirm = save,
        dismissText = stringResource(android.R.string.cancel),
        onDismiss = { close() },
    ) {
        Column {
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = draft, onValueChange = { draft = it }, singleLine = true,
                isError = name.isNotBlank() && !GoogleAccounts.allowed(name),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).dpadFieldEscape(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    name.isNotBlank() && !GoogleAccounts.allowed(name) -> stringResource(R.string.gacct_home_work)
                    pending?.error != null -> stringResource(R.string.gacct_label_refused, pending.error.orEmpty())
                    pending != null -> waiting ?: stringResource(R.string.gacct_label_saving)
                    else -> stringResource(R.string.gacct_label_hint)
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
                if (pending?.error != null) {
                    TextButton({ GoogleAccounts.retry(place); close() }) { Text(stringResource(R.string.gacct_retry)) }
                    TextButton({ GoogleAccounts.undo(place); close() }) { Text(stringResource(R.string.gacct_undo)) }
                } else if (label != null) {
                    TextButton({ GoogleAccounts.removeLabel(place); close() }) { Text(stringResource(R.string.gacct_label_remove)) }
                }
            }
        }
    }
}

/** Settings > Google account. */
@Composable
internal fun GoogleAccountSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val account by GoogleAccounts.account.collectAsState()
    val working by GoogleSync.status.collectAsState()
    val sending by GoogleLabels.status.collectAsState()
    var confirmOut by remember { mutableStateOf(false) }
    val open = { context.startActivity(Intent(context, GoogleAccountActivity::class.java)) }
    SettingsScaffold(stringResource(R.string.gacct_title), onBack) { topRow ->
        Spacer(Modifier.height(4.dp))
        PageIntro(stringResource(R.string.gacct_intro))
        val off = app.vela.ui.GoogleFree.on.value
        if (off) Hint(stringResource(R.string.gacct_google_free))
        SettingsGroup {
            account.syncedAt?.let { at ->
                Hint(
                    stringResource(
                        R.string.gacct_status, account.labels.count { !it.fixed }, account.lists.size,
                        DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                    ),
                )
                working?.let { Hint(it) }
                val waiting = account.changes.count { it.doneAt == null }
                if (waiting > 0) Hint(stringResource(R.string.gacct_waiting, waiting) + (sending?.let { " $it" } ?: ""))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                FilledTonalButton(open, topRow, enabled = !off) { Text(stringResource(if (account.signedIn) R.string.gacct_sync_now else R.string.gacct_sign_in)) }
                if (account.signedIn) {
                    Spacer(Modifier.width(8.dp))
                    TextButton({ confirmOut = true }) { Text(stringResource(R.string.gacct_sign_out)) }
                }
            }
            if (account.signedIn) {
                GroupDivider()
                ToggleRow(stringResource(R.string.gacct_auto), account.auto, GoogleAccounts::setAuto, hint = stringResource(R.string.gacct_auto_hint))
            }
        }
        Hint(stringResource(R.string.gacct_limits))
        app.vela.reports.ReportSettings()
        Spacer(Modifier.height(24.dp))
    }
    if (confirmOut) VelaDialog(
        onDismissRequest = { confirmOut = false },
        title = stringResource(R.string.gacct_sign_out),
        confirmText = stringResource(R.string.gacct_sign_out),
        onConfirm = {
            confirmOut = false
            GoogleAccounts.signOut()
            if (GoogleWeb.supported()) GoogleWeb.signOut {}
        },
        dismissText = stringResource(android.R.string.cancel),
        onDismiss = { confirmOut = false },
    ) { Text(stringResource(R.string.gacct_sign_out_hint)) }
}
