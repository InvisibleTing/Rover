package com.junkfood.seal.ui.page.accounts

import com.junkfood.seal.ui.rover.LocalDockSpace
import com.junkfood.seal.ui.rover.RoverPanel
import com.junkfood.seal.ui.rover.glass
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.Tune
import com.junkfood.seal.ui.rover.RoverHeader
import com.junkfood.seal.ui.rover.RoverLine
import com.junkfood.seal.ui.rover.RoverSky
import com.junkfood.seal.ui.rover.RoverSwitchRow
import com.junkfood.seal.ui.rover.SiteShard
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.junkfood.seal.ui.rover.RoverSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.junkfood.seal.R
import com.junkfood.seal.ui.page.settings.network.CookiesViewModel
import com.junkfood.seal.util.COOKIES
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.DownloadUtil.toCookiesFileContent
import com.junkfood.seal.util.FileUtil
import com.junkfood.seal.util.FileUtil.getCookiesFile
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import com.junkfood.seal.util.RoverSite
import com.junkfood.seal.util.RoverSites
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Rover · «Mis cuentas»: iniciar sesión por sitio con un toque (cookies del WebView). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsPage(
    cookiesViewModel: CookiesViewModel,
    onOpenLogin: () -> Unit,
    onOpenAdvanced: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cookiesEnabled by remember { mutableStateOf(COOKIES.getBoolean()) }
    var siteCookies by remember { mutableStateOf(emptySet<Pair<String, String>>()) }

    fun refresh() {
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                DownloadUtil.getCookieListFromDatabase().getOrNull()?.also {
                    FileUtil.writeContentToFile(it.toCookiesFileContent(), context.getCookiesFile())
                }
            }.orEmpty()
            siteCookies = list.map { it.domain to it.name }.toSet()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openLogin(site: RoverSite) {
        COOKIES.updateBoolean(true)
        cookiesEnabled = true
        cookiesViewModel.updateUrl(site.loginUrl)
        onOpenLogin()
    }

    RoverSky(veil = 0.30f) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                RoverHeader(stringResource(R.string.rover_tab_accounts)) {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Tune, stringResource(R.string.settings))
                    }
                }
                Column(Modifier.padding(horizontal = 22.dp)) {
                    Text(
                        text = stringResource(R.string.rover_accounts_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }
                RoverPanel(Modifier.padding(horizontal = 16.dp)) {
                    RoverSwitchRow(
                        stringResource(R.string.rover_accounts_use), cookiesEnabled, {
                            cookiesEnabled = it
                            COOKIES.updateBoolean(it)
                        }, strong = true
                    )
                    RoverSites.accountSites.forEach { site ->
                        RoverLine()
                        SiteRow(site, RoverSites.isConnected(site, siteCookies)) { openLogin(site) }
                    }
                }
            }
            item {
                Column(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .glass()
                        .clickable(onClick = onOpenAdvanced)
                        .padding(16.dp)
                ) {
                    Text(stringResource(R.string.rover_other_site), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.rover_advanced_cookies),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(20.dp + LocalDockSpace.current))
            }
        }
    }
}

@Composable
private fun SiteRow(site: RoverSite, connected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).height(58.dp)
    ) {
            SiteShard(site.color.copy(alpha = if (connected) 1f else 0.4f))
            Text(
                text = site.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = if (connected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp)
            )
            Text(
                stringResource(if (connected) R.string.rover_connected else R.string.rover_connect),
                style = MaterialTheme.typography.bodyMedium,
                color = if (connected) scheme.primary else scheme.onSurfaceVariant
            )
    }
}
