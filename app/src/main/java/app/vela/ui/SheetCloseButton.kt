package app.vela.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.vela.R
import app.vela.ui.icons.Sym
import app.vela.ui.place.HeaderCircleButton

/** Fork: the X every drawer carries in its top corner. */
@Composable
internal fun SheetCloseButton(onClose: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    HeaderCircleButton(Sym.Close, stringResource(R.string.place_close), ink, ink, onClick = onClose)
}
