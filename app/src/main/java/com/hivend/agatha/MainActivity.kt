package com.hivend.agatha

import android.graphics.Color
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hivend.agatha.core.navigation.AgathaApp
import com.hivend.agatha.core.navigation.AlertOpenRequest
import com.hivend.agatha.data.remote.auth.ApiAccessMonitor
import com.hivend.agatha.data.remote.auth.ApiKeyChecker
import com.hivend.agatha.domain.repository.ConnectivityMonitor
import com.hivend.agatha.push.AlertNotifier
import com.hivend.agatha.ui.components.LocalOnline
import com.hivend.agatha.ui.components.UpdateRequiredDialog
import com.hivend.agatha.ui.theme.AgathaTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Única Activity de la app (patrón Single-Activity + Jetpack Navigation Compose — ver
 * docs/ARQUITECTURA_Y_DISENO.md § "Single-Activity"). Todo el árbol de pantallas vive dentro
 * de [AgathaApp] como composables, nunca como Activities/Fragments adicionales.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var connectivityMonitor: ConnectivityMonitor
    @Inject lateinit var apiAccessMonitor: ApiAccessMonitor
    @Inject lateinit var apiKeyChecker: ApiKeyChecker

    /** Alerta que pidió abrir un push (HU-4.1); se consume al navegar a su detalle. */
    private var alertToOpen by mutableStateOf<AlertOpenRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Íconos claros en la barra de estado: el encabezado de la app es oscuro en ambos temas.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        // Al recrearse (rotación) el intent original ya se atendió: no volver a abrir el detalle.
        if (savedInstanceState == null) {
            alertToOpen = intent.alertOpenRequest()
            // ¿La key de esta versión sigue sirviendo? Un 401 enciende el aviso de actualizar.
            apiKeyChecker.checkOnAppOpen()
        }
        setContent {
            // Estado real de la red para la franja de conectividad de todas las pantallas (HU-7.1).
            val online by connectivityMonitor.isOnline.collectAsStateWithLifecycle(initialValue = true)
            val updateRequired by apiAccessMonitor.updateRequired.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalOnline provides online) {
                AgathaTheme {
                    AgathaApp(
                        alertToOpen = alertToOpen,
                        onAlertOpened = { alertToOpen = null },
                    )
                    UpdateRequiredDialog(updateRequired)
                }
            }
        }
    }

    /** Push tocado con la app ya abierta (launchMode singleTop). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.alertOpenRequest()?.let { alertToOpen = it }
    }

    private fun Intent.alertOpenRequest(): AlertOpenRequest? =
        getStringExtra(AlertNotifier.EXTRA_ALERT_ID)?.let {
            AlertOpenRequest(it, getStringExtra(AlertNotifier.EXTRA_MESSAGE_ID))
        }
}
