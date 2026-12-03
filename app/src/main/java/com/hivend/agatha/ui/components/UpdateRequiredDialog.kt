package com.hivend.agatha.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.hivend.agatha.R
import com.hivend.agatha.ui.theme.AgathaTheme

/**
 * Aviso de que el backend ya no acepta la key de esta versión (401, MOBILE_AUTH_GUIDE.md § 4 y
 * § 5): reintentar no lo arregla, hay que instalar la versión nueva. Se muestra una vez por
 * apertura; si después el backend vuelve a aceptar la key, [updateRequired] baja y el aviso
 * queda listo para mostrarse otra vez ante un nuevo 401.
 */
@Composable
fun UpdateRequiredDialog(updateRequired: Boolean) {
    var dismissed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(updateRequired) {
        if (!updateRequired) dismissed = false
    }
    if (updateRequired && !dismissed) {
        AlertDialog(
            onDismissRequest = { dismissed = true },
            title = { Text(stringResource(R.string.app_update_required_title)) },
            text = { Text(stringResource(R.string.app_update_required_message)) },
            confirmButton = {
                TextButton(onClick = { dismissed = true }) {
                    Text(stringResource(R.string.app_update_required_ok))
                }
            },
        )
    }
}

@Preview
@Composable
private fun UpdateRequiredDialogPreview() {
    AgathaTheme { UpdateRequiredDialog(updateRequired = true) }
}
