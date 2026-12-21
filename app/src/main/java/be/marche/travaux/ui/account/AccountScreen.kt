package be.marche.travaux.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import be.marche.travaux.BuildConfig
import be.marche.travaux.R
import be.marche.travaux.data.remote.dto.Account
import be.marche.travaux.data.repository.AuthRepository
import be.marche.travaux.data.settings.ThemeMode
import be.marche.travaux.data.settings.ThemePreferences
import be.marche.travaux.ui.common.Choice
import be.marche.travaux.ui.common.ConfirmDialog
import be.marche.travaux.ui.common.readableWidth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val theme: ThemePreferences,
) : ViewModel() {
    val themeMode: StateFlow<ThemeMode> = theme.mode

    fun setThemeMode(mode: ThemeMode) = theme.setMode(mode)

    fun logout() {
        viewModelScope.launch { auth.logout() }
    }

    fun switchWorker() {
        viewModelScope.launch { auth.switchWorker() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(account: Account, viewModel: AccountViewModel = hiltViewModel()) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    var confirming by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_account)) }) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .readableWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(account.name, style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(if (account.isWorker) R.string.account_worker else R.string.account_planner),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (account.isWorker) {
                Button(
                    onClick = {
                        leaving = true
                        viewModel.switchWorker()
                    },
                    enabled = !leaving,
                    modifier = Modifier
                        .padding(top = 16.dp)
                        .readableWidth()
                        .heightIn(min = 56.dp),
                ) {
                    Icon(Icons.Filled.SwitchAccount, contentDescription = null)
                    Text(stringResource(R.string.account_switch), Modifier.padding(start = 12.dp))
                }
                Text(
                    stringResource(R.string.account_switch_help),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(R.string.theme_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
            )
            Choice(
                choices = ThemeMode.entries.map { it to stringResource(it.label) },
                selected = themeMode,
                onSelect = viewModel::setThemeMode,
            )
            Text(
                stringResource(R.string.theme_auto_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { confirming = true },
                enabled = !leaving,
                modifier = Modifier
                    .padding(top = 24.dp)
                    .readableWidth()
                    .heightIn(min = 56.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Text(stringResource(R.string.account_logout), Modifier.padding(start = 12.dp))
            }
            Text(
                stringResource(R.string.account_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }

    if (confirming) {
        ConfirmDialog(
            title = stringResource(R.string.account_logout_title),
            text = stringResource(
                if (account.isWorker) R.string.account_logout_worker else R.string.account_logout_planner,
            ),
            confirm = stringResource(R.string.account_logout),
            onConfirm = {
                confirming = false
                leaving = true
                viewModel.logout()
            },
            onDismiss = { confirming = false },
        )
    }
}
